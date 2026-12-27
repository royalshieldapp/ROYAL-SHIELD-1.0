package com.royalshield.app.ui.components

import androidx.compose.ui.res.stringResource
import com.royalshield.app.R

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.royalshield.app.ui.theme.CyberCyan
import com.royalshield.app.ui.theme.RoyalGold
import com.royalshield.app.ui.viewmodels.ConversationalVoiceAgentViewModel
import com.royalshield.app.ui.viewmodels.VoiceAgentState
import com.royalshield.app.ui.voice.VoiceDestination

@Composable
fun DidAgentDialog(
    onDismiss: () -> Unit,
    onVoiceCommand: (String) -> Unit,
    viewModel: ConversationalVoiceAgentViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    // Initialize audio engines (SpeechRecognizer + TextToSpeech)
    DisposableEffect(context) {
        viewModel.initAudioEngines(context)
        onDispose {
            viewModel.onPauseSession()
        }
    }

    // Handle any pending direct navigation requested verbally
    LaunchedEffect(uiState.pendingNavigation) {
        uiState.pendingNavigation?.let { destination ->
            val commandString = when (destination) {
                VoiceDestination.FILE_SCAN -> "scan"
                VoiceDestination.VPN -> "vpn"
                VoiceDestination.QR_SCANNER -> "qr"
                VoiceDestination.PHISHING -> "phishing"
                VoiceDestination.SOS -> "sos"
                VoiceDestination.MAP -> "map"
                VoiceDestination.SETTINGS -> "settings"
                VoiceDestination.AUTOMATION -> "automation"
                VoiceDestination.AI_CHAT -> "chatbot"
                VoiceDestination.UNKNOWN -> ""
            }
            if (commandString.isNotEmpty()) {
                viewModel.onNavigationHandled()
                onVoiceCommand(commandString)
            }
        }
    }

    // Permission launcher for microphone
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startListening()
        }
    }

    fun requestMicOrStart() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.onOrbClick()
        }
    }

    Dialog(
        onDismissRequest = {
            viewModel.onPauseSession()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090A0F).copy(alpha = 0.96f))
        ) {
            // Subtle golden atmospheric glow in background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                RoyalGold.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            radius = 900f
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header: Title, turn counter, memory reset, close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "ROYAL SHIELD AI",
                            color = RoyalGold,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            fontSize = 17.sp
                        )
                        if (uiState.sessionTurnsCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RoyalGold.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Turn ${uiState.sessionTurnsCount}",
                                    color = RoyalGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Reset memory button
                        IconButton(
                            onClick = { viewModel.clearSessionMemory() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = stringResource(R.string.agent_clear_conversation),
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Mute button
                        IconButton(
                            onClick = { viewModel.toggleMute() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (uiState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Mute",
                                tint = if (uiState.isMuted) Color.Red else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Close button
                        IconButton(
                            onClick = {
                                viewModel.onPauseSession()
                                onDismiss()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Middle: Royal Security Orb + Pulse waves when active/speaking
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulsing animated wave rings during speaking / listening
                    if (uiState.state == VoiceAgentState.LISTENING || uiState.state == VoiceAgentState.SPEAKING) {
                        val infiniteTransition = rememberInfiniteTransition(label = "pulse_rings")
                        val ringScale by infiniteTransition.animateFloat(
                            initialValue = 0.95f,
                            targetValue = 1.35f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1400, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "ring_scale"
                        )
                        val ringAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.45f,
                            targetValue = 0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1400, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "ring_alpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(240.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .border(
                                    BorderStroke(
                                        2.dp,
                                        if (uiState.state == VoiceAgentState.SPEAKING) RoyalGold.copy(alpha = ringAlpha) else CyberCyan.copy(alpha = ringAlpha)
                                    ),
                                    CircleShape
                                )
                        )
                    }

                    val orbState = when (uiState.state) {
                        VoiceAgentState.IDLE -> RoyalSecurityOrbState.ACTIVE
                        VoiceAgentState.LISTENING -> RoyalSecurityOrbState.LISTENING
                        VoiceAgentState.PROCESSING -> RoyalSecurityOrbState.SETUP
                        VoiceAgentState.SPEAKING -> RoyalSecurityOrbState.ACTIVE
                        VoiceAgentState.INTERRUPTED -> RoyalSecurityOrbState.LISTENING
                        VoiceAgentState.ERROR -> RoyalSecurityOrbState.LOCKED
                    }

                    RoyalSecurityOrb(
                        state = orbState,
                        modifier = Modifier.size(230.dp),
                        onClick = { requestMicOrStart() }
                    )
                }

                // Bottom section: Dialog text, suggested questions, and controls
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Live status text
                    Text(
                        text = uiState.statusText,
                        color = when (uiState.state) {
                            VoiceAgentState.ERROR -> Color(0xFFFF5252)
                            VoiceAgentState.SPEAKING -> RoyalGold
                            VoiceAgentState.LISTENING -> CyberCyan
                            else -> Color.White.copy(alpha = 0.85f)
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    // Transcript card: User transcription + Agent reply
                    if (uiState.userTranscription.isNotEmpty() || uiState.agentReply.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF141722).copy(alpha = 0.85f))
                                .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                .padding(14.dp)
                        ) {
                            if (uiState.userTranscription.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.agent_transcript_you, uiState.userTranscription),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (uiState.agentReply.isNotEmpty()) {
                                if (uiState.userTranscription.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                Text(
                                    text = "Royal Shield: ${uiState.agentReply}",
                                    color = RoyalGold,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Suggested Questions & Commands (horizontal scroll)
                    val suggestions = listOf(
                        Pair(stringResource(R.string.agent_prompt_status), Icons.Default.Security),
                        Pair(stringResource(R.string.agent_prompt_settings), Icons.Default.Shield),
                        Pair(stringResource(R.string.agent_prompt_vpn), Icons.Default.Lock),
                        Pair(stringResource(R.string.agent_prompt_scan), Icons.Default.Search),
                        Pair(stringResource(R.string.agent_prompt_qr), Icons.Default.QrCodeScanner),
                        Pair(stringResource(R.string.agent_prompt_sos), Icons.Default.Warning),
                        Pair(stringResource(R.string.agent_prompt_map), Icons.Default.Map)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEach { (text, icon) ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.35f)),
                                modifier = Modifier.clickable {
                                    viewModel.processUserInput(text)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = RoyalGold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = text,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Controls Row: Hands-free Continuous Mode toggle, Language selector, and Orb/Mic trigger
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Hands-free / Continuous conversation pill
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (uiState.isContinuousMode) RoyalGold.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(
                                1.dp,
                                if (uiState.isContinuousMode) RoyalGold else Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.clickable { viewModel.toggleContinuousMode() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (uiState.isContinuousMode) stringResource(R.string.agent_hands_free_on) else stringResource(R.string.agent_hands_free_off),
                                    color = if (uiState.isContinuousMode) RoyalGold else Color.White.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Big interactive button (Mic / Interruption / Stop)
                        val micButtonColor = when (uiState.state) {
                            VoiceAgentState.SPEAKING -> Color(0xFFFF9800) // Orange to interrupt
                            VoiceAgentState.LISTENING -> Color(0xFFE53935) // Red for recording
                            VoiceAgentState.PROCESSING -> Color.Gray
                            else -> RoyalGold
                        }

                        val micIcon = when (uiState.state) {
                            VoiceAgentState.SPEAKING -> Icons.Default.Stop
                            VoiceAgentState.LISTENING -> Icons.Default.Mic
                            else -> Icons.Default.Mic
                        }

                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(micButtonColor)
                                .clickable { requestMicOrStart() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = micIcon,
                                contentDescription = if (uiState.state == VoiceAgentState.SPEAKING) stringResource(R.string.agent_interrupt) else stringResource(R.string.agent_speak),
                                tint = Color.Black,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        // Language selector pill (Auto / ES / EN)
                        val currentLang = uiState.preferredLanguage
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable {
                                val nextLang = when (currentLang) {
                                    "auto" -> "es"
                                    "es" -> "en"
                                    else -> "auto"
                                }
                                viewModel.setPreferredLanguage(nextLang)
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.agent_voice_language, currentLang.uppercase()),
                                color = RoyalGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
