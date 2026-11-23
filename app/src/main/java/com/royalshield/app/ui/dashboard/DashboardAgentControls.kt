package com.royalshield.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.royalshield.app.ui.components.RoyalSecurityOrb
import com.royalshield.app.ui.components.RoyalSecurityOrbState

data class DashboardAgentControlPresentation(
    val label: String,
    val requiresConfirmation: Boolean,
)

fun dashboardAgentControlPresentation(armed: Boolean) = DashboardAgentControlPresentation(
    label = if (armed) "SYSTEM ARMED" else "SYSTEM DISARMED",
    requiresConfirmation = armed,
)

@Composable
fun DashboardAgentCenter(
    armed: Boolean,
    onVoiceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presentation = dashboardAgentControlPresentation(armed)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RoyalSecurityOrb(
            state = RoyalSecurityOrbState.ACTIVE,
            modifier = Modifier.size(172.dp),
            onClick = onVoiceClick,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = presentation.label,
            color = if (armed) Color(0xFF00FF94) else Color(0xFFFF3B30),
            fontWeight = FontWeight.Bold,
        )
    }
}
