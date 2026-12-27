package com.royalshield.app.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royalshield.app.R
import com.royalshield.app.managers.DidManager
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.ui.theme.RoyalGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DidAvatarPreviewCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var savedLink by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        savedLink = withContext(Dispatchers.IO) {
            runCatching { PreferencesManager.getDidShareLink()?.let(DidManager::parseShareLink) }
                .getOrNull()
        }
        loading = false
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFF2A2A2A))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.did_preview_description),
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.85f)
            )
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it.take(4096)
                    message = null
                },
                label = { Text(stringResource(R.string.did_preview_link)) },
                placeholder = {
                    val hint = if (savedLink == null) R.string.did_preview_paste else R.string.did_preview_saved
                    Text(stringResource(hint))
                },
                enabled = !loading,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            message?.let {
                Text(stringResource(it), color = RoyalGold, fontSize = 12.sp)
            }
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = Color.Black),
                enabled = !loading && (input.isNotBlank() || savedLink != null),
                onClick = open@{
                    val link = if (input.isBlank()) savedLink else DidManager.parseShareLink(input)
                    if (link == null) {
                        message = R.string.did_preview_invalid
                        return@open
                    }
                    try {
                        CustomTabsIntent.Builder()
                            .setShowTitle(true)
                            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                            .build()
                            .launchUrl(context, Uri.parse(link))
                    } catch (_: ActivityNotFoundException) {
                        message = R.string.did_preview_no_browser
                        return@open
                    }
                    if (link != savedLink) {
                        loading = true
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { PreferencesManager.saveDidShareLink(link) }
                                    .getOrDefault(false)
                            }
                            if (saved) {
                                savedLink = link
                                input = ""
                            } else {
                                message = R.string.did_preview_storage_unavailable
                            }
                            loading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Text(stringResource(R.string.did_preview_open), modifier = Modifier.padding(start = 8.dp))
            }
            if (savedLink != null) {
                TextButton(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        scope.launch {
                            val cleared = withContext(Dispatchers.IO) {
                                runCatching { PreferencesManager.saveDidShareLink(null) }
                                    .getOrDefault(false)
                            }
                            if (cleared) {
                                savedLink = null
                                message = null
                            } else {
                                message = R.string.did_preview_storage_unavailable
                            }
                            loading = false
                        }
                    }
                ) {
                    Text(stringResource(R.string.did_preview_forget), color = RoyalGold)
                }
            }
        }
    }
}
