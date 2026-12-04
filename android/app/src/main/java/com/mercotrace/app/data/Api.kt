package com.mercotrace.app.data

import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** REST API shared with the website (see docs/API.md). */
interface ApiService {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    @POST("api/auth/logout")
    suspend fun logout(@Body body: RefreshRequest): Response<Unit>

    @GET("api/auth/me")
    suspend fun me(): User

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): Response<Unit>

    @GET("api/mandis")
    suspend fun mandis(): List<Mandi>

    @GET("api/dashboard")
    suspend fun dashboard(@Query("mandi_id") mandiId: Int?): Dashboard

    @GET("api/commodities")
    suspend fun commodities(@Query("mandi_id") mandiId: Int): CommodityList

    @GET("api/commodities/{id}")
    suspend fun commodity(@Path("id") id: Int): Commodity

    @POST("api/commodities")
    suspend fun createCommodity(@Body body: CommodityCreate): Commodity

    @PUT("api/commodities/{id}")
    suspend fun updateCommodity(@Path("id") id: Int, @Body body: CommodityUpdate): Commodity

    @DELETE("api/commodities/{id}")
    suspend fun deleteCommodity(@Path("id") id: Int): Response<Unit>

    @GET("api/users")
    suspend fun users(
        @Query("search") search: String?,
        @Query("role") role: String?,
        @Query("status") status: String?,
    ): UserList

    @GET("api/users/{id}")
    suspend fun user(@Path("id") id: Int): User

    @POST("api/users")
    suspend fun createUser(@Body body: UserCreate): User

    @PUT("api/users/{id}")
    suspend fun updateUser(@Path("id") id: Int, @Body body: UserUpdate): User

    @DELETE("api/users/{id}")
    suspend fun deleteUser(@Path("id") id: Int): Response<Unit>
}

/** Used only by the token authenticator (no auth header, no authenticator → no recursion). */
interface RefreshService {
    @POST("api/auth/refresh")
    fun refresh(@Body body: RefreshRequest): Call<TokenResponse>
}

class ApiException(val status: Int, override val message: String) : Exception(message)
