package dev.quando.client.connection

/**
 * A previously attempted server connection, persisted client-side so the
 * user can pick from previous connections instead of retyping the address.
 *
 * [lastAttemptedAtMillis] is when the address was last connected to (the
 * client records an attempt on every connect, including the automatic
 * startup connect). [lastSuccessAtMillis] is when the connection to this
 * address last opened successfully; null until the first success.
 */
data class ConnectionHistoryEntry(
    val host: String,
    val port: Int,
    val lastAttemptedAtMillis: Long,
    val lastSuccessAtMillis: Long? = null,
)

private const val FIELD_SEPARATOR = '\t'
private const val ENTRY_SEPARATOR = '\n'

/**
 * Serializes [entries] to the line-based format the platform persistence
 * seams store. One entry per line, tab-separated fields:
 * `host, port, lastAttemptedAtMillis[, lastSuccessAtMillis]`.
 */
fun formatConnectionHistory(entries: List<ConnectionHistoryEntry>): String =
    entries.joinToString(ENTRY_SEPARATOR.toString()) { entry ->
        buildString {
            append(sanitizeHost(entry.host))
            append(FIELD_SEPARATOR)
            append(entry.port)
            append(FIELD_SEPARATOR)
            append(entry.lastAttemptedAtMillis)
            val success = entry.lastSuccessAtMillis
            if (success != null) {
                append(FIELD_SEPARATOR)
                append(success)
            }
        }
    }

/**
 * Parses the stored history format. Malformed lines (blank, missing
 * fields, non-numeric port or timestamps, blank host) are skipped so a
 * corrupted entry never breaks the list.
 */
fun parseConnectionHistory(text: String): List<ConnectionHistoryEntry> =
    text.lineSequence().mapNotNull { line -> parseConnectionHistoryEntry(line) }.toList()

private fun parseConnectionHistoryEntry(line: String): ConnectionHistoryEntry? {
    val fields = line.split(FIELD_SEPARATOR)
    if (fields.size < 3) return null
    val host = fields[0].trim()
    if (host.isEmpty()) return null
    val port = fields[1].toIntOrNull() ?: return null
    if (port < MIN_HISTORY_PORT || port > MAX_HISTORY_PORT) return null
    val attempted = fields[2].toLongOrNull() ?: return null
    val success = if (fields.size >= 4 && fields[3].isNotEmpty()) {
        fields[3].toLongOrNull() ?: return null
    } else {
        null
    }
    return ConnectionHistoryEntry(host, port, attempted, success)
}

/**
 * Records a connection attempt to [host]:[port]. The entry moves to the
 * front (most recent first); an entry for the same address is updated in
 * place rather than duplicated, and its previous last-success date is
 * kept — a failed attempt does not erase the last known success.
 */
fun recordAttemptedConnection(
    entries: List<ConnectionHistoryEntry>,
    host: String,
    port: Int,
    nowMillis: Long,
): List<ConnectionHistoryEntry> {
    val cleanHost = host.trim()
    if (cleanHost.isEmpty()) return entries
    val previous = entries.firstOrNull { it.host == cleanHost && it.port == port }
    val entry = ConnectionHistoryEntry(
        host = cleanHost,
        port = port,
        lastAttemptedAtMillis = nowMillis,
        lastSuccessAtMillis = previous?.lastSuccessAtMillis,
    )
    return listOf(entry) + entries.filterNot { it.host == cleanHost && it.port == port }
}

/**
 * Records a successful connection to [host]:[port]: the entry moves to the
 * front and both timestamps become [nowMillis] — a successful connect is
 * also an attempt.
 */
fun recordSuccessfulConnection(
    entries: List<ConnectionHistoryEntry>,
    host: String,
    port: Int,
    nowMillis: Long,
): List<ConnectionHistoryEntry> {
    val cleanHost = host.trim()
    if (cleanHost.isEmpty()) return entries
    val previous = entries.firstOrNull { it.host == cleanHost && it.port == port }
    val entry = ConnectionHistoryEntry(
        host = cleanHost,
        port = port,
        lastAttemptedAtMillis = nowMillis,
        lastSuccessAtMillis = nowMillis,
    )
    return listOf(entry) + entries.filterNot { it.host == cleanHost && it.port == port }
}

/** Hosts must not contain the field/entry separators; sanitize defensively. */
private fun sanitizeHost(host: String): String =
    host.map { char ->
        if (char == FIELD_SEPARATOR || char == ENTRY_SEPARATOR || char == '\r') ' ' else char
    }.joinToString("")

/**
 * Formats [millis] as a UTC calendar date (`yyyy-MM-dd`), used for the
 * last-success date shown next to previous connections.
 */
fun utcDateText(millis: Long): String {
    val days = if (millis >= 0) {
        millis / 86_400_000L
    } else {
        (millis - 86_399_999L) / 86_400_000L
    }
    // civil_from_days (Howard Hinnant's algorithm), valid for any day number.
    val z = days + 719468
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val day = doy - (153 * mp + 2) / 5 + 1
    val month = if (mp < 10) mp + 3 else mp - 9
    var year = yoe + era * 400
    if (month <= 2) year += 1
    return "${pad2(year)}-${pad2(month)}-${pad2(day)}"
}

private fun pad2(value: Long): String = if (value < 10) "0$value" else "$value"

private const val MIN_HISTORY_PORT = 1
private const val MAX_HISTORY_PORT = 65535