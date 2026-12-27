package com.royalshield.app.ui.screens

import android.content.Context
import android.location.Address
import android.location.Geocoder
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MapType
import com.royalshield.app.R
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

internal enum class RoyalMapStyle(
    @param:StringRes val label: Int,
    val type: MapType = MapType.NORMAL,
    @param:RawRes val style: Int? = null,
) {
    DARK(R.string.royal_map_dark, style = R.raw.map_style_dark),
    STREET(R.string.royal_map_street),
    GRAYSCALE(R.string.royal_map_grayscale, style = R.raw.royal_grayscale_map_style),
    TERRAIN(R.string.royal_map_terrain, MapType.TERRAIN),
    SATELLITE(R.string.royal_map_satellite, MapType.SATELLITE),
    HYBRID(R.string.royal_map_hybrid, MapType.HYBRID),
}

internal enum class RoyalMapLayer(@param:StringRes val label: Int) {
    SAFE(R.string.royal_map_safe),
    FAMILY_RISK(R.string.royal_map_family_risk),
    FORECAST_LOW(R.string.royal_map_forecast_low),
    FORECAST_CAUTION(R.string.royal_map_forecast_caution),
    FORECAST_HIGH(R.string.royal_map_forecast_high),
    HOTSPOTS(R.string.royal_map_hotspots),
}

internal fun RoyalMapZoneCategory.forecastLayer() = when (this) {
    RoyalMapZoneCategory.SAFE -> RoyalMapLayer.FORECAST_LOW
    RoyalMapZoneCategory.CAUTION -> RoyalMapLayer.FORECAST_CAUTION
    RoyalMapZoneCategory.RISK -> RoyalMapLayer.FORECAST_HIGH
}

internal fun zoneVisibilityKey(layer: RoyalMapLayer, id: String): String {
    // H3 cells can change risk level. Keep their visibility tied to the cell.
    val source = when (layer) {
        RoyalMapLayer.SAFE, RoyalMapLayer.FAMILY_RISK -> layer.name
        else -> "FORECAST"
    }
    return "$source:$id"
}

internal class RoyalMapDisplayPreference(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("map_display", Context.MODE_PRIVATE)

    fun readStyle() = RoyalMapStyle.entries.firstOrNull {
        it.name == prefs.getString("base_style", null)
    }

    fun writeStyle(style: RoyalMapStyle) {
        prefs.edit().putString("base_style", style.name).apply()
    }

    fun readHiddenLayers() = prefs.getStringSet("hidden_zone_layers", emptySet()).orEmpty().toSet()

    fun writeHiddenLayers(layers: Set<String>) {
        prefs.edit().putStringSet("hidden_zone_layers", layers).apply()
    }

    fun readHiddenZones() = prefs.getStringSet("hidden_zones", emptySet()).orEmpty().toSet()

    fun writeHiddenZones(zones: Set<String>) {
        prefs.edit().putStringSet("hidden_zones", zones).apply()
    }
}

/**
 * Translucent, non-modal floating glassmorphism panel for Map Style Selector
 * and Layer visibility toggles. Users can pan/zoom the map outside this panel
 * and preview every selection immediately while the panel stays open.
 */
@Composable
internal fun RoyalMapLayersGlassPanel(
    visible: Boolean,
    style: RoyalMapStyle,
    hiddenLayers: Set<String>,
    hiddenZones: Map<String, String>,
    onStyle: (RoyalMapStyle) -> Unit,
    onToggleLayer: (RoyalMapLayer) -> Unit,
    onRestoreZone: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.92f),
    ) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            modifier = Modifier
                .widthIn(min = 248.dp, max = 312.dp)
                .heightIn(max = 440.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.42f),
                            Color(0xFF0A0A0C).copy(alpha = 0.34f),
                        ),
                    ),
                )
                .border(BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)), shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.royal_map_layers),
                    color = RoyalGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(android.R.string.ok),
                        tint = RoyalGold.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.royal_map_style),
                    color = RoyalGold.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                RoyalMapStyle.entries.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowItems.forEach { option ->
                            val selected = style == option
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = { onStyle(option) },
                                    ),
                                color = if (selected) {
                                    RoyalGold.copy(alpha = 0.24f)
                                } else {
                                    Color.Black.copy(alpha = 0.28f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    RoyalGold.copy(alpha = if (selected) 0.9f else 0.25f),
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = stringResource(option.label),
                                        color = if (selected) RoyalGold else Color.White.copy(alpha = 0.92f),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = RoyalGold.copy(alpha = 0.22f),
                )
                Text(
                    text = stringResource(R.string.royal_map_zone_layers),
                    color = RoyalGold.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.royal_map_visibility_only),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                RoyalMapLayer.entries.forEach { layer ->
                    val layerVisible = layer.name !in hiddenLayers
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .toggleable(
                                value = layerVisible,
                                role = Role.Switch,
                                onValueChange = { onToggleLayer(layer) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(layer.label),
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = layerVisible,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = RoyalGold.copy(alpha = 0.85f),
                                checkedThumbColor = Color.Black,
                                uncheckedTrackColor = Color.Black.copy(alpha = 0.35f),
                                uncheckedThumbColor = Color.LightGray,
                                uncheckedBorderColor = RoyalGold.copy(alpha = 0.35f),
                            ),
                        )
                    }
                }
                if (hiddenZones.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = RoyalGold.copy(alpha = 0.22f),
                    )
                    Text(
                        text = stringResource(R.string.royal_map_hidden_zones),
                        color = RoyalGold.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    hiddenZones.forEach { (id, name) ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { onRestoreZone(id) }) {
                                Text(stringResource(R.string.royal_map_show_zone), color = RoyalGold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class RoyalMapDestination(val label: String, val position: LatLng)

@Suppress("DEPRECATION")
internal suspend fun findRoyalMapAddresses(context: Context, query: String, limit: Int): List<RoyalMapDestination> =
    withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) throw IOException("Geocoder unavailable")
        Geocoder(context, Locale.getDefault()).getFromLocationName(query, limit).orEmpty()
            .filter { it.hasLatitude() && it.hasLongitude() }
            .map { address -> RoyalMapDestination(address.mapLabel(query), LatLng(address.latitude, address.longitude)) }
            .distinct()
    }

private fun Address.mapLabel(query: String): String =
    getAddressLine(0)?.takeIf(String::isNotBlank)
        ?: listOfNotNull(featureName, locality, adminArea, countryName).distinct().joinToString(", ").ifBlank { query }

@Composable
internal fun RoyalMapAddressDialog(
    hasDestination: Boolean,
    onSelect: (RoyalMapDestination) -> Unit,
    onOpenInMaps: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(emptyList<RoyalMapDestination>()) }
    var status by remember { mutableStateOf<Int?>(null) }
    val canSearch = !searching && query.isNotBlank()

    fun search() {
        if (searching || query.isBlank()) return
        focusManager.clearFocus()
        searching = true
        status = null
        results = emptyList()
        val address = query.trim()
        scope.launch {
            try {
                results = findRoyalMapAddresses(context, address, 5)
                if (results.isEmpty()) status = R.string.royal_map_no_address
            } catch (_: IOException) {
                status = R.string.royal_map_geocoder_unavailable
            } catch (_: IllegalArgumentException) {
                status = R.string.royal_map_no_address
            } finally {
                searching = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101010),
        title = { Text(stringResource(R.string.royal_map_search_address), color = RoyalGold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it.take(300)
                        results = emptyList()
                        status = null
                    },
                    label = { Text(stringResource(R.string.royal_map_address_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !searching,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = RoyalGold,
                        focusedBorderColor = RoyalGold,
                    ),
                )
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth(), color = RoyalGold)
                status?.let {
                    Text(stringResource(it), color = Color.LightGray)
                    TextButton(onClick = { onOpenInMaps(query.trim()) }) {
                        Text("Start in-app route", color = RoyalGold)
                    }
                }
                results.forEach { result ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onSelect(result) },
                        color = Color(0xFF202020),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(result.label, modifier = Modifier.padding(12.dp).heightIn(min = 24.dp), color = Color.White)
                    }
                }
                if (hasDestination) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.royal_map_clear_destination), color = RoyalGold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSearch, onClick = { search() }) {
                Text(stringResource(R.string.royal_map_search), color = if (canSearch) RoyalGold else Color.Gray)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
