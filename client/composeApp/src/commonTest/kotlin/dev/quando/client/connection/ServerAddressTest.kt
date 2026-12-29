package dev.quando.client.connection

import kotlin.test.Test
import kotlin.test.assertEquals

class ServerAddressTest {
    @Test
    fun testServerAddressUrls() {
        val addr1 = ServerAddress("127.0.0.1", 80)
        assertEquals("ws://127.0.0.1:80/ws", addr1.webSocketUrl())
        assertEquals("http://127.0.0.1:80", addr1.httpBaseUrl())

        val addr2 = ServerAddress("example.com", null, secure = true)
        assertEquals("wss://example.com/ws", addr2.webSocketUrl())
        assertEquals("https://example.com", addr2.httpBaseUrl())

        val addr3 = ServerAddress("localhost", 8080, secure = false)
        assertEquals("ws://localhost:8080/ws", addr3.webSocketUrl())
        assertEquals("http://localhost:8080", addr3.httpBaseUrl())
    }
}
