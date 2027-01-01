package com.appvendor.core.network

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthInterceptorTest {

    private fun buildResponse(request: Request, code: Int): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Status $code")
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun `adds bearer token and triggers onUnauthorized on 401 for protected endpoint`() {
        val onUnauthorized = mockk<() -> Unit>(relaxed = true)
        val interceptor = AuthInterceptor(
            getToken = { "expired-token" },
            onUnauthorized = onUnauthorized
        )
        val request = Request.Builder().url("https://example.com/api/v1/orders").build()
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers {
            val req = firstArg<Request>()
            assertEquals("Bearer expired-token", req.header("Authorization"))
            buildResponse(req, 401)
        }

        val response = interceptor.intercept(chain)

        assertEquals(401, response.code)
        verify(exactly = 1) { onUnauthorized.invoke() }
    }

    @Test
    fun `does not trigger onUnauthorized on 401 for login endpoint`() {
        val onUnauthorized = mockk<() -> Unit>(relaxed = true)
        val interceptor = AuthInterceptor(
            getToken = { "some-token" },
            onUnauthorized = onUnauthorized
        )
        val request = Request.Builder().url("https://example.com/api/v1/auth/login").build()
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers { buildResponse(firstArg(), 401) }

        interceptor.intercept(chain)

        verify(exactly = 0) { onUnauthorized.invoke() }
    }

    @Test
    fun `does not trigger onUnauthorized when no token is present`() {
        val onUnauthorized = mockk<() -> Unit>(relaxed = true)
        val interceptor = AuthInterceptor(
            getToken = { null },
            onUnauthorized = onUnauthorized
        )
        val request = Request.Builder().url("https://example.com/api/v1/orders").build()
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers { buildResponse(firstArg(), 401) }

        interceptor.intercept(chain)

        verify(exactly = 0) { onUnauthorized.invoke() }
    }

    @Test
    fun `does not trigger onUnauthorized on 403 or 200`() {
        val onUnauthorized = mockk<() -> Unit>(relaxed = true)
        val interceptor = AuthInterceptor(
            getToken = { "valid-token" },
            onUnauthorized = onUnauthorized
        )
        val request = Request.Builder().url("https://example.com/api/v1/orders").build()
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers { buildResponse(firstArg(), 403) }

        interceptor.intercept(chain)

        verify(exactly = 0) { onUnauthorized.invoke() }
    }
}
