/*
 * WHAT: Tests cancellable HTTP waiting and existing error text without a network connection.
 * HOW: A fake OkHttp Call supplies callbacks; coroutine cancellation must reach cancel().
 */
package com.flux.englishtutor.prompt

import java.io.IOException
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.Assert.*
import org.junit.Test

class HttpCallTest {
    @Test fun successfulResponseReturnsItsBody() {
        runBlocking {
            val call = FakeCall()
            val pending = async(start = CoroutineStart.UNDISPATCHED) { call.awaitBody() }
            call.respond(200, "content")
            assertEquals("content", pending.await())
        }
    }

    @Test fun httpFailureKeepsTheApiErrorMessage() {
        runBlocking {
            val call = FakeCall()
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                try { call.awaitBody(); null } catch (e: IOException) { e.message }
            }
            call.respond(429, """{"error":{"message":"Quota exceeded"}}""")
            assertEquals("Quota exceeded", pending.await())
        }
    }

    @Test fun nonJsonHttpFailureUsesItsStatus() {
        runBlocking {
            val call = FakeCall()
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                try { call.awaitBody(); null } catch (e: IOException) { e.message }
            }
            call.respond(503, "Service unavailable")
            assertEquals("HTTP 503", pending.await())
        }
    }

    @Test fun cancellationCancelsTheUnderlyingCallAndIgnoresItsLateFailure() {
        runBlocking {
            val call = FakeCall()
            val pending = async(start = CoroutineStart.UNDISPATCHED) { call.awaitBody() }
            assertTrue(call.isExecuted())
            pending.cancelAndJoin()
            assertTrue(call.isCanceled())
            call.callback.onFailure(call, IOException("Canceled"))
            assertTrue(pending.isCancelled)
        }
    }

    private class FakeCall : Call {
        lateinit var callback: Callback
        private var executed = false
        private var canceled = false
        private val request = Request.Builder().url("https://example.test/").build()
        override fun request(): Request = request
        override fun execute(): Response = throw UnsupportedOperationException()
        override fun enqueue(responseCallback: Callback) { executed = true; callback = responseCallback }
        override fun cancel() { canceled = true }
        override fun isExecuted(): Boolean = executed
        override fun isCanceled(): Boolean = canceled
        override fun timeout(): Timeout = Timeout()
        override fun clone(): Call = FakeCall()
        override fun addEventListener(eventListener: EventListener) = Unit
        override fun <T : Any> tag(type: KClass<T>): T? = null
        override fun <T> tag(type: Class<out T>): T? = null
        override fun <T : Any> tag(type: KClass<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
        override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
        fun respond(code: Int, body: String) {
            callback.onResponse(this, Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("Test response").body(body.toResponseBody()).build())
        }
    }
}
