package org.balmitr.app.data.network

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response as OkResponse
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AuthApiTest {
    @Test fun requestsUseTheExpectedPathsAndBodies() = runBlocking {
        val requests = mutableListOf<okhttp3.Request>()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val request = chain.request()
            requests.add(request)
            OkResponse.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("{}".toResponseBody("application/json".toMediaType())).build()
        }).build()
        val api = Retrofit.Builder().baseUrl("http://localhost/api/v1/").client(client)
            .addConverterFactory(MoshiConverterFactory.create()).build().create(AuthApi::class.java)

        api.login(mapOf("username" to "sample", "password" to "test-only"))
        api.refresh(mapOf("refresh" to "test-only"))
        api.logout("Bearer test-only", mapOf("refresh" to "test-only"))
        api.exchangeFirebase(mapOf("id_token" to "test-only"))

        assertEquals(listOf("/api/v1/auth/login/", "/api/v1/auth/refresh/", "/api/v1/auth/logout/", "/api/v1/auth/firebase/"), requests.map { it.url.encodedPath })
        assertEquals("Bearer test-only", requests[2].header("Authorization"))
        val loginBody = Buffer().also { requests[0].body!!.writeTo(it) }.readUtf8()
        val firebaseBody = Buffer().also { requests[3].body!!.writeTo(it) }.readUtf8()
        assertTrue(loginBody.contains("\"username\":\"sample\""))
        assertTrue(firebaseBody.contains("\"id_token\":\"test-only\""))
    }
}
