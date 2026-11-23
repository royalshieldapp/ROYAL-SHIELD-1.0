package com.royalshield.app.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths

class FontResourceIntegrityTest {

    @Test
    fun orbitronResourceHasAValidFontSignature() {
        val path = Paths.get("src/main/res/font/orbitron_regular.ttf")
        val header = Files.readAllBytes(path).take(4).map(Byte::toInt)

        val isTrueType = header == listOf(0x00, 0x01, 0x00, 0x00)
        val isOpenType = header == "OTTO".map(Char::code)

        assertTrue(
            "orbitron_regular.ttf must contain a TTF or OTF font, not downloaded HTML",
            isTrueType || isOpenType,
        )
    }
}
