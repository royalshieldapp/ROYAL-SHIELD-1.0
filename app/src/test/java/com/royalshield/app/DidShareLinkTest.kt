package com.royalshield.app

import com.royalshield.app.managers.DidManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DidShareLinkTest {
    private val base = "https://studio.d-id.com/agents/share"

    @Test
    fun preservesAgentAndEncodedShareKey() {
        assertEquals(
            "$base?id=v2_agt_example&key=example%2Btest%3D%3D",
            DidManager.parseShareLink(
                " $base?key=example%2Btest%3D%3D&utm_source=copy&id=v2_agt_example "
            )
        )
    }

    @Test
    fun requiresAnUnambiguousHttpsShareLink() {
        listOf(
            "",
            "http://studio.d-id.com/agents/share?id=agt_example&key=test",
            "https://studio.d-id.com.example.com/agents/share?id=agt_example&key=test",
            "https://user@studio.d-id.com/agents/share?id=agt_example&key=test",
            "https://studio.d-id.com:8443/agents/share?id=agt_example&key=test",
            "https://studio.d-id.com/agents?id=agt_example&key=test",
            "$base?id=agt_example",
            "$base?id=agt_example&key=",
            "$base?id=agt_example&key=test&key=other",
            "$base?id=agt_example&key=test#section"
        ).forEach { assertNull(it, DidManager.parseShareLink(it)) }
    }
}
