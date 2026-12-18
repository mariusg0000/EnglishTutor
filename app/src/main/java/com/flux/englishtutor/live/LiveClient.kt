/*
 * WebSocket connection to the Gemini Live API (one connection; a session may use several).
 * WHAT: Sends the setup and microphone audio; reports parsed server events and an unexpected
 * end of the connection to a listener.
 * HOW: The API key travels only in the URL query. It is never logged and is masked out of
 * error messages shown to the user. Listener callbacks run on an OkHttp thread. WebSocket
 * pings detect a dead network, which would otherwise leave the socket hanging silently.
 */
package com.flux.englishtutor.live

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

class LiveClient(private val listener: Listener) {

    interface Listener {
        fun onEvent(event: ServerEvent)

        /** The connection ended without [close] being called; [message] is user-facing. */
        fun onClosed(message: String, cause: CloseCause)
    }

    @Volatile private var socket: WebSocket? = null
    @Volatile private var closedByUser = false

    fun connect(apiKey: String, setupMessage: String) {
        val request = Request.Builder().url("${LiveProtocol.ENDPOINT}?key=$apiKey").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(setupMessage)
            }

            override fun onMessage(webSocket: WebSocket, text: String) = handle(text)

            // The Live API sends its JSON messages as binary frames.
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = handle(bytes.utf8())

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                val detail = if (reason.isBlank()) "$code" else "$code: $reason"
                report("Session closed by the server ($detail).", LiveProtocol.closeCause(reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val detail = response?.let { "HTTP ${it.code}" } ?: (t.message ?: t.javaClass.simpleName)
                val cause = if (response?.code == 429) CloseCause.QuotaExhausted else CloseCause.Other
                report("Connection failed: ${detail.replace(apiKey, "***")}", cause)
            }
        })
    }

    fun send(message: String) {
        socket?.send(message)
    }

    fun close() {
        closedByUser = true
        socket?.close(1000, null)
    }

    private fun handle(text: String) {
        if (closedByUser) return
        LiveProtocol.parse(text).forEach(listener::onEvent)
    }

    private fun report(message: String, cause: CloseCause) {
        if (!closedByUser) listener.onClosed(message, cause)
    }

    private companion object {
        val http: OkHttpClient = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    }
}
