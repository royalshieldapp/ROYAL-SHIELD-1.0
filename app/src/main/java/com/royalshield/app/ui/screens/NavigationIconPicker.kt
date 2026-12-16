package com.royalshield.app.ui.screens

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.R
import com.royalshield.app.ui.theme.RoyalGold

internal enum class NavigationIcon(val label: String, @DrawableRes val drawable: Int) {
    ARROW("Arrow", R.drawable.ic_map_nav_arrow_3d),
    PAGANI("Pagani", R.drawable.nav_royal_pagani),
    DUCATI("Ducati", R.drawable.nav_royal_ducati),
    ALIEN("Alien", R.drawable.nav_royal_alien),
    HACKER("Hacker", R.drawable.nav_royal_hacker),
    SHIELD("Shield", R.drawable.nav_royal_shield),
    DOT("Blue dot", R.drawable.nav_royal_dot);

    companion object {
        fun restore(value: String?) = values().firstOrNull { it.name == value } ?: ARROW
    }
}

internal class NavigationIconPreference(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("map_display", Context.MODE_PRIVATE)
    fun read() = NavigationIcon.restore(prefs.getString("navigation_icon", null))
    fun save(icon: NavigationIcon) = prefs.edit().putString("navigation_icon", icon.name).apply()
}

@Composable
internal fun NavigationIconPicker(selected: NavigationIcon, dismiss: () -> Unit, select: (NavigationIcon) -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        containerColor = Color(0xFF101010),
        title = { Text("Navigation icon", color = RoyalGold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shown in Navigate mode with a GPS position.", color = Color.LightGray, fontSize = 12.sp)
                NavigationIcon.values().toList().chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { icon ->
                            val active = selected == icon
                            Surface(
                                onClick = { select(icon) }, modifier = Modifier.weight(1f),
                                color = if (active) Color(0xFF342912) else Color(0xFF191919),
                                border = BorderStroke(1.dp, RoyalGold.copy(if (active) 1f else .32f)),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(painterResource(icon.drawable), null, Modifier.size(54.dp))
                                    Text((if (active) "✓ " else "") + icon.label, color = RoyalGold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Close", color = RoyalGold) } }
    )
}
