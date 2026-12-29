package dev.quando.client.connection

actual fun systemClock(): Clock = object : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}