package com.royalshield.app.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zoom-band hierarchy used to adapt tilt, marker density, risk-zone styling,
 * and heatmap radii smoothly from street level out to global view.
 */
internal enum class RoyalMapZoomBand {
    LOCAL,       // Street / neighborhood (>= 13.5)
    REGIONAL,    // Metro / county (9.5 .. 13.49)
    CONTINENTAL, // State / country (5.5 .. 9.49)
    GLOBAL,      // Hemisphere / world (< 5.5)
}

internal fun resolveZoomBand(zoom: Float): RoyalMapZoomBand = when {
    zoom >= 13.5f -> RoyalMapZoomBand.LOCAL
    zoom >= 9.5f -> RoyalMapZoomBand.REGIONAL
    zoom >= 5.5f -> RoyalMapZoomBand.CONTINENTAL
    else -> RoyalMapZoomBand.GLOBAL
}

/**
 * Dynamically limits camera tilt as the camera zooms out to prevent
 * Web Mercator perspective distortion and horizon banding.
 */
internal fun maxAllowedTiltForZoom(zoom: Float): Float = when {
    zoom >= 15.0f -> 65f
    zoom >= 13.5f -> 50f
    zoom >= 11.5f -> 35f
    zoom >= 9.5f -> 20f
    zoom >= 7.5f -> 10f
    else -> 0f
}

internal fun clampTiltForZoom(requestedTilt: Float, zoom: Float): Float =
    requestedTilt.coerceIn(0f, maxAllowedTiltForZoom(zoom))

internal fun shouldShowDetailedMarkers(zoom: Float): Boolean = zoom >= 11.5f

internal fun shouldShowZonePolygons(zoom: Float): Boolean = zoom >= 10.0f

internal fun shouldShowRiskHeatmap(zoom: Float): Boolean = zoom >= 4.0f

internal fun heatmapRadiusForZoom(zoom: Float): Int = when (resolveZoomBand(zoom)) {
    RoyalMapZoomBand.LOCAL -> 44
    RoyalMapZoomBand.REGIONAL -> 38
    RoyalMapZoomBand.CONTINENTAL -> 30
    RoyalMapZoomBand.GLOBAL -> 22
}

internal fun riskPolygonFillAlphaForZoom(zoom: Float, selected: Boolean): Float {
    val base = when {
        zoom >= 14.0f -> 0.16f
        zoom >= 12.0f -> 0.12f
        zoom >= 10.0f -> 0.08f
        else -> 0.0f
    }
    return if (selected) (base + 0.12f).coerceAtMost(0.32f) else base
}

internal fun riskPolygonStrokeAlphaForZoom(zoom: Float, selected: Boolean): Float {
    if (selected) return 0.72f
    return when {
        zoom >= 14.5f -> 0.36f
        zoom >= 12.5f -> 0.22f
        zoom >= 10.0f -> 0.10f
        else -> 0.0f
    }
}

internal fun radialOverlayAlphaForZoom(zoom: Float): Float = when {
    zoom >= 14.0f -> 0.78f
    zoom >= 11.5f -> 0.68f
    zoom >= 8.5f -> 0.54f
    else -> 0.42f
}

/**
 * Lightweight spatial grid cluster for map points/hotspots when zoomed out.
 */
internal data class SpatialCluster<T>(
    val center: LatLng,
    val items: List<T>,
    val maxWeight: Double,
) {
    val count: Int get() = items.size
    val isSingle: Boolean get() = items.size == 1
}

internal fun <T> clusterByZoom(
    items: List<T>,
    zoom: Float,
    lat: (T) -> Double,
    lng: (T) -> Double,
    weight: (T) -> Double = { 1.0 },
): List<SpatialCluster<T>> {
    if (items.isEmpty()) return emptyList()
    if (zoom >= 13.0f) {
        return items.map { item ->
            SpatialCluster(
                center = LatLng(lat(item), lng(item)),
                items = listOf(item),
                maxWeight = weight(item),
            )
        }
    }
    val cellDegrees = when {
        zoom >= 11.0f -> 0.025
        zoom >= 9.0f -> 0.08
        zoom >= 7.0f -> 0.25
        zoom >= 5.0f -> 0.90
        else -> 2.50
    }
    val buckets = LinkedHashMap<Pair<Long, Long>, MutableList<T>>()
    for (item in items) {
        val la = lat(item)
        val lo = lng(item)
        if (!la.isFinite() || !lo.isFinite()) continue
        val key = Pair(
            kotlin.math.floor(la / cellDegrees).toLong(),
            kotlin.math.floor(lo / cellDegrees).toLong(),
        )
        buckets.getOrPut(key) { mutableListOf() }.add(item)
    }
    return buckets.values.map { group ->
        val avgLat = group.sumOf(lat) / group.size
        val avgLng = group.sumOf(lng) / group.size
        val peak = group.maxOfOrNull(weight) ?: 0.0
        SpatialCluster(center = LatLng(avgLat, avgLng), items = group, maxWeight = peak)
    }
}

/**
 * Generates and caches soft feathered radial-gradient bitmaps for GroundOverlay
 * risk zones so zones never display harsh rigid borders.
 */
internal object RadialGlowCache {
    private val cache = mutableMapOf<Int, BitmapDescriptor>()

    fun get(color: Color, sizePx: Int = 256): BitmapDescriptor {
        val argb = color.toArgb()
        return cache.getOrPut(argb) {
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val cx = sizePx / 2f
            val cy = sizePx / 2f
            val radius = sizePx / 2f

            val r = android.graphics.Color.red(argb)
            val g = android.graphics.Color.green(argb)
            val b = android.graphics.Color.blue(argb)
            val gradientColors = intArrayOf(
                android.graphics.Color.argb(140, r, g, b),
                android.graphics.Color.argb(95, r, g, b),
                android.graphics.Color.argb(42, r, g, b),
                android.graphics.Color.argb(10, r, g, b),
                android.graphics.Color.argb(0, r, g, b),
            )
            val stops = floatArrayOf(0.0f, 0.28f, 0.58f, 0.82f, 1.0f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, radius, gradientColors, stops, Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(cx, cy, radius, paint)
            BitmapDescriptorFactory.fromBitmap(bitmap)
        }
    }
}

// ---------------------------------------------------------------------------
// Dynamic Weather & Day/Night Atmosphere (Real Open-Meteo API, Zero Secrets)
// ---------------------------------------------------------------------------

internal enum class WeatherCondition {
    CLEAR,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    STORM,
}

internal sealed interface WeatherState {
    data object Unavailable : WeatherState

    data class Live(
        val condition: WeatherCondition,
        val intensity: Float, // 0f..1f
        val cloudCover: Float, // 0f..1f
        val windSpeedKmh: Float,
        val windDirectionDeg: Float,
        val isDay: Boolean,
        val temperatureC: Double?,
        val observedAtMs: Long,
        val source: String = "Open-Meteo",
    ) : WeatherState {
        fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
            nowMs >= observedAtMs && (nowMs - observedAtMs) <= WEATHER_MAX_AGE_MS
    }
}

internal const val WEATHER_MAX_AGE_MS = 30L * 60L * 1000L // 30 minutes

internal fun mapWmoWeatherCode(
    code: Int,
    precipitationMm: Double = 0.0,
    cloudCoverPct: Double = 0.0,
): WeatherCondition = when (code) {
    0, 1 -> if (cloudCoverPct >= 65.0) WeatherCondition.CLOUDY else WeatherCondition.CLEAR
    2, 3 -> WeatherCondition.CLOUDY
    45, 48 -> WeatherCondition.FOG
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WeatherCondition.RAIN
    71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
    95, 96, 99 -> WeatherCondition.STORM
    else -> if (precipitationMm > 0.1) WeatherCondition.RAIN else WeatherCondition.CLEAR
}

internal fun computeWeatherIntensity(
    condition: WeatherCondition,
    precipitationMm: Double,
    snowfallCm: Double,
    cloudCoverPct: Double,
): Float = when (condition) {
    WeatherCondition.STORM -> (0.72 + precipitationMm * 0.08).toFloat().coerceIn(0.65f, 1.0f)
    WeatherCondition.RAIN -> (0.28 + precipitationMm * 0.18).toFloat().coerceIn(0.25f, 1.0f)
    WeatherCondition.SNOW -> (0.30 + snowfallCm * 0.25).toFloat().coerceIn(0.25f, 1.0f)
    WeatherCondition.FOG -> 0.55f
    WeatherCondition.CLOUDY -> (cloudCoverPct / 100.0).toFloat().coerceIn(0.2f, 0.9f)
    WeatherCondition.CLEAR -> 0f
}

internal fun formatWeatherBadge(state: WeatherState): String? {
    if (state !is WeatherState.Live || !state.isFresh()) return null
    val icon = when (state.condition) {
        WeatherCondition.CLEAR -> if (state.isDay) "☀" else "☾"
        WeatherCondition.CLOUDY -> "☁"
        WeatherCondition.FOG -> "≋"
        WeatherCondition.RAIN -> "☂"
        WeatherCondition.SNOW -> "❄"
        WeatherCondition.STORM -> "⚡"
    }
    val temp = state.temperatureC?.let { "${it.toInt()}°C" } ?: ""
    val label = state.condition.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
    return listOf(icon, temp, label).filter(String::isNotBlank).joinToString(" ")
}

internal object RoyalMapWeatherClient {
    private const val MIN_FETCH_INTERVAL_MS = 10L * 60L * 1000L
    private const val MIN_DISTANCE_DEG = 0.08

    private var lastFetchMs = 0L
    private var lastLat = Double.NaN
    private var lastLng = Double.NaN
    private var cached: WeatherState = WeatherState.Unavailable

    suspend fun fetchCurrent(lat: Double, lng: Double): WeatherState = withContext(Dispatchers.IO) {
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return@withContext WeatherState.Unavailable
        }
        val now = System.currentTimeMillis()
        val sameArea = !lastLat.isNaN() && !lastLng.isNaN() &&
            kotlin.math.abs(lat - lastLat) < MIN_DISTANCE_DEG &&
            kotlin.math.abs(lng - lastLng) < MIN_DISTANCE_DEG
        if (sameArea && (now - lastFetchMs) < MIN_FETCH_INTERVAL_MS) {
            val existing = cached
            return@withContext if (existing is WeatherState.Live && existing.isFresh(now)) existing else WeatherState.Unavailable
        }

        val urlStr = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,precipitation,snowfall,cloud_cover,wind_speed_10m,wind_direction_10m,is_day&timezone=auto",
            lat,
            lng,
        )
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                cached = WeatherState.Unavailable
                return@withContext WeatherState.Unavailable
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val current = JSONObject(body).optJSONObject("current")
                ?: return@withContext WeatherState.Unavailable
            val code = current.optInt("weather_code", -1)
            if (code < 0) return@withContext WeatherState.Unavailable
            val precipitation = current.optDouble("precipitation", 0.0).takeIf { it.isFinite() } ?: 0.0
            val snowfall = current.optDouble("snowfall", 0.0).takeIf { it.isFinite() } ?: 0.0
            val cloudCoverPct = current.optDouble("cloud_cover", 0.0).takeIf { it.isFinite() } ?: 0.0
            val windSpeed = current.optDouble("wind_speed_10m", 0.0).takeIf { it.isFinite() }?.toFloat() ?: 0f
            val windDir = current.optDouble("wind_direction_10m", 180.0).takeIf { it.isFinite() }?.toFloat() ?: 180f
            val isDay = current.optInt("is_day", 1) == 1
            val tempC = current.optDouble("temperature_2m", Double.NaN).takeIf { it.isFinite() }

            val condition = mapWmoWeatherCode(code, precipitation, cloudCoverPct)
            val state = WeatherState.Live(
                condition = condition,
                intensity = computeWeatherIntensity(condition, precipitation, snowfall, cloudCoverPct),
                cloudCover = (cloudCoverPct / 100.0).toFloat().coerceIn(0f, 1f),
                windSpeedKmh = windSpeed.coerceIn(0f, 160f),
                windDirectionDeg = windDir,
                isDay = isDay,
                temperatureC = tempC,
                observedAtMs = now,
            )
            lastFetchMs = now
            lastLat = lat
            lastLng = lng
            cached = state
            state
        } catch (_: Exception) {
            cached = WeatherState.Unavailable
            WeatherState.Unavailable
        } finally {
            connection?.disconnect()
        }
    }
}

private data class WeatherParticle(
    val xFrac: Float,
    val yFrac: Float,
    val speedScale: Float,
    val lengthScale: Float,
    val alpha: Float,
)

/**
 * Lightweight, non-blocking atmospheric overlay driven strictly by fresh live
 * weather data. Automatically pauses when the lifecycle is not resumed or when
 * Android battery saver is enabled.
 */
@Composable
internal fun RoyalMapWeatherOverlay(
    weather: WeatherState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val isLowRam = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }

    var isResumed by remember {
        mutableLongStateOf(if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) 1L else 0L)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> 1L
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> 0L
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (weather !is WeatherState.Live || !weather.isFresh()) return

    val batterySaver = powerManager?.isPowerSaveMode == true
    val animateParticles = isResumed == 1L && !batterySaver &&
        (weather.condition == WeatherCondition.RAIN ||
            weather.condition == WeatherCondition.STORM ||
            weather.condition == WeatherCondition.SNOW)

    val particleCount = remember(weather.condition, weather.intensity, isLowRam, batterySaver) {
        if (!animateParticles) 0
        else {
            val base = when (weather.condition) {
                WeatherCondition.STORM -> 95
                WeatherCondition.RAIN -> 65
                WeatherCondition.SNOW -> 42
                else -> 0
            }
            val scaled = (base * (0.45f + 0.55f * weather.intensity)).toInt()
            if (isLowRam) min(32, scaled) else scaled
        }
    }

    val particles = remember(particleCount, weather.condition) {
        val rng = Random(weather.condition.ordinal * 997 + particleCount)
        List(particleCount) {
            WeatherParticle(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                speedScale = 0.7f + rng.nextFloat() * 0.8f,
                lengthScale = 0.6f + rng.nextFloat() * 0.9f,
                alpha = 0.25f + rng.nextFloat() * 0.55f,
            )
        }
    }

    var timeSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(animateParticles) {
        if (!animateParticles) return@LaunchedEffect
        val startNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec = (now - startNanos) / 1_000_000L // ms
        }
    }

    val t = timeSec / 1000f
    val windRad = (weather.windDirectionDeg * PI / 180.0).toFloat()
    val windDriftX = (sin(windRad) * (weather.windSpeedKmh / 40f)).coerceIn(-0.6f, 0.6f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle automatic day/night solar tint (never dims map readability)
        if (!weather.isDay) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF060B1E).copy(alpha = 0.22f),
                        Color(0xFF060B1E).copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
        } else if (weather.condition == WeatherCondition.CLEAR) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFE7A3).copy(alpha = 0.05f),
                        Color.Transparent,
                    ),
                ),
            )
        }

        // Fog or heavy cloud atmosphere
        if (weather.condition == WeatherCondition.FOG) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD8E1EA).copy(alpha = 0.16f),
                        Color(0xFFB5C2CF).copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                ),
            )
        } else if (weather.cloudCover >= 0.45f) {
            val cloudAlpha = ((weather.cloudCover - 0.35f) * 0.16f).coerceIn(0.02f, 0.11f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF8C9AAD).copy(alpha = cloudAlpha),
                        Color.Transparent,
                    ),
                ),
            )
        }

        // Animated rain / storm / snow particles
        when (weather.condition) {
            WeatherCondition.RAIN, WeatherCondition.STORM -> {
                val baseSpeed = if (weather.condition == WeatherCondition.STORM) 1.45f else 1.05f
                val slantPx = (windDriftX * 26f).coerceIn(-22f, 22f)
                val dropColor = if (weather.isDay) Color(0xFFD8ECFF) else Color(0xFF9AC5FF)
                for (p in particles) {
                    val speed = baseSpeed * p.speedScale
                    val y = ((p.yFrac + t * speed) % 1f) * h
                    val x = (((p.xFrac + t * windDriftX * 0.35f) % 1f) + 1f) % 1f * w
                    val len = 18f * p.lengthScale
                    drawLine(
                        color = dropColor.copy(alpha = p.alpha * (0.45f + 0.45f * weather.intensity)),
                        start = Offset(x, y),
                        end = Offset(x + slantPx, y + len),
                        strokeWidth = 1.6f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherCondition.SNOW -> {
                for (p in particles) {
                    val speed = 0.12f * p.speedScale
                    val y = ((p.yFrac + t * speed) % 1f) * h
                    val sway = sin(t * 1.4f + p.xFrac * 12f) * 0.015f
                    val x = (((p.xFrac + sway + t * windDriftX * 0.06f) % 1f) + 1f) % 1f * w
                    drawCircle(
                        color = Color.White.copy(alpha = p.alpha * 0.72f),
                        radius = max(1.8f, 3.6f * p.lengthScale),
                        center = Offset(x, y),
                    )
                }
            }
            else -> Unit
        }
    }
}
