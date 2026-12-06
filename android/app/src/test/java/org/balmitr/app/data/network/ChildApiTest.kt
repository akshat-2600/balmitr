package org.balmitr.app.data.network

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response as OkResponse
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit

class ChildApiTest {
    @Test fun routesAndScopeParameterMatchBackend() = runBlocking {
        val requests = mutableListOf<okhttp3.Request>()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val request = chain.request()
            requests.add(request)
            OkResponse.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("{}".toResponseBody()).build()
        }).build()
        val api = Retrofit.Builder().baseUrl("http://localhost/api/v1/").client(client)
            .build().create(ChildApi::class.java)
        val body = "{}".toRequestBody("application/json".toMediaType())
        api.currentUser()
        api.centres()
        api.children("centre-id", "Example", 2)
        api.deletedChildren("centre-id", "cursor-id")
        api.register(body)
        api.update("child-id", body)
        assertEquals(listOf("/api/v1/users/me/", "/api/v1/centres/", "/api/v1/children/",
            "/api/v1/children/deleted/", "/api/v1/children/", "/api/v1/children/child-id/"), requests.map { it.url.encodedPath })
        assertEquals("centre-id", requests[2].url.queryParameter("centre_id"))
        assertEquals("Example", requests[2].url.queryParameter("search"))
        assertEquals("2", requests[2].url.queryParameter("page"))
        assertEquals("cursor-id", requests[3].url.queryParameter("after"))
        assertEquals(listOf("GET", "GET", "GET", "GET", "POST", "PUT"), requests.map { it.method })
    }
}
