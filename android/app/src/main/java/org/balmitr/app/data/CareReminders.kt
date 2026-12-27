package org.balmitr.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.balmitr.app.BuildConfig
import org.balmitr.app.MainActivity
import org.balmitr.app.R
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.network.CareApi
import org.balmitr.app.data.network.NetworkModule
import org.balmitr.app.data.network.SessionManager
import org.json.JSONObject
import java.util.Date
import java.util.UUID
import java.util.concurrent.TimeUnit

object CareReminders {
    private const val LOCAL = "follow-up-local"
    private const val ACTION = "org.balmitr.app.OPEN_TASKS"
    private val pending = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    internal val destination: kotlinx.coroutines.flow.StateFlow<String?> = pending

    internal fun accept(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val saved = prefs(context)
        val nonce = intent.getStringExtra("reminder") ?: return
        intent.removeExtra("reminder")
        if (nonce == saved.getString("nonce", null) && SessionManager.get(context).hasSession()) {
            pending.value = saved.getString("owner", null)
        }
    }

    internal fun consume() { pending.value = null }

    @Synchronized
    internal fun notifyDue(ctx: Context, owner: String) {
        val saved = prefs(ctx)
        if (!enabled(ctx, owner) || !SessionManager.get(ctx).hasSession()) return
        val today = careDateFormat().format(Date())
        if (saved.getString("shown", null) == today) return
        val nonce = saved.getString("nonce", null) ?: UUID.randomUUID().toString().also {
            saved.edit().putString("nonce", it).apply()
        }
        val manager = NotificationManagerCompat.from(ctx)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(
            CareReminders.CHANNEL, ctx.getString(R.string.care_reminders), NotificationManager.IMPORTANCE_DEFAULT))
        if ((Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled()) {
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java)
                .setAction(ACTION).putExtra("reminder", nonce)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            manager.notify(901, NotificationCompat.Builder(ctx, CareReminders.CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(ctx.getString(R.string.app_name)).setContentText(ctx.getString(R.string.care_prompt))
                .setAutoCancel(true).setContentIntent(open).build())
            saved.edit().putString("shown", today).apply()
        }
    }
    private const val REMOTE = "follow-up-registration"
    internal const val CHANNEL = "balmitr-care"
    internal fun prefs(context: Context) = context.getSharedPreferences("care_reminders", Context.MODE_PRIVATE)
    fun enabled(context: Context, user: String) = prefs(context).getString("owner", null) == user

    fun enable(context: Context, scope: ChildScope) {
        if (scope.role != "aww" || !SessionManager.get(context).isCurrent(scope.session)) return
        val saved = prefs(context)
        if (!enabled(context, scope.userId)) {
            consume()
            NotificationManagerCompat.from(context).cancel(901)
            saved.edit().remove("shown").remove("nonce").apply()
        }
        saved.edit().putString("owner", scope.userId)
            .putStringSet("centres", scope.centres.map { it.id }.toSet())
            .putString("installation", saved.getString("installation", null) ?: UUID.randomUUID().toString())
            .apply()
        val manager = WorkManager.getInstance(context)
        manager.enqueueUniquePeriodicWork(LOCAL, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LocalReminderWorker>(1, TimeUnit.HOURS).build())
        manager.enqueueUniquePeriodicWork(REMOTE, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DeviceWorker>(12, TimeUnit.HOURS).setConstraints(connected()).build())
        refresh(context)
    }

    private fun connected() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun refresh(context: Context) {
        if (prefs(context).contains("owner")) WorkManager.getInstance(context).enqueueUniqueWork(
            "care-refresh", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DeviceWorker>().setConstraints(connected()).build())
    }

    suspend fun disable(context: Context) = withContext(Dispatchers.IO) {
        val saved = prefs(context)
        if (!saved.contains("owner")) return@withContext
        val installation = saved.getString("installation", null) ?: return@withContext
        val session = SessionManager.get(context).snapshot()
        consume()
        saved.edit().remove("owner").remove("centres").remove("shown").remove("nonce").apply()
        val manager = WorkManager.getInstance(context)
        for (name in listOf(LOCAL, REMOTE, "care-refresh")) manager.cancelUniqueWork(name)
        NotificationManagerCompat.from(context).cancel(901)
        try {
            if (session != null) {
                val api = NetworkModule.retrofit(NetworkModule.client(context)).create(CareApi::class.java)
                val result = api.unregister(installation, session)
                result.errorBody()?.close()
                if (result.isSuccessful) saved.edit().remove("installation").apply()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { /* Local opt-out must work offline. */ }
        try {
            Tasks.await(FirebaseMessaging.getInstance().deleteToken(), 5, TimeUnit.SECONDS)
        } catch (_: Exception) { /* Device may lack Firebase configuration or connectivity. */ }
    }
}

class CareMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = CareReminders.refresh(applicationContext)

    override fun onMessageReceived(message: com.google.firebase.messaging.RemoteMessage) {
        if (!isTaskReminder(message.data)) return
        val owner = CareReminders.prefs(applicationContext).getString("owner", null) ?: return
        CareReminders.notifyDue(applicationContext, owner)
    }
}

class DeviceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val saved = CareReminders.prefs(ctx)
        val owner = saved.getString("owner", null) ?: return@withContext Result.success()
        val installation = saved.getString("installation", null) ?: return@withContext Result.success()
        val session = SessionManager.get(ctx)
        if (!session.hasSession()) return@withContext Result.success()
        try {
            val retrofit = NetworkModule.retrofit(NetworkModule.client(ctx))
            val db = AccountDatabaseFactory(ctx)
            val children = ChildRepository(NetworkModule.childApi(retrofit), session, db)
            val scope = children.authorize()
            if (scope.userId != owner || scope.role != "aww" || !CareReminders.enabled(ctx, owner)) {
                saved.edit().remove("centres").apply()
                return@withContext Result.success()
            }
            saved.edit().putStringSet("centres", scope.centres.map { it.id }.toSet()).apply()
            val api = retrofit.create(CareApi::class.java)
            val care = CareRepository(api, children, db)
            for (centre in scope.centres) {
                children.fetchRemote(scope, centre)
                care.sync(scope, centre, tasksOnly = true)
            }
            if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                api.unregister(installation, scope.session).errorBody()?.close()
                return@withContext Result.success()
            }
            if (com.google.firebase.FirebaseApp.getApps(ctx).isEmpty()) return@withContext Result.success()
            val token = Tasks.await(FirebaseMessaging.getInstance().token, 30, TimeUnit.SECONDS)
            if (saved.getString("installation", null) != installation || !CareReminders.enabled(ctx, owner))
                return@withContext Result.success()
            val body = JSONObject().put("token", token).toString().toRequestBody("application/json".toMediaType())
            val result = api.register(installation, body, scope.session)
            result.errorBody()?.close()
            if (result.isSuccessful) Result.success() else Result.retry()
        } catch (e: CancellationException) { throw e }
        catch (_: CentreAccessRevokedException) {
            saved.edit().remove("centres").apply()
            Result.retry()
        } catch (_: Exception) { Result.retry() }
    }
}

class LocalReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val saved = CareReminders.prefs(ctx)
        val owner = saved.getString("owner", null) ?: return@withContext Result.success()
        val session = SessionManager.get(ctx)
        val snapshot = session.snapshot() ?: return@withContext Result.success()
        val today = careDateFormat().format(Date())
        if (saved.getString("shown", null) == today) return@withContext Result.success()
        val db = AccountDatabaseFactory(ctx).open(BuildConfig.BASE_URL, owner)
        val due = try {
            saved.getStringSet("centres", emptySet()).orEmpty().any { db.careDao().due(it, today) }
        } finally { db.close() }
        if (!due || !session.isCurrent(snapshot) || !CareReminders.enabled(ctx, owner))
            return@withContext Result.success()
        CareReminders.notifyDue(ctx, owner)
        Result.success()
    }
}
