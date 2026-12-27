package com.royalshield.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.royalshield.app.AppLanguage
import com.royalshield.app.R

@Composable
internal fun AppLanguageSetting() {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val selected = remember(context, configuration) { AppLanguage.current(context) }
    var choosing by remember { mutableStateOf(false) }
    val currentLabel = if (selected == "es") "Español" else "English"

    SettingsSection(
        title = stringResource(R.string.app_language_title),
        description = stringResource(R.string.app_language_description),
    ) {
        SettingsNavigationItem(
            title = currentLabel,
            icon = Icons.Default.Language,
            onClick = { choosing = true },
        )
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.app_language_title)) },
            text = { Text(stringResource(R.string.app_language_description), Modifier.padding(bottom = 4.dp)) },
            confirmButton = {
                TextButton(onClick = {
                    choosing = false
                    context.findActivity()?.let { AppLanguage.select(it, "en") }
                }) { Text("English") }
            },
            dismissButton = {
                TextButton(onClick = {
                    choosing = false
                    context.findActivity()?.let { AppLanguage.select(it, "es") }
                }) { Text("Español") }
            },
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
