package dev.quando.client.connection

import kotlin.time.TimeSource

/**
 * Production [Clock] for wasmJs. [Clock] only promises meaningful deltas
 * ("Current time in milliseconds. Only deltas are meaningful"), so a
 * monotonic source is sufficient and avoids JS interop for wall-clock time.
 */
actual fun systemClock(): Clock {
    val start = TimeSource.Monotonic.markNow()
    return object : Clock {
        override fun nowMillis(): Long = start.elapsedNow().inWholeMilliseconds
    }
}