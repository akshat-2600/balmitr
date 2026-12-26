package org.balmitr.app.ui.classroom

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.balmitr.app.R
import org.balmitr.app.data.MealReply
import org.balmitr.app.data.MealRequest
import org.balmitr.app.data.network.ChildApi
import org.balmitr.app.data.network.SessionSnapshot
import org.balmitr.app.data.sendMealRequest
import org.balmitr.app.ui.MealPreferences
import org.balmitr.app.ui.MealResults
import org.balmitr.app.ui.components.ErrorState
import org.balmitr.app.ui.components.LoadingState
import org.balmitr.app.ui.theme.BalMitrTheme
import retrofit2.Retrofit

private const val FIXTURE_ID = "00000000-0000-4000-8000-000000000007"

class MealClassroomActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BalMitrTheme { ClassroomScreen { finish() } } }
    }
}

// No account interceptors, credentials, Firebase sign-in, or Room access in this client.
private object Classroom {
    private val tag = SessionSnapshot("", 0L)
    private val api = Retrofit.Builder().baseUrl("http://127.0.0.1:8017/api/v1/")
        .client(OkHttpClient.Builder().followRedirects(false).addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-BalMitr-Classroom", "1").build())
        }.build()).build().create(ChildApi::class.java)

    suspend fun send(request: MealRequest): MealReply = try {
        val reply = api.sendMealRequest(FIXTURE_ID, tag, request)
        val options = when (reply) {
            is MealReply.Options -> reply
            is MealReply.Result -> reply.options
            else -> null
        }
        if (options != null && options.source != "Synthetic classroom exercise") MealReply.Failed else reply
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        MealReply.Failed
    }
}

@Composable
private fun ClassroomScreen(exit: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(attempt) { mutableStateOf<MealReply>(MealReply.Loading) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(attempt) { state = Classroom.send(MealRequest.Options) }
    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.classroom_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = exit) { Text(stringResource(R.string.classroom_back)) }
            }
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.classroom_notice), Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium)
            }
            key(state) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (val reply = state) {
                        MealReply.Loading -> LoadingState()
                        is MealReply.Options -> MealPreferences(reply) { request ->
                            state = MealReply.Loading
                            scope.launch { state = Classroom.send(request) }
                        }
                        is MealReply.Result -> MealResults(reply, { attempt++ }) { helpful ->
                            Classroom.send(MealRequest.Rate(reply.receipt, helpful))
                        }
                        else -> ErrorState(stringResource(R.string.classroom_error)) { attempt++ }
                    }
                }
            }
        }
    }
}
