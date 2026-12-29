package dev.quando.client.connection

import dev.quando.client.network.ServerFrame
import dev.quando.client.network.ServerFrameDecoder
import dev.quando.client.seams.WebSocketListener

/** Lifecycle status of the server connection. */
enum class ConnectionStatus {
    CONNECTED,
    DISCONNECTED,
}

/**
 * A live WebSocket connection the state machine can send over and close.
 *
 * Platform implementations adapt the
 * [WebSocketClient](dev.quando.client.seams.WebSocketClient) seam; production
 * wiring lands in a later task.
 */
interface WebSocketSession {
    fun send(text: String)
    fun close()
}

/**
 * Opens a new WebSocket connection to the server.
 *
 * [listener] receives the connection's lifecycle events (open, frames,
 * close, failure), mirroring the platform client's callbacks.
 */
fun interface WebSocketOpener {
    fun open(listener: WebSocketListener): WebSocketSession
}

/**
 * Triggers a fetch of `GET /api/config`.
 *
 * The production implementation performs the HTTP request through the
 * [HttpJson](dev.quando.client.seams.HttpJson) seam; the state machine only
 * decides when to fetch.
 */
fun interface ConfigLoader {
    fun loadConfig()
}

/**
 * Schedules delayed reconnect attempts.
 *
 * The production implementation delays via platform timers; tests inject a
 * fake that captures scheduled tasks so backoff can be asserted
 * deterministically.
 */
fun interface ReconnectScheduler {
    fun schedule(delayMillis: Long, task: () -> Unit)
}

/** Notified of connection status transitions and server-reported errors. */
interface ConnectionStateListener {
    /** The connection status changed to [status]. */
    fun onStatusChanged(status: ConnectionStatus)

    /** The server reported an error via an `{error, message}` frame. */
    fun onError(message: String)
}

/**
 * Connection state machine shared by all targets.
 *
 * Owns the connection lifecycle on top of injected seams so all logic runs
 * synchronously in commonMain and can be unit-tested with fakes:
 *
 * - opening a connection transitions the status to
 *   [ConnectionStatus.CONNECTED] and loads the config, matching the legacy
 *   `grid.js` `checkConfigAfterConnect` on open
 * - `config_changed` frames refetch the config (live reload)
 * - `{error, message}` frames are surfaced to the [ConnectionStateListener]
 * - closes schedule reconnects through the [ReconnectPolicy] backoff,
 *   matching legacy `ws.js`: the first attempt waits 1000 ms, each failed
 *   attempt doubles the delay (capped), and a successful open resets it
 */
class ConnectionStateMachine(
    private val opener: WebSocketOpener,
    private val scheduler: ReconnectScheduler,
    private val configLoader: ConfigLoader,
    private val policy: ReconnectPolicy,
    private val listener: ConnectionStateListener,
) : WebSocketListener {

    /** Current connection status; starts disconnected until the first open. */
    var status: ConnectionStatus = ConnectionStatus.DISCONNECTED
        private set

    /**
     * Sends [text] over the current WebSocket session, if connected.
     *
     * Matches legacy `ws.send` semantics: silently drops the message when
     * there is no open session.
     */
    fun send(text: String) {
        session?.send(text)
    }

    private var session: WebSocketSession? = null
    private var sessionOpened = false
    private var sessionIsReconnectAttempt = false
    private var errorReported = false
    private var stopped = false

    /** Opens the initial connection to the server. */
    fun connect() {
        stopped = false
        startSession(reconnectAttempt = false)
    }

    /**
     * Intentional teardown: closes the current session and suppresses
     * reconnect scheduling until [connect] is called again. Used when the
     * user leaves the settings screen or the app shuts down.
     */
    fun stop() {
        if (stopped) return
        stopped = true
        val current = session
        session = null
        sessionOpened = false
        sessionIsReconnectAttempt = false
        current?.close()
        updateStatus(ConnectionStatus.DISCONNECTED)
    }

    private fun startSession(reconnectAttempt: Boolean) {
        session = opener.open(this)
        sessionOpened = false
        sessionIsReconnectAttempt = reconnectAttempt
        errorReported = false
    }

    override fun onOpen() {
        sessionOpened = true
        errorReported = false
        policy.onConnected()
        updateStatus(ConnectionStatus.CONNECTED)
        configLoader.loadConfig()
    }

    override fun onMessage(text: String) {
        when (val frame = ServerFrameDecoder.decode(text)) {
            ServerFrame.ConfigChanged -> configLoader.loadConfig()
            is ServerFrame.Error -> listener.onError(frame.message)
            null -> Unit // unrecognized or non-JSON frames are ignored
        }
    }

    override fun onClose() {
        // Browsers fire onerror before onclose; the error already handled the
        // connection loss, so ignore the trailing close.
        if (errorReported) return
        handleConnectionLost()
    }

    override fun onError(error: Throwable) {
        // OkHttp reports failures without a following onClosed, so treat the
        // error as terminal for this session and handle the loss here.
        errorReported = true
        handleConnectionLost()
    }

    private fun handleConnectionLost() {
        // A trailing close/error after an intentional stop() must not
        // schedule a reconnect.
        if (stopped) return
        session = null
        val wasConnected = sessionOpened
        sessionOpened = false
        if (wasConnected) {
            updateStatus(ConnectionStatus.DISCONNECTED)
        } else if (sessionIsReconnectAttempt) {
            // A scheduled reconnect attempt closed without opening: back off
            // further before the next attempt.
            policy.onAttemptFailed()
        }
        sessionIsReconnectAttempt = false
        val delay = policy.onDisconnected()
        scheduler.schedule(delay) { startSession(reconnectAttempt = true) }
    }

    private fun updateStatus(newStatus: ConnectionStatus) {
        if (status == newStatus) return
        status = newStatus
        listener.onStatusChanged(newStatus)
    }
}
