package com.royalshield.app.security

import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths

class VirusTotalSecretBoundaryTest {

    @Test
    fun virusTotalSecretIsNeverEmbeddedInTheAndroidBuild() {
        val buildScript = String(Files.readAllBytes(Paths.get("build.gradle.kts")))
        val preferences = String(
            Files.readAllBytes(
                Paths.get("src/main/java/com/royalshield/app/managers/PreferencesManager.kt"),
            ),
        )

        assertFalse(buildScript.contains("buildConfigField(\"String\", \"VIRUSTOTAL_API_KEY\""))
        assertFalse(preferences.contains("BuildConfig.VIRUSTOTAL_API_KEY"))
    }
}
