package com.royalshield.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.ui.theme.RoyalGold

data class OrbColorPreset(
    val id: String,
    val name: String,
    val color: Color,
    val secondaryColor: Color
)

val AGENT_ORB_COLOR_PRESETS = listOf(
    OrbColorPreset("gold", "Royal Gold", Color(0xFFFFD54F), Color(0xFFFF8F00)),
    OrbColorPreset("cyan", "Cyber Cyan", Color(0xFF00E5FF), Color(0xFF0091EA)),
    OrbColorPreset("emerald", "Emerald Matrix", Color(0xFF00E676), Color(0xFF00C853)),
    OrbColorPreset("ruby", "Ruby Protocol", Color(0xFFFF1744), Color(0xFFD50000)),
    OrbColorPreset("amethyst", "Amethyst Void", Color(0xFFE040FB), Color(0xFFAA00FF)),
    OrbColorPreset("cobalt", "Cobalt Pulse", Color(0xFF2979FF), Color(0xFF00B0FF)),
    OrbColorPreset("solar", "Solar Plasma", Color(0xFFFF6D00), Color(0xFFFF9100)),
    OrbColorPreset("diamond", "Diamond Frost", Color(0xFFE0F7FA), Color(0xFF80DEEA))
)

@Composable
fun AgentOrbColorPicker(
    modifier: Modifier = Modifier,
    onColorSelected: (Color) -> Unit = {}
) {
    var selectedColorVal by remember {
        mutableLongStateOf(PreferencesManager.getAgentOrbColor())
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141418).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "Orb Color",
                    tint = RoyalGold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "AI AGENT ORB PLASMA COLOR",
                    color = RoyalGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.1.sp
                )
            }

            val scrollState = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AGENT_ORB_COLOR_PRESETS.forEach { preset ->
                    val isSelected = (selectedColorVal == preset.color.value.toLong())
                    val animatedBorder by animateColorAsState(
                        targetValue = if (isSelected) Color.White else Color.Transparent,
                        animationSpec = tween(250),
                        label = "color-border"
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clickable {
                                val colVal = preset.color.value.toLong()
                                selectedColorVal = colVal
                                PreferencesManager.setAgentOrbColor(colVal)
                                onColorSelected(preset.color)
                            }
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .shadow(
                                    elevation = if (isSelected) 10.dp else 2.dp,
                                    shape = CircleShape,
                                    ambientColor = preset.color,
                                    spotColor = preset.color
                                )
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else preset.color.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            preset.color,
                                            preset.secondaryColor
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = Color.Black,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Text(
                            text = preset.name,
                            color = if (isSelected) RoyalGold else Color.White.copy(alpha = 0.65f),
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
