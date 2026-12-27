package org.balmitr.app.data.network

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

/** Raw responses require validation; these calls do not grant offline access. */
interface ChildApi {
    @POST("sync/push/")
    suspend fun syncPush(@Body body: RequestBody, @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("sync/pull/")
    suspend fun syncPull(@Query("centre_id") centre: String, @Query("entity_type") kind: String,
                         @Query("updated_since") since: String?, @Query("cursor") cursor: String?,
                         @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("centres/{id}/risk/")
    suspend fun risks(@Path("id") id: String, @Query("page") page: Int,
                      @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("children/{id}/recommendations/")
    suspend fun recommendations(@Path("id") id: String, @Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("children/{id}/recommendations/")
    suspend fun suggestMeals(@Path("id") id: String, @Body body: RequestBody,
                             @Tag session: SessionSnapshot): Response<ResponseBody>

    @POST("children/{id}/recommendations/feedback/")
    suspend fun rateMeal(@Path("id") id: String, @Body body: RequestBody,
                         @Tag session: SessionSnapshot): Response<ResponseBody>

    @GET("foods/catalogue/")
    suspend fun foodCatalogue(@Tag session: SessionSnapshot? = null): Response<ResponseBody>
    @GET("children/{id}/assessment-history/")
    suspend fun assessments(@Path("id") id: String, @Query("page") page: Int = 1,
                            @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @GET("growth/reference-curves/")
    suspend fun curves(@Query("indicator") indicator: String, @Query("sex") sex: String,
                       @Query("page") page: Int = 1, @Tag session: SessionSnapshot? = null): Response<ResponseBody>
    @GET("children/{id}/")
    suspend fun child(@Path("id") id: String, @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @GET("children/{id}/measurements/")
    suspend fun measurements(@Path("id") id: String, @Query("page") page: Int = 1,
                             @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @POST("children/{id}/measurements/")
    suspend fun createMeasurement(@Path("id") id: String, @Body body: RequestBody,
                                  @Tag session: SessionSnapshot? = null): Response<ResponseBody>
    @GET("users/me/")
    suspend fun currentUser(@Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @GET("centres/")
    suspend fun centres(@Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @GET("children/")
    suspend fun children(@Query("centre_id") centreId: String, @Query("search") search: String? = null,
                         @Query("page") page: Int = 1, @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @GET("children/deleted/")
    suspend fun deletedChildren(@Query("centre_id") centreId: String, @Query("after") after: String? = null,
                                @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @POST("children/")
    suspend fun register(@Body body: RequestBody, @Tag session: SessionSnapshot? = null): Response<ResponseBody>

    @PUT("children/{id}/")
    suspend fun update(@Path("id") id: String, @Body body: RequestBody, @Tag session: SessionSnapshot? = null): Response<ResponseBody>
}
