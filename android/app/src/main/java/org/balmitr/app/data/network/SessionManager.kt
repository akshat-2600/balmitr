package org.balmitr.app.data.network

import android.content.Context
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.TokenPair
import org.balmitr.app.data.local.TokenStore
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** The one process-wide coordinator for session changes and token rotation. */
class SessionManager private constructor(context: Context) {
    private val store = TokenStore(context)
    private val familyCache = org.balmitr.app.data.local.FamilyCache(context)
    internal val awwCache = org.balmitr.app.data.local.AwwScopeCache(context)
    private val base = BuildConfig.BASE_URL.toHttpUrl()
    private val safeTransport = base.isHttps || (BuildConfig.DEBUG && base.scheme == "http" &&
        base.port == 8000 && base.host in setOf("127.0.0.1", "10.0.2.2"))
    private val raw = OkHttpClient.Builder().addInterceptor { chain ->
        chain.proceed(chain.request().newBuilder().header("Accept-Language",
            org.balmitr.app.data.Language.current(context)).build())
    }.build()
    private val jsonType = "application/json".toMediaType()
    private val coordinator = RefreshCoordinator(store) { refresh ->
        if (!safeTransport) RefreshResponse.Unavailable else {
            val body = JSONObject().put("refresh", refresh).toString().toRequestBody(jsonType)
            raw.newCall(Request.Builder().url(base.resolve("auth/refresh/")!!).post(body).build()).execute().use { response ->
                when (response.code) {
                    200 -> parseTokens(response.body?.string()).let { if (it == null) RefreshResponse.Unavailable else RefreshResponse.Success(it) }
                    400, 401 -> RefreshResponse.Rejected
                    else -> RefreshResponse.Unavailable
                }
            }
        }
    }

    fun accept(body: String): Boolean {
        if (!safeTransport) return false
        val tokens = parseTokens(body) ?: return false
        awwCache.clear()
        familyCache.clear()
        return coordinator.saveNewSession(tokens)
    }

    fun hasSession(): Boolean = coordinator.current() != null

    fun snapshot(): SessionSnapshot? = coordinator.snapshot()

    fun isCurrent(snapshot: SessionSnapshot): Boolean = coordinator.snapshot()?.generation == snapshot.generation

    fun signOut(): Boolean = try {
        revokeSession()
    } finally {
        awwCache.clear()
        familyCache.clear()
    }

    private fun revokeSession(): Boolean = coordinator.signOut { tokens ->
        if (!safeTransport) false else {
            val code = revoke(tokens)
            if (code == 204) true
            else if (code == 401 && coordinator.afterUnauthorized(tokens.access) is RefreshOutcome.Retry) {
                coordinator.current()?.let { revoke(it) == 204 } ?: false
            } else false
        }
    }

    private fun revoke(tokens: TokenPair): Int {
        val body = JSONObject().put("refresh", tokens.refresh).toString().toRequestBody(jsonType)
        val request = Request.Builder().url(base.resolve("auth/logout/")!!)
            .header("Authorization", "Bearer ${tokens.access}").post(body).build()
        return raw.newCall(request).execute().use { it.code }
    }

    val interceptor = Interceptor { chain ->
        val request = chain.request()
        val target = request.url
        val scoped = safeTransport && target.scheme == base.scheme && target.host == base.host &&
            target.port == base.port && target.encodedPath.startsWith(base.encodedPath) &&
            !target.encodedPath.startsWith(base.encodedPath + "auth/")
        val expected = request.tag(SessionSnapshot::class.java)
        val snapshot = if (scoped) coordinator.snapshot() else null
        if (expected != null && (!scoped || snapshot == null || snapshot.generation != expected.generation)) {
            throw IOException("Session changed before request")
        }
        chain.proceed(if (snapshot == null) request else request.newBuilder()
            .tag(SessionSnapshot::class.java, snapshot).header("Authorization", "Bearer ${snapshot.access}").build())
    }

    val authenticator = Authenticator { _: Route?, response: Response ->
        val request = response.request
        val target = request.url
        val header = request.header("Authorization")
        val snapshot = request.tag(SessionSnapshot::class.java)
        val safeTarget = safeTransport && target.scheme == base.scheme && target.host == base.host &&
            target.port == base.port && target.encodedPath.startsWith(base.encodedPath) &&
            !target.encodedPath.startsWith(base.encodedPath + "auth/")
        if (!safeTarget || response.priorResponse != null || header == null || !header.startsWith("Bearer ") || snapshot == null) null
        else when (val outcome = coordinator.afterUnauthorized(header.removePrefix("Bearer "), snapshot.generation)) {
            is RefreshOutcome.Retry -> request.newBuilder().header("Authorization", "Bearer ${outcome.access}").build()
            else -> null
        }
    }

    companion object {
        @Volatile private var instance: SessionManager? = null
        fun get(context: Context): SessionManager = instance ?: synchronized(this) {
            instance ?: SessionManager(context.applicationContext).also { instance = it }
        }

        internal fun parseTokens(body: String?): TokenPair? {
            return try {
                val json = JSONObject(body ?: return null)
                val access = json.get("access") as? String ?: return null
                val refresh = json.get("refresh") as? String ?: return null
                if (access.isBlank() || refresh.isBlank()) null else TokenPair(access, refresh)
            } catch (_: JSONException) { null }
        }
    }
}
