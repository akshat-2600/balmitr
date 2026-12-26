package org.balmitr.app.data.network

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface CareApi {
    @GET("{resource}/")
    suspend fun list(@Path("resource") resource: String, @Query("centre_id") centre: String,
                     @Query("page") page: Int, @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("{resource}/{id}/")
    suspend fun get(@Path("resource") resource: String, @Path("id") id: String,
                    @Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("{resource}/")
    suspend fun create(@Path("resource") resource: String, @Body body: RequestBody,
                       @Tag session: SessionSnapshot): Response<ResponseBody>

    @PATCH("{resource}/{id}/")
    suspend fun update(@Path("resource") resource: String, @Path("id") id: String,
                       @Body body: RequestBody, @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("interventions/{id}/outcome/")
    suspend fun outcome(@Path("id") id: String, @Tag session: SessionSnapshot): Response<ResponseBody>

    @PUT("devices/{id}/")
    suspend fun register(@Path("id") id: String, @Body body: RequestBody,
                         @Tag session: SessionSnapshot): Response<Unit>

    @DELETE("devices/{id}/")
    suspend fun unregister(@Path("id") id: String, @Tag session: SessionSnapshot): Response<Unit>
}
