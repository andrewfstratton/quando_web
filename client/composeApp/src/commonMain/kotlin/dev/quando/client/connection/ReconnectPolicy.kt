package dev.quando.client.connection

/**
 * Injectable clock for time-dependent shared logic.
 *
 * Production code injects a real time source; unit tests inject a fake so
 * reconnect backoff can be asserted deterministically without real waits.
 */
interface Clock {
    /** Current time in milliseconds. Only deltas are meaningful. */
    fun nowMillis(): Long
}

/**
 * Exponential-backoff reconnect policy shared by all targets, matching the
 * legacy web client (`web/js/ws.js`):
 *
 * - the first reconnect attempt waits 1000 ms
 * - each failed attempt doubles the delay
 * - the delay is capped at 30000 ms
 * - the delay resets to 1000 ms after a successful open
 *
 * The policy is pure state above the [WebSocketClient](dev.quando.client.seams.WebSocketClient)
 * seam: it decides how long to wait and when the next attempt is due. The
 * connection state machine drives the actual WebSocket attempts.
 */
class ReconnectPolicy(
    private val clock: Clock,
    private val initialDelayMillis: Long = DEFAULT_INITIAL_DELAY_MILLIS,
    private val maxDelayMillis: Long = DEFAULT_MAX_DELAY_MILLIS,
) {
    init {
        require(initialDelayMillis > 0) { "initialDelayMillis must be positive" }
        require(maxDelayMillis >= initialDelayMillis) {
            "maxDelayMillis must be >= initialDelayMillis"
        }
    }

    /**
     * Delay for the next reconnect attempt. Doubles per failed attempt,
     * capped at [maxDelayMillis].
     */
    var currentDelayMillis: Long = initialDelayMillis
        private set

    private var nextAttemptAtMillis: Long? = null

    /**
     * Records that the connection dropped and schedules the next attempt
     * [currentDelayMillis] from now. Returns the scheduled delay.
     */
    fun onDisconnected(): Long {
        val delay = currentDelayMillis
        nextAttemptAtMillis = clock.nowMillis() + delay
        return delay
    }

    /** Records a failed attempt; the next delay doubles, capped at [maxDelayMillis]. */
    fun onAttemptFailed() {
        currentDelayMillis = (currentDelayMillis * 2).coerceAtMost(maxDelayMillis)
    }

    /** Records a successful open; resets the delay and clears any scheduled attempt. */
    fun onConnected() {
        currentDelayMillis = initialDelayMillis
        nextAttemptAtMillis = null
    }

    /** True when a scheduled attempt is due according to [clock]. */
    fun isDue(): Boolean {
        val deadline = nextAttemptAtMillis ?: return false
        return clock.nowMillis() >= deadline
    }

    companion object {
        const val DEFAULT_INITIAL_DELAY_MILLIS = 1000L
        const val DEFAULT_MAX_DELAY_MILLIS = 30000L
    }
}