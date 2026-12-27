package com.royalshield.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationZoomTest {
    @Test
    fun zoomWidensWithSpeedAndStaysBounded() {
        assertEquals(19.5f, navigationZoom(0f), 0.001f)
        assertEquals(18.25f, navigationZoom(15f), 0.001f)
        assertEquals(17f, navigationZoom(40f), 0.001f)
        assertEquals(19.5f, navigationZoom(-1f), 0.001f)
        assertEquals(19.5f, navigationZoom(Float.NaN), 0.001f)
    }
}
