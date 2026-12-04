package com.mercotrace.app.realtime

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import android.util.Log
import com.mercotrace.app.data.AppJson
import com.mercotrace.app.data.Network
import com.mercotrace.app.data.RealtimeEvent
import com.mercotrace.app.data.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min
import kotlin.random.Random

enum class RealtimeStatus { CONNECTING, LIVE, OFFLINE }

/**
 * WebSocket connection to /ws with automatic reconnection:
 *  - exponential back-off with jitter (1 s → 30 s); immediate retry when the network comes back
 *  - OkHttp ping frames every 20 s detect half-open connections
 *  - close 4401 → refresh tokens and reconnect; 4403 → account disabled, sign out
 *  - events are de-duplicated by id; [resync] fires after every reconnect so screens re-fetch
 */
class RealtimeClient(
    context: Context,
    private val network: Network,
    private val tokens: TokenStore,
    private val scope: CoroutineScope,
    private val onAccountDisabled: () -> Unit,
) {
    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeEvent> = _events

    private val _resync = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val resync: SharedFlow<Unit> = _resync

    private val _status = MutableStateFlow(RealtimeStatus.OFFLINE)
    val status: StateFlow<RealtimeStatus> = _status

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var attempt = 0
    private var running = false
    private var connectedOnce = false
    private val seen = LinkedHashSet<String>()
    private val lock = Any()

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: AndroidNetwork) {
            if (running && _status.value != RealtimeStatus.LIVE) reconnectNow()
        }
    }

    fun start() {
        synchronized(lock) {
            if (running) return
            running = true
        }
        try {
            connectivity?.registerDefaultNetworkCallback(netCallback)
        } catch (_: Exception) {
        }
        open()
    }

    fun stop() {
        synchronized(lock) {
            if (!running) return
            running = false
        }
        try {
            connectivity?.unregisterNetworkCallback(netCallback)
        } catch (_: Exception) {
        }
        reconnectJob?.cancel()
        socket?.close(1000, "bye")
        socket = null
        connectedOnce = false
        _status.value = RealtimeStatus.OFFLINE
    }

    /** Called when the app returns to the foreground. */
    fun ensureConnected() {
        if (running && _status.value == RealtimeStatus.OFFLINE) reconnectNow()
    }

    private fun reconnectNow() {
        reconnectJob?.cancel()
        attempt = 0
        open()
    }

    private fun open() {
        if (!running) return
        if (tokens.accessToken == null) return
        socket?.cancel()
        _status.value = RealtimeStatus.CONNECTING
        val ws = network.wsClient.newWebSocket(network.webSocketRequest(), Listener())
        socket = ws
    }

    private fun scheduleReconnect() {
        if (!running) return
        val base = min(30_000L, 1000L shl min(attempt, 5))
        val delayMs = base / 2 + Random.nextLong(base / 2 + 1)
        attempt++
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            open()
        }
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (webSocket !== socket) return
            attempt = 0
            _status.value = RealtimeStatus.LIVE
            if (connectedOnce) _resync.tryEmit(Unit)
            connectedOnce = true
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val ev = try {
                AppJson.decodeFromString(RealtimeEvent.serializer(), text)
            } catch (e: Exception) {
                return
            }
            val id = ev.id ?: return // hello / ping / pong
            synchronized(seen) {
                if (!seen.add(id)) return
                if (seen.size > 500) seen.remove(seen.first())
            }
            _events.tryEmit(ev)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (webSocket !== socket) return
            handleClose(code)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (webSocket !== socket) return
            Log.d("Realtime", "socket failure: ${t.message}")
            handleClose(-1)
        }
    }

    private fun handleClose(code: Int) {
        _status.value = RealtimeStatus.OFFLINE
        if (!running) return
        when (code) {
            4403 -> scope.launch(Dispatchers.Main) { onAccountDisabled() }
            4401 -> scope.launch(Dispatchers.IO) {
                if (network.refreshBlocking(null)) {
                    attempt = 0
                    open()
                } else {
                    scheduleReconnect()
                }
            }
            else -> scheduleReconnect()
        }
    }
}
