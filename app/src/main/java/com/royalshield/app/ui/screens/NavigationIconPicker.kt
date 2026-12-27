package com.royalshield.app.ui.screens

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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

/**
 * Translucent, non-modal floating glassmorphism picker for the navigation icon.
 * Selection previews immediately on the map while the panel remains open so users
 * can compare icons directly behind the glass card and pan/zoom freely outside it.
 */
@Composable
internal fun NavigationIconPickerGlassPanel(
    visible: Boolean,
    selected: NavigationIcon,
    dismiss: () -> Unit,
    select: (NavigationIcon) -> Unit,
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
                .widthIn(min = 244.dp, max = 304.dp)
                .heightIn(max = 420.dp)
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
                    text = "Navigation icon",
                    color = RoyalGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = dismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = RoyalGold.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = "Live preview enabled — tap any icon.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NavigationIcon.values().toList().chunked(2).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { icon ->
                            val active = selected == icon
                            Surface(
                                onClick = { select(icon) },
                                modifier = Modifier.weight(1f),
                                color = if (active) {
                                    RoyalGold.copy(alpha = 0.24f)
                                } else {
                                    Color.Black.copy(alpha = 0.28f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    RoyalGold.copy(if (active) 0.95f else 0.28f),
                                ),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Column(
                                    Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Image(painterResource(icon.drawable), null, Modifier.size(48.dp))
                                    Text(
                                        text = (if (active) "✓ " else "") + icon.label,
                                        color = if (active) RoyalGold else Color.White.copy(alpha = 0.92f),
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
