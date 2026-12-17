package com.royalshield.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.royalshield.app.R
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.delay

@Composable
internal fun StartupSecurityGuide(onScan: () -> Unit, onNetwork: () -> Unit, onReview: () -> Unit) {
    val visible = rememberSaveable { mutableStateOf(true) }
    if (!visible.value) return
    fun open(action: () -> Unit) {
        visible.value = false
        action()
    }
    AlertDialog(
        onDismissRequest = { visible.value = false },
        containerColor = Color(0xFF14120E),
        icon = { RoyalAgentGreeting() },
        title = { Text("Royal Agent", color = RoyalGold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Where would you like to start? These suggestions do not indicate a detected threat.", color = Color.White)
                TextButton(onClick = { open(onNetwork) }) { Text("Check my connection", color = RoyalGold) }
                TextButton(onClick = { open(onScan) }) { Text("Review a suspicious file", color = RoyalGold) }
                TextButton(onClick = { open(onReview) }) { Text("Describe a security issue", color = RoyalGold) }
            }
        },
        confirmButton = {
            TextButton(onClick = { visible.value = false }) { Text("NOT NOW", color = Color.LightGray) }
        }
    )
}

@Composable
private fun RoyalAgentGreeting() {
    val sheet = ImageBitmap.imageResource(R.drawable.royal_agent_greeting)
    val frame = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            // One greeting, then hold the relaxed smile until dismissal.
            val holds = longArrayOf(500, 50, 80, 60, 260, 100, 100, 130, 250, 80, 230, 110, 180, 120, 120)
            holds.forEachIndexed { index, duration ->
                delay(duration)
                frame.intValue = index + 1
            }
        }
    }
    Canvas(Modifier.size(88.dp).clip(CircleShape).border(1.dp, RoyalGold, CircleShape)) {
        val side = sheet.width / 4
        val index = frame.intValue
        drawImage(
            image = sheet,
            srcOffset = IntOffset(index % 4 * side, index / 4 * side),
            srcSize = IntSize(side, side),
            dstSize = IntSize(size.width.toInt(), size.height.toInt())
        )
    }
}
