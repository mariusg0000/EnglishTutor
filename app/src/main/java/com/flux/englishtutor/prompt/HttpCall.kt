/*
 * WHAT: Awaits a text-model HTTP response without blocking the session's coroutine.
 * HOW: Coroutine cancellation cancels the underlying OkHttp call, including body reads;
 * responses close on both success and HTTP/read failure. No request data is logged.
 */
package com.flux.englishtutor.prompt

import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response

internal suspend fun Call.awaitBody(): String = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val text = response.use {
                    val body = it.body.string()
                    if (!it.isSuccessful) throw IOException(TopicProtocol.errorMessage(body) ?: "HTTP ${it.code}")
                    body
                }
                continuation.resume(text)
            } catch (e: IOException) {
                continuation.resumeWithException(e)
            }
        }
    })
}
