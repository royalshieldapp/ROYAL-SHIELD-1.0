package com.royalshield.app.ui.screens

import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.data.MapReminder
import com.royalshield.app.features.trackingshield.data.SafeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RoyalMapInAppRouteTest {

    @Test
    fun `osrm road response parses real road polyline, turn steps, and orders corridor elements`() {
        val sampleOsrm = """
            {
              "code": "Ok",
              "routes": [{
                "distance": 1420.5,
                "duration": 180.0,
                "geometry": {
                  "type": "LineString",
                  "coordinates": [
                    [-80.1918, 25.7617],
                    [-80.1918, 25.7645],
                    [-80.1930, 25.7645],
                    [-80.1930, 25.7670]
                  ]
                },
                "legs": [{
                  "steps": [
                    {
                      "name": "Brickell Ave",
                      "distance": 310.0,
                      "maneuver": { "type": "depart", "modifier": "straight", "location": [-80.1918, 25.7617] }
                    },
                    {
                      "name": "SE 8th St",
                      "distance": 120.0,
                      "maneuver": { "type": "turn", "modifier": "left", "location": [-80.1918, 25.7645] }
                    }
                  ]
                }]
              }]
            }
        """.trimIndent()

        val origin = LatLng(25.7617, -80.1918)
        val destination = RoyalMapDestination("Brickell Target", LatLng(25.7670, -80.1930))

        val alongSafeZone = SafeZone(
            id = "safe-1",
            name = "Bayfront Safe Point",
            center = LatLng(25.7640, -80.1918),
            radiusMeters = 150.0,
        )
        val farReminder = MapReminder(
            id = 1,
            name = "Far Away",
            address = "Orlando",
            lat = 28.5383,
            lon = -81.3792,
            isActive = true,
        )
        val alongReminder = MapReminder(
            id = 2,
            name = "Midpoint Anchor",
            address = "Miami",
            lat = 25.7655,
            lon = -80.1930,
            isActive = true,
        )

        val route = parseOsrmRouteJson(
            rawJson = sampleOsrm,
            origin = origin,
            destination = destination,
            safeZones = listOf(alongSafeZone),
            reminders = listOf(farReminder, alongReminder),
            corridorMeters = 350.0,
        )

        assertNotNull(route)
        route!!
        assertEquals(4, route.points.size)
        assertEquals(2, route.steps.size)
        assertEquals("Turn left onto SE 8th St", route.steps[1].instruction)
        assertEquals(listOf("Bayfront Safe Point", "Midpoint Anchor"), route.elementsAlongRoute.map { it.title })
    }

    @Test
    fun `map screens never launch external google navigation intents`() {
        val globalMap = File("src/main/java/com/royalshield/app/ui/screens/GlobalMapScreen.kt").readText()
        val royalMap = File("src/main/java/com/royalshield/app/ui/screens/RoyalMapScreen.kt").readText()

        assertTrue(!globalMap.contains("google.navigation:"))
        assertTrue(!globalMap.contains("com.google.android.apps.maps"))
        assertTrue(!royalMap.contains("google.navigation:"))
        assertTrue(!royalMap.contains("com.google.android.apps.maps"))
    }
}
