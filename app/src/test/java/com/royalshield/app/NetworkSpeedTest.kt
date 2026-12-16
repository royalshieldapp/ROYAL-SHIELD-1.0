package com.royalshield.app

import com.royalshield.app.data.selectSpeedEndpoint
import com.royalshield.app.data.uploadConfirmed
import org.junit.Assert.*
import org.junit.Test

class NetworkSpeedTest {
    @Test fun prefersVersionedEndpointAndFallsBackOnlyWhenMissing() {
        val calls = mutableListOf<String>()
        val first = selectSpeedEndpoint("") { calls.add(it); 23 }
        assertEquals("/api/v1/system/speed-test" to 23, first)
        assertEquals(1, calls.size)
        val second = selectSpeedEndpoint("") { if (it.startsWith("/api/v1/")) null else 30 }
        assertEquals("/api/system/speed-test" to 30, second)
    }

    @Test fun failuresDoNotTriggerASecondRequest() {
        var calls = 0
        assertThrows(IllegalStateException::class.java) {
            selectSpeedEndpoint("") { calls++; error("offline") }
        }
        assertEquals(1, calls)
    }

    @Test fun requiresFullUploadAcknowledgement() {
        assertTrue(uploadConfirmed("""{"bytesReceived":1024}""", 1024))
        for (invalid in listOf("{}", "not json", """{"bytesReceived":12}""", """{"bytesReceived":"1024"}""")) {
            assertFalse(uploadConfirmed(invalid, 1024))
        }
    }
}
