package com.royalshield.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.SphericalUtil
import com.google.maps.android.compose.CameraPositionState
import com.royalshield.app.managers.PreferencesManager.VisitedPlace
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.delay
import kotlin.math.*

internal fun replayPoints(history: List<VisitedPlace>): List<LatLng> {
    val points = mutableListOf<LatLng>()
    for (place in history.take(20).asReversed()) {
        if (place.latitude !in -90.0..90.0 || place.longitude !in -180.0..180.0) continue
        val point = LatLng(place.latitude, place.longitude)
        if (points.isEmpty() || SphericalUtil.computeDistanceBetween(points.last(), point) >= 1.0) {
            points.add(point)
        }
    }
    return points
}

internal class TripReplay(val points: List<LatLng>, val previousCamera: CameraPosition) {
    init { require(points.size >= 2) }
    val end = points.lastIndex.toFloat()
    var cursor by mutableFloatStateOf(0f)
        private set
    var playing by mutableStateOf(true)
    var speed by mutableIntStateOf(1)
    private val lengths = points.zipWithNext { a, b -> SphericalUtil.computeDistanceBetween(a, b) }
    private val bearings = points.zipWithNext { a, b -> SphericalUtil.computeHeading(a, b) }
    private val segment get() = cursor.toInt().coerceAtMost(points.lastIndex - 1)
    val position get() = SphericalUtil.interpolate(points[segment], points[segment + 1], (cursor - segment).toDouble())
    val bearing: Float get() {
        val start = bearings[segment]
        val turn = (bearings.getOrElse(segment + 1) { start } - start + 540) % 360 - 180
        val blend = ((cursor - segment - .85f) / .15f).coerceIn(0f, 1f)
        return (start + turn * blend * blend * (3 - 2 * blend)).toFloat()
    }

    fun seek(value: Float) {
        playing = false
        cursor = value.coerceIn(0f, end)
    }

    fun toggle() {
        if (cursor >= end) cursor = 0f
        playing = !playing
    }

    fun advance(seconds: Float) {
        if (!playing) return
        val duration = (lengths[segment] / 45.0).coerceIn(3.0, 18.0)
        cursor = (cursor + seconds.coerceAtLeast(0f) * speed / duration.toFloat()).coerceAtMost(end)
        if (cursor >= end) playing = false
    }

    fun center(camera: CameraPositionState) {
        val zoom = (18.5 - log2(max(1.0, lengths[segment] / 400.0))).coerceIn(5.0, 18.5)
        camera.move(CameraUpdateFactory.newCameraPosition(CameraPosition(position, zoom.toFloat(), 62f, bearing)))
    }
}

@Composable
internal fun TripControls(
    trip: TripReplay,
    camera: CameraPositionState,
    modifier: Modifier,
    onIcon: () -> Unit,
    onClose: () -> Unit
) {
    LaunchedEffect(trip, trip.playing) {
        if (!trip.playing) return@LaunchedEffect
        trip.center(camera)
        var previous = withFrameMillis { it }
        while (trip.playing) {
            delay(40)
            val now = withFrameMillis { it }
            if (!trip.playing) break
            trip.advance((now - previous).coerceIn(0L, 150L) / 1000f)
            trip.center(camera)
            previous = now
        }
    }
    fun seek(value: Float) {
        trip.seek(value)
        trip.center(camera)
    }
    Surface(modifier, color = Color(0xF511100C), shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, RoyalGold.copy(.65f))) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Trip 3D · " + (trip.cursor / trip.end * 100).roundToInt() + "%", color = RoyalGold)
                    Text("Approximate path · ${trip.points.size} saved points", color = Color.LightGray, fontSize = 11.sp)
                }
                IconButton(onClick = onIcon) { Icon(Icons.Default.Palette, "Navigation icon", tint = RoyalGold) }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Exit replay", tint = RoyalGold) }
            }
            Slider(value = trip.cursor, onValueChange = { seek(it) }, valueRange = 0f..trip.end,
                colors = SliderDefaults.colors(thumbColor = RoyalGold, activeTrackColor = Color(0xFF00FF94),
                    inactiveTrackColor = Color.DarkGray))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { seek(ceil(trip.cursor) - 1f) }) {
                    Icon(Icons.Default.SkipPrevious, "Previous point", tint = RoyalGold)
                }
                FilledIconButton(onClick = trip::toggle, colors = IconButtonDefaults.filledIconButtonColors(containerColor = RoyalGold)) {
                    Icon(if (trip.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (trip.playing) "Pause" else "Play", tint = Color.Black)
                }
                IconButton(onClick = { seek(floor(trip.cursor) + 1f) }) {
                    Icon(Icons.Default.SkipNext, "Next point", tint = RoyalGold)
                }
                TextButton(onClick = { trip.speed = if (trip.speed == 4) 1 else trip.speed * 2 }) {
                    Text("${trip.speed}×", color = RoyalGold)
                }
            }
        }
    }
}
