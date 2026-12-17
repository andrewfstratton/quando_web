package dev.quando.client.connection

import dev.quando.client.seams.WebSocketListener
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConnectionStateMachineTest {

    private class FakeClock : Clock {
        override fun nowMillis(): Long = 0L
    }

    /** A fake WebSocket session the test drives lifecycle events through. */
    private class FakeSession(private val listener: WebSocketListener) : WebSocketSession {
        val sentMessages = mutableListOf<String>()
        var closeCount = 0

        override fun send(text: String) {
            sentMessages.add(text)
        }

        override fun close() {
            closeCount++
        }

        fun emitOpen() = listener.onOpen()
        fun emitMessage(text: String) = listener.onMessage(text)
        fun emitClose() = listener.onClose()
        fun emitError(error: Throwable) = listener.onError(error)
    }

    private class FakeOpener : WebSocketOpener {
        val sessions = mutableListOf<FakeSession>()

        override fun open(listener: WebSocketListener): WebSocketSession =
            FakeSession(listener).also { sessions.add(it) }

        val lastSession: FakeSession
            get() = sessions.last()
    }

    private class ScheduledAttempt(val delayMillis: Long, val task: () -> Unit)

    /** Captures scheduled reconnect tasks so backoff is asserted deterministically. */
    private class FakeScheduler : ReconnectScheduler {
        val scheduled = mutableListOf<ScheduledAttempt>()

        override fun schedule(delayMillis: Long, task: () -> Unit) {
            scheduled.add(ScheduledAttempt(delayMillis, task))
        }

        val lastDelayMillis: Long
            get() = scheduled.last().delayMillis

        fun runLastAttempt() {
            scheduled.last().task()
        }
    }

    private class FakeConfigLoader : ConfigLoader {
        var loadCount = 0
            private set

        override fun loadConfig() {
            loadCount++
        }
    }

    private class FakeListener : ConnectionStateListener {
        val statuses = mutableListOf<ConnectionStatus>()
        val errors = mutableListOf<String>()

        override fun onStatusChanged(status: ConnectionStatus) {
            statuses.add(status)
        }

        override fun onError(message: String) {
            errors.add(message)
        }
    }

    /** Wires a state machine with a fake for every seam. */
    private class Harness {
        val opener = FakeOpener()
        val scheduler = FakeScheduler()
        val configLoader = FakeConfigLoader()
        val listener = FakeListener()
        val machine = ConnectionStateMachine(
            opener = opener,
            scheduler = scheduler,
            configLoader = configLoader,
            policy = ReconnectPolicy(clock = FakeClock()),
            listener = listener,
        )

        val lastSession: FakeSession
            get() = opener.sessions.last()
    }

    @Test
    fun testOpenConnectsAndLoadsConfig() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        assertEquals(ConnectionStatus.CONNECTED, h.machine.status)
        assertEquals(listOf(ConnectionStatus.CONNECTED), h.listener.statuses)
        assertEquals(1, h.configLoader.loadCount, "config is fetched when the connection opens")
    }

    @Test
    fun testConfigChangedRefetchesConfig() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.lastSession.emitMessage("""{"action": "config_changed"}""")

        assertEquals(2, h.configLoader.loadCount, "config_changed triggers a refetch")
        assertTrue(h.listener.errors.isEmpty())
    }

    @Test
    fun testErrorFrameIsSurfaced() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.lastSession.emitMessage("""{"error": true, "message": "invalid action"}""")

        assertEquals(listOf("invalid action"), h.listener.errors)
        assertEquals(1, h.configLoader.loadCount, "error frames do not reload the config")
    }

    @Test
    fun testErrorFrameWithoutMessageFallsBackToUnknownError() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.lastSession.emitMessage("""{"error": true}""")
        h.lastSession.emitMessage("""{"error": true, "message": ""}""")

        assertEquals(listOf("Unknown error", "Unknown error"), h.listener.errors)
    }

    @Test
    fun testUnrecognizedFramesAreIgnored() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.lastSession.emitMessage("not json")
        h.lastSession.emitMessage("""{"action": "something_new"}""")

        assertEquals(1, h.configLoader.loadCount)
        assertTrue(h.listener.errors.isEmpty())
        assertEquals(listOf(ConnectionStatus.CONNECTED), h.listener.statuses)
    }

    @Test
    fun testDisconnectSchedulesFirstAttemptAtOneSecond() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.lastSession.emitClose()

        assertEquals(ConnectionStatus.DISCONNECTED, h.machine.status)
        assertEquals(
            listOf(ConnectionStatus.CONNECTED, ConnectionStatus.DISCONNECTED),
            h.listener.statuses,
        )
        assertEquals(1, h.scheduler.scheduled.size)
        assertEquals(1000L, h.scheduler.lastDelayMillis)
    }

    @Test
    fun testFailedReconnectAttemptDoublesDelay() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()
        h.lastSession.emitClose()
        assertEquals(1000L, h.scheduler.lastDelayMillis)

        // The first reconnect attempt closes without opening: delay doubles.
        h.scheduler.runLastAttempt()
        assertEquals(2, h.opener.sessions.size)
        h.lastSession.emitClose()
        assertEquals(2000L, h.scheduler.lastDelayMillis)

        // A second failed attempt doubles again.
        h.scheduler.runLastAttempt()
        h.lastSession.emitClose()
        assertEquals(4000L, h.scheduler.lastDelayMillis)
    }

    @Test
    fun testInitialConnectionFailureRetriesAtOneSecond() {
        val h = Harness()
        h.machine.connect()

        // The initial connection closes without opening; legacy ws.js still
        // retries after 1000 ms before the delay starts doubling.
        h.lastSession.emitClose()
        assertEquals(1000L, h.scheduler.lastDelayMillis)

        h.scheduler.runLastAttempt()
        h.lastSession.emitClose()
        assertEquals(2000L, h.scheduler.lastDelayMillis)

        assertEquals(ConnectionStatus.DISCONNECTED, h.machine.status)
        assertTrue(h.listener.statuses.isEmpty(), "status never left DISCONNECTED")
    }

    @Test
    fun testSuccessfulReopenResetsBackoff() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()
        h.lastSession.emitClose()
        assertEquals(1000L, h.scheduler.lastDelayMillis)

        // The reconnect attempt opens successfully.
        h.scheduler.runLastAttempt()
        h.lastSession.emitOpen()
        assertEquals(ConnectionStatus.CONNECTED, h.machine.status)
        assertEquals(2, h.configLoader.loadCount, "config is refetched on reopen")

        // A subsequent disconnect starts from the initial delay again.
        h.lastSession.emitClose()
        assertEquals(1000L, h.scheduler.lastDelayMillis)
    }

    @Test
    fun testErrorIsTerminalAndTrailingCloseIsIgnored() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        // OkHttp reports the failure without a following close; the browser
        // fires error and then close, which must not schedule a second
        // reconnect.
        h.lastSession.emitError(RuntimeException("boom"))
        h.lastSession.emitClose()

        assertEquals(ConnectionStatus.DISCONNECTED, h.machine.status)
        assertEquals(1, h.scheduler.scheduled.size, "only one reconnect is scheduled")
        assertEquals(1000L, h.scheduler.lastDelayMillis)
    }

    @Test
    fun testStopClosesSessionAndSuppressesReconnect() {
        val h = Harness()
        h.machine.connect()
        h.lastSession.emitOpen()

        h.machine.stop()

        assertEquals(1, h.lastSession.closeCount, "stop closes the live session")
        assertEquals(ConnectionStatus.DISCONNECTED, h.machine.status)
        assertTrue(h.scheduler.scheduled.isEmpty(), "stop schedules no reconnect")

        // A close/error arriving after stop must not resurrect the connection.
        h.lastSession.emitClose()
        h.lastSession.emitError(RuntimeException("late failure"))
        assertTrue(h.scheduler.scheduled.isEmpty())
        assertEquals(1, h.opener.sessions.size)
    }
}
