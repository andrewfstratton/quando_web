package dev.quando.client.connection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Unit tests for the persisted connection-history model: the line-based
 * storage format, the attempt/success recording rules, and the UTC date
 * rendering shown next to previous connections.
 */
class ConnectionHistoryTest {

    @Test
    fun formatAndParseRoundTrip() {
        val entries = listOf(
            ConnectionHistoryEntry("127.0.0.1", 80, 1_000L, 2_000L),
            ConnectionHistoryEntry("example.com", 8080, 3_000L),
        )

        val text = formatConnectionHistory(entries)
        assertEquals("127.0.0.1\t80\t1000\t2000\nexample.com\t8080\t3000", text)
        assertEquals(entries, parseConnectionHistory(text))
    }

    @Test
    fun emptyTextParsesToEmptyList() {
        assertEquals(emptyList(), parseConnectionHistory(""))
        assertEquals("", formatConnectionHistory(emptyList()))
    }

    @Test
    fun malformedLinesAreSkipped() {
        val text = buildString {
            appendLine("broken\t80") // too few fields
            appendLine("\t80\t1000") // blank host
            appendLine("host\tnot-a-port\t1000") // non-numeric port
            appendLine("host\t0\t1000") // port out of range (0)
            appendLine("host\t65536\t1000") // port out of range (65536+)
            appendLine("host\t80\tnot-a-time") // non-numeric timestamp
            appendLine("valid.example\t80\t1000")
        }

        val entries = parseConnectionHistory(text)
        assertEquals(1, entries.size)
        assertEquals(ConnectionHistoryEntry("valid.example", 80, 1_000L), entries[0])
    }

    @Test
    fun attemptMovesEntryToFrontAndKeepsPreviousSuccess() {
        val entries = listOf(
            ConnectionHistoryEntry("a.example", 80, 100L, 200L),
            ConnectionHistoryEntry("b.example", 80, 300L),
        )

        val updated = recordAttemptedConnection(entries, "b.example", 80, 400L)

        assertEquals(
            listOf(
                ConnectionHistoryEntry("b.example", 80, 400L),
                ConnectionHistoryEntry("a.example", 80, 100L, 200L),
            ),
            updated,
        )
    }

    @Test
    fun attemptDoesNotEraseLastSuccessOfSameAddress() {
        val entries = listOf(
            ConnectionHistoryEntry("a.example", 80, 100L, 200L),
        )

        val updated = recordAttemptedConnection(entries, "a.example", 80, 500L)

        assertEquals(1, updated.size)
        assertEquals(500L, updated[0].lastAttemptedAtMillis)
        assertEquals(200L, updated[0].lastSuccessAtMillis)
    }

    @Test
    fun successSetsLastSuccessAndMovesToFront() {
        val entries = listOf(
            ConnectionHistoryEntry("a.example", 80, 100L),
            ConnectionHistoryEntry("b.example", 80, 300L, 350L),
        )

        val updated = recordSuccessfulConnection(entries, "a.example", 80, 600L)

        assertEquals(
            listOf(
                // A successful connect is also an attempt: both timestamps move.
                ConnectionHistoryEntry("a.example", 80, 600L, 600L),
                ConnectionHistoryEntry("b.example", 80, 300L, 350L),
            ),
            updated,
        )
    }

    @Test
    fun blankHostIsIgnored() {
        val entries = listOf(ConnectionHistoryEntry("a.example", 80, 100L))

        assertEquals(entries, recordAttemptedConnection(entries, "   ", 80, 200L))
        assertEquals(entries, recordSuccessfulConnection(entries, "   ", 80, 200L))
    }

    @Test
    fun utcDateTextFormatsKnownDates() {
        assertEquals("1970-01-01", utcDateText(0L))
        assertEquals("1970-01-02", utcDateText(86_400_000L))
        assertEquals("2024-01-01", utcDateText(1_704_067_200_000L))
        assertEquals("2024-02-29", utcDateText(1_709_164_800_000L))
        // One millisecond before the epoch is still 1969-12-31 in UTC.
        assertEquals("1969-12-31", utcDateText(-1L))
    }

    @Test
    fun entriesWithoutSuccessHaveNullSuccessDate() {
        val text = formatConnectionHistory(
            listOf(ConnectionHistoryEntry("host.example", 80, 1_000L)),
        )
        val entry = parseConnectionHistory(text).single()
        assertNull(entry.lastSuccessAtMillis)
    }
}