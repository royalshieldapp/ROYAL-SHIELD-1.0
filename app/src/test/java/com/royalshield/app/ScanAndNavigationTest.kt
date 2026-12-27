package com.royalshield.app

import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.data.AppReview
import com.royalshield.app.data.DeviceReport
import com.royalshield.app.data.DeviceScanRepository
import com.royalshield.app.managers.PreferencesManager.VisitedPlace
import com.royalshield.app.ui.screens.NavigationIcon
import com.royalshield.app.ui.screens.TripReplay
import com.royalshield.app.ui.screens.replayPoints
import com.royalshield.app.ui.viewmodels.ScanState
import com.royalshield.app.ui.viewmodels.timedFileReview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanAndNavigationTest {
    @Test fun quickResultWaitsFiveSeconds() = runTest {
        var progress = 0f
        val task = async { timedFileReview({ progress = it }) { ScanState.NotFound("no record") } }
        advanceTimeBy(4999)
        assertFalse(task.isCompleted)
        assertEquals(.99f, progress, .001f)
        assertTrue(task.await() is ScanState.NotFound)
        assertEquals(5000L, currentTime)
        assertEquals(1f, progress, .001f)
    }

    @Test fun timerCannotProduceAVerdict() = runTest {
        val task = async { timedFileReview({}) { delay(7200); ScanState.Error("offline") } }
        advanceTimeBy(5500)
        assertFalse(task.isCompleted)
        assertTrue(task.await() is ScanState.Error)
        assertEquals(7200L, currentTime)
    }

    @Test fun distinguishesRequestedGrantedAndSpecialAccess() {
        val findings = DeviceScanRepository.analyze(
            listOf("android.permission.CAMERA", "android.permission.READ_SMS",
                "android.permission.SYSTEM_ALERT_WINDOW", "other.permission.CAMERA"),
            listOf(false, true, true, true)
        )
        assertEquals(3, findings.size)
        assertEquals("Read SMS", findings.single { it.granted }.label)
        assertEquals("Not granted", findings.first { it.label == "Camera" }.state)
        assertEquals("Check in Settings", findings.last().state)
        assertTrue(AppReview("app", "id", 4, findings).review)
    }

    @Test fun emptyOrPartialInventoryIsNotACleanVerdict() {
        assertTrue(DeviceReport(emptyList(), "now").summary.contains("Nothing checked"))
        assertEquals("Grant unknown", DeviceScanRepository.analyze(listOf("android.permission.CAMERA"), emptyList()).single().state)
    }

    @Test fun noKeyUsesLocalSignalsWithoutCertifyingSafety() = runTest {
        val repository = object : VirusTotalRepository() { override fun getApiKey(): String? = null }
        assertEquals("unknown", repository.checkUrl("https://example.com").verdict)
        assertEquals("suspicious", repository.checkUrl("https://bit.ly/example").verdict)
        assertEquals("unknown", repository.checkUrl("not a url").verdict)
    }

    @Test fun iconPreferencesSurviveReloadAndFallback() {
        assertEquals(7, NavigationIcon.values().size)
        NavigationIcon.values().forEach { assertEquals(it, NavigationIcon.restore(it.name)) }
        assertEquals(NavigationIcon.ARROW, NavigationIcon.restore(null))
        assertEquals(NavigationIcon.ARROW, NavigationIcon.restore("invalid"))
    }

    @Test fun replayPointsChronologicalOrderAndFiltering() {
        val history = listOf(
            VisitedPlace(3L, "t3", 25.78, -80.19),
            VisitedPlace(2L, "t2", 25.77, -80.19),
            VisitedPlace(2L, "dup", 25.77, -80.19),
            VisitedPlace(1L, "bad", 95.0, -80.19),
            VisitedPlace(0L, "t0", 25.76, -80.19)
        )
        val pts = replayPoints(history)
        assertEquals(3, pts.size)
        assertEquals(25.76, pts.first().latitude, 0.0001)
        assertEquals(25.78, pts.last().latitude, 0.0001)
    }

    @Test fun tripReplaySeekAdvanceAndToggle() {
        val pts = listOf(LatLng(25.76, -80.19), LatLng(25.77, -80.19), LatLng(25.78, -80.19))
        val trip = TripReplay(pts, CameraPosition.fromLatLngZoom(pts.first(), 15f))
        assertTrue(trip.playing)
        assertEquals(0f, trip.cursor, 0.001f)
        trip.advance(1.5f)
        assertTrue(trip.cursor > 0f && trip.cursor < trip.end)
        trip.seek(trip.end)
        assertFalse(trip.playing)
        assertEquals(25.78, trip.position.latitude, 0.0001)
        trip.toggle()
        assertTrue(trip.playing)
        assertEquals(0f, trip.cursor, 0.001f)
    }
}
