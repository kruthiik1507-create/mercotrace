package com.mercotrace.app.data

import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.mercotrace.app.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import retrofit2.Retrofit
import java.io.IOException
import java.util.concurrent.TimeUnit

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

class Network(private val tokens: TokenStore, private val onSessionExpired: () -> Unit) {

    private val base: String = BuildConfig.API_BASE_URL
    private val contentType = "application/json".toMediaType()

    private val headers = Interceptor { chain ->
        val b = chain.request().newBuilder()
            .header("X-Client-Id", tokens.clientId)
            .header("X-Client-Platform", "android")
        tokens.accessToken?.let { b.header("Authorization", "Bearer $it") }
        chain.proceed(b.build())
    }

    private val plainClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .build()

    private val refreshService: RefreshService = Retrofit.Builder()
        .baseUrl(base)
        .client(plainClient)
        .addConverterFactory(AppJson.asConverterFactory(contentType))
        .build()
        .create(RefreshService::class.java)

    /** Refresh the token pair. Returns true on success. Synchronized so parallel 401s refresh once. */
    @Synchronized
    fun refreshBlocking(failedAccessToken: String?): Boolean {
        // Another thread already refreshed while we were waiting.
        if (failedAccessToken != null && tokens.accessToken != null && tokens.accessToken != failedAccessToken) return true
        val rt = tokens.refreshToken ?: return false
        return try {
            val res = refreshService.refresh(RefreshRequest(rt)).execute()
            val body = res.body()
            if (res.isSuccessful && body != null) {
                tokens.save(body.accessToken, body.refreshToken)
                tokens.cachedUserJson = AppJson.encodeToString(User.serializer(), body.user)
                true
            } else {
                if (res.code() == 401 || res.code() == 403) {
                    tokens.clear()
                    onSessionExpired()
                }
                false
            }
        } catch (e: IOException) {
            false // offline: keep the session, try again later
        }
    }

    private val authenticator = Authenticator { _: Route?, response: Response ->
        val path = response.request.url.encodedPath
        if (path.startsWith("/api/auth/") || responseCount(response) >= 2) return@Authenticator null
        val failed = response.request.header("Authorization")?.removePrefix("Bearer ")
        if (!refreshBlocking(failed)) return@Authenticator null
        val newToken = tokens.accessToken ?: return@Authenticator null
        response.request.newBuilder().header("Authorization", "Bearer $newToken").build()
    }

    private fun responseCount(r: Response): Int {
        var n = 1
        var p = r.priorResponse
        while (p != null) { n++; p = p.priorResponse }
        return n
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .addInterceptor(headers)
        .authenticator(authenticator)
        .build()

    /** Separate client for the WebSocket: protocol-level pings detect dead connections. */
    val wsClient: OkHttpClient = client.newBuilder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    val api: ApiService = Retrofit.Builder()
        .baseUrl(base)
        .client(client)
        .addConverterFactory(AppJson.asConverterFactory(contentType))
        .build()
        .create(ApiService::class.java)

    fun webSocketRequest(): Request {
        val url = base.replaceFirst("http", "ws").trimEnd('/') + "/ws?token=" + (tokens.accessToken ?: "")
        return Request.Builder().url(url).build()
    }
}

/** Runs an API call and converts failures into a readable [ApiException]. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: HttpException) {
    val detail = try {
        e.response()?.errorBody()?.string()?.let { AppJson.decodeFromString(ErrorBody.serializer(), it).detail }
    } catch (_: Exception) {
        null
    }
    val msg = when {
        e.code() >= 500 -> "The server had a problem. Please try again in a moment."
        detail != null -> detail
        e.code() == 401 -> "Your session has expired. Please sign in again."
        else -> "Request failed (${e.code()})"
    }
    Result.failure(ApiException(e.code(), msg))
} catch (e: IOException) {
    Result.failure(ApiException(0, "Cannot reach the server. Check your internet connection."))
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(ApiException(-1, e.message ?: "Unexpected error"))
}

/** For endpoints returning Response<Unit> (204). */
suspend fun apiUnit(block: suspend () -> retrofit2.Response<Unit>): Result<Unit> = apiCall {
    val r = block()
    if (!r.isSuccessful) throw HttpException(r)
}
