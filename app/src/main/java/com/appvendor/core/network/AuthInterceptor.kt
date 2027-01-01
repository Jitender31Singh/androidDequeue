package com.appvendor.core.network

import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val getToken: () -> String?,
    private val onUnauthorized: () -> Unit = {}
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val token = getToken()

        val requestBuilder = originalRequest.newBuilder()
        val hasToken = !token.isNullOrEmpty()
        if (hasToken) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val response = chain.proceed(requestBuilder.build())

        val path = originalRequest.url.encodedPath
        val isAuthEndpoint = path.contains("/auth/login") ||
            path.contains("/auth/register") ||
            path.contains("/auth/logout")
        if (response.code == 401 && hasToken && !isAuthEndpoint) {
            onUnauthorized()
        }

        return response
    }
}
