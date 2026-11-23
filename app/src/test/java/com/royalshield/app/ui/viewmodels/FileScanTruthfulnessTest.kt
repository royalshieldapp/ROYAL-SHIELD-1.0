package com.royalshield.app.ui.viewmodels

import com.royalshield.app.FileScanStatus
import com.royalshield.app.ScanResult
import com.royalshield.app.VirusTotalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FileScanTruthfulnessTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeVirusTotalRepository(
        private val cannedResult: ScanResult
    ) : VirusTotalRepository() {
        override suspend fun scanFileHash(hash: String): ScanResult = cannedResult
    }

    private val testHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    @Test
    fun `missing configuration does not produce mock threat or false clean`() {
        val viewModel = FileScanViewModel()
        val missingConfigResult = ScanResult(
            severity = "unavailable",
            status = FileScanStatus.CONFIG_MISSING,
            message = "VirusTotal API key is not configured"
        )

        val state = viewModel.mapResultToState(testHash, missingConfigResult)

        assertTrue("Expected Unavailable state when configuration is missing", state is ScanState.Unavailable)
        val unavailable = state as ScanState.Unavailable
        assertEquals("SERVICE NOT CONFIGURED", unavailable.title)
    }

    @Test
    fun `404 hash not found does not claim clean file`() {
        val viewModel = FileScanViewModel()
        val notFoundResult = ScanResult(
            severity = "not_found",
            status = FileScanStatus.NOT_FOUND,
            message = "File hash not found in threat intelligence database."
        )

        val state = viewModel.mapResultToState(testHash, notFoundResult)

        assertTrue("Expected NotFound state when hash is uncataloged", state is ScanState.NotFound)
    }

    @Test
    fun `rate limited provider reports unavailable rather than clean`() {
        val viewModel = FileScanViewModel()
        val rateLimitResult = ScanResult(
            severity = "rate_limited",
            status = FileScanStatus.RATE_LIMITED,
            message = "Rate limit reached"
        )

        val state = viewModel.mapResultToState(testHash, rateLimitResult)

        assertTrue("Expected Unavailable state on rate limit", state is ScanState.Unavailable)
        val unavailable = state as ScanState.Unavailable
        assertEquals("RATE LIMIT EXCEEDED", unavailable.title)
    }

    @Test
    fun `service failure reports unavailable or error rather than clean`() {
        val viewModel = FileScanViewModel()
        val serviceDownResult = ScanResult(
            severity = "unavailable",
            status = FileScanStatus.SERVICE_UNAVAILABLE,
            message = "Service unavailable"
        )

        val state = viewModel.mapResultToState(testHash, serviceDownResult)

        assertTrue("Expected Unavailable state on service outage", state is ScanState.Unavailable)
    }

    @Test
    fun `positive malware detections produce ThreatDetected with engine counts`() {
        val viewModel = FileScanViewModel()
        val malwareResult = ScanResult(
            severity = "high",
            status = FileScanStatus.MALICIOUS,
            malicious = 14,
            suspicious = 2,
            harmless = 45,
            undetected = 10,
            message = "14 security engines flagged this file as malicious."
        )

        val state = viewModel.mapResultToState(testHash, malwareResult)

        assertTrue("Expected ThreatDetected for malicious status", state is ScanState.ThreatDetected)
        val threat = state as ScanState.ThreatDetected
        assertEquals(14, threat.maliciousCount)
        assertEquals(2, threat.suspiciousCount)
        assertTrue(threat.message.contains("Threat Detected"))
    }

    @Test
    fun `only verified zero detections produce Clean state`() {
        val viewModel = FileScanViewModel()
        val cleanResult = ScanResult(
            severity = "low",
            status = FileScanStatus.CLEAN,
            malicious = 0,
            suspicious = 0,
            harmless = 68,
            undetected = 4,
            message = "Verified clean by 72 security engines."
        )

        val state = viewModel.mapResultToState(testHash, cleanResult)

        assertTrue("Expected Clean state for verified clean hash", state is ScanState.Clean)
        val clean = state as ScanState.Clean
        assertEquals(72, clean.enginesChecked)
    }

    @Test
    fun `scanHash updates scanState via fake repository`() = runTest(dispatcher) {
        val cannedResult = ScanResult(
            severity = "high",
            status = FileScanStatus.MALICIOUS,
            malicious = 3,
            message = "3 security engines flagged this file as malicious."
        )
        val fakeRepo = FakeVirusTotalRepository(cannedResult)
        val viewModel = FileScanViewModel(repository = fakeRepo)

        viewModel.scanHash(testHash)
        advanceUntilIdle()

        val state = viewModel.scanState.value
        assertTrue("Expected ThreatDetected state after scanHash execution", state is ScanState.ThreatDetected)
        assertEquals(3, (state as ScanState.ThreatDetected).maliciousCount)
    }
}
