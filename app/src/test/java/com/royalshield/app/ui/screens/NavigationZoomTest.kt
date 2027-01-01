package com.royalshield.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationZoomTest {
    @Test
    fun zoomWidensWithSpeedAndStaysBounded() {
        assertEquals(16.5f, navigationZoom(0f), 0.001f)
        assertEquals(15.75f, navigationZoom(15f), 0.001f)
        assertEquals(15.0f, navigationZoom(40f), 0.001f)
        assertEquals(16.5f, navigationZoom(-1f), 0.001f)
        assertEquals(16.5f, navigationZoom(Float.NaN), 0.001f)
    }
}
