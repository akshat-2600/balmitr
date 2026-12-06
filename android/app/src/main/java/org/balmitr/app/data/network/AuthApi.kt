package org.balmitr.app.data.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** Raw responses must be validated before tokens are stored or used. */
interface AuthApi {
    @POST("auth/login/")
    suspend fun login(@Body body: Map<String, String>): Response<ResponseBody>

    @POST("auth/firebase/")
    suspend fun exchangeFirebase(@Body body: Map<String, String>): Response<ResponseBody>

    @POST("auth/refresh/")
    suspend fun refresh(@Body body: Map<String, String>): Response<ResponseBody>

    @POST("auth/logout/")
    suspend fun logout(@Header("Authorization") authorization: String, @Body body: Map<String, String>): Response<ResponseBody>
}
