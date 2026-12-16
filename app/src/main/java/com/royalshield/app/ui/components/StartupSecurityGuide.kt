package com.royalshield.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import com.royalshield.app.ui.theme.RoyalGold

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
        title = { Text("Royal Agent", color = RoyalGold) },
        text = {
            Column {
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
