package com.royalshield.app.ui.viewmodels

import android.content.Context
import com.royalshield.app.AppLanguage
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.royalshield.app.data.AssistantHistoryEntry
import com.royalshield.app.data.AssistantRepository
import com.royalshield.app.data.AssistantRepositoryResult
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.ui.voice.RealSystemSecurityStatus
import com.royalshield.app.ui.voice.RoyalShieldSystemContext
import com.royalshield.app.ui.voice.VoiceCommandRouter
import com.royalshield.app.ui.voice.VoiceDestination
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class VoiceAgentState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    INTERRUPTED,
    ERROR
}

data class VoiceAgentUiState(
    val state: VoiceAgentState = VoiceAgentState.IDLE,
    val statusText: String = "Tap the orb to speak.",
    val userTranscription: String = "",
    val agentReply: String = "",
    val rmsdB: Float = 0f,
    val isContinuousMode: Boolean = true,
    val preferredLanguage: String = "auto",
    val sessionTurnsCount: Int = 0,
    val pendingNavigation: VoiceDestination? = null,
    val isMuted: Boolean = false
)

class ConversationalVoiceAgentViewModel(
    private val sender: (suspend (
        message: String,
        history: List<AssistantHistoryEntry>
    ) -> AssistantRepositoryResult)? = null,
    private val statusProvider: (() -> RealSystemSecurityStatus)? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceAgentUiState())
    val uiState: StateFlow<VoiceAgentUiState> = _uiState.asStateFlow()

    private val sessionHistory = mutableListOf<AssistantHistoryEntry>()
    private var activeQueryJob: Job? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var appContext: Context? = null
    private var isTtsInitialized = false
    private var isSessionActive = false

    companion object {
        const val MAX_SESSION_HISTORY = 10
        const val UTTERANCE_ID_PREFIX = "royal_agent_voice_"

        val SYSTEM_PROMPT = """
You are Royal Shield AI, an intelligent voice assistant integrated into the Royal Shield security platform.
Speak naturally, clearly, and conversationally.
Your personality is confident, approachable, intelligent, and calm.
Avoid sounding like a scripted customer service bot.
When speaking Spanish, understand informal Cuban Spanish (e.g., "¿Qué bolá?", "Dime a ver", "Oye, ¿cómo está mi protección?", "asere", "finao", "dale mijo") and respond naturally without exaggerating slang.
Use short responses for simple questions.
Use detailed explanations when the user requests them.
Remember the context of the current conversation.
Ask clarifying questions only when necessary.
Never invent security information or claim to have performed actions that were not actually executed.
When the user interrupts you, stop speaking and listen to the new request.
Prioritize accurate information, privacy, security, and natural interaction.
        """.trimIndent()
    }

    init {
        // Load persistent preferences
        val continuous = runCatching { PreferencesManager.isVoiceContinuousModeEnabled() }.getOrDefault(true)
        val lang = runCatching { PreferencesManager.getVoicePreferredLanguage() }.getOrDefault("auto")
        _uiState.update { it.copy(isContinuousMode = continuous, preferredLanguage = lang) }
    }

    fun initAudioEngines(context: Context) {
        appContext = context.applicationContext
        isSessionActive = true

        if (speechRecognizer == null) {
            setupSpeechRecognizer(context)
        }
        if (textToSpeech == null) {
            setupTextToSpeech(context)
        }
    }

    private fun setupSpeechRecognizer(context: Context) {
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _uiState.update {
                            it.copy(
                                state = VoiceAgentState.LISTENING,
                                statusText = if (isSpanishPreferred()) "Escuchando... habla ahora" else "Listening... speak now",
                                rmsdB = 0f
                            )
                        }
                    }

                    override fun onBeginningOfSpeech() {
                        _uiState.update { it.copy(statusText = if (isSpanishPreferred()) "Escuchando..." else "Listening...") }
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        _uiState.update { it.copy(rmsdB = rmsdB) }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _uiState.update {
                            it.copy(
                                state = VoiceAgentState.PROCESSING,
                                statusText = if (isSpanishPreferred()) "Procesando..." else "Processing..."
                            )
                        }
                    }

                    override fun onError(error: Int) {
                        handleSpeechRecognizerError(error)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim()
                        if (!text.isNullOrEmpty()) {
                            processUserInput(text)
                        } else {
                            handleNoSpeechResult()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            _uiState.update { it.copy(userTranscription = partial) }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.ERROR,
                    statusText = "Speech recognition is not available on this device."
                )
            }
        }
    }

    private fun setupTextToSpeech(context: Context) {
        textToSpeech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsInitialized = true
                val locale = resolveTtsLocale()
                textToSpeech?.language = locale
                val rate = runCatching { PreferencesManager.getVoiceSpeechRate() }.getOrDefault(1.0f)
                textToSpeech?.setSpeechRate(rate)
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _uiState.update {
                            it.copy(
                                state = VoiceAgentState.SPEAKING,
                                statusText = if (isSpanishPreferred()) "Hablando (toca para interrumpir)..." else "Speaking (tap to interrupt)..."
                            )
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeechPlaybackFinished()
                    }

                    override fun onError(utteranceId: String?) {
                        _uiState.update {
                            it.copy(
                                state = VoiceAgentState.IDLE,
                                statusText = if (isSpanishPreferred()) "Toca el orbe para hablar" else "Tap orb to speak"
                            )
                        }
                    }
                })
            }
        }
    }

    /**
     * Called when user touches the orb or mic button.
     */
    fun onOrbClick() {
        when (_uiState.value.state) {
            VoiceAgentState.SPEAKING -> {
                // Interruption / Barge-in
                interruptSpeech()
            }
            VoiceAgentState.LISTENING -> {
                // Stop listening
                stopListening()
            }
            VoiceAgentState.PROCESSING -> {
                // In-flight query can be cancelled
                activeQueryJob?.cancel()
                _uiState.update {
                    it.copy(
                        state = VoiceAgentState.IDLE,
                        statusText = if (isSpanishPreferred()) "Cancelado. Toca para hablar" else "Cancelled. Tap to speak"
                    )
                }
            }
            VoiceAgentState.IDLE, VoiceAgentState.ERROR, VoiceAgentState.INTERRUPTED -> {
                startListening()
            }
        }
    }

    fun startListening() {
        if (!isSessionActive) isSessionActive = true
        activeQueryJob?.cancel()
        stopSpeechPlayback()

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            val lang = when (_uiState.value.preferredLanguage) {
                "es" -> "es-ES"
                "en" -> "en-US"
                else -> resolveTtsLocale().toLanguageTag()
            }
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        try {
            speechRecognizer?.startListening(intent)
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.LISTENING,
                    statusText = if (isSpanishPreferred()) "Escuchando..." else "Listening..."
                )
            }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.ERROR,
                    statusText = "Error starting microphone."
                )
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
        _uiState.update {
            it.copy(
                state = VoiceAgentState.IDLE,
                statusText = if (isSpanishPreferred()) "Toca el orbe para hablar" else "Tap orb to speak"
            )
        }
    }

    /**
     * Barge-in interruption handler.
     */
    fun interruptSpeech() {
        stopSpeechPlayback()
        _uiState.update {
            it.copy(
                state = VoiceAgentState.INTERRUPTED,
                statusText = if (isSpanishPreferred()) "Interrumpido. Escuchando..." else "Interrupted. Listening..."
            )
        }
        viewModelScope.launch {
            delay(150)
            if (isSessionActive) {
                startListening()
            }
        }
    }

    fun stopSpeechPlayback() {
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {}
    }

    /**
     * Process speech query from the user.
     */
    fun processUserInput(rawText: String) {
        val query = rawText.trim()
        if (query.isEmpty()) return

        _uiState.update {
            it.copy(
                userTranscription = query,
                state = VoiceAgentState.PROCESSING,
                statusText = if (isSpanishPreferred()) "Procesando..." else "Processing..."
            )
        }

        // Check if query is asking about real security status first
        val isSecurityQuery = RoyalShieldSystemContext.isAskingAboutSecurityStatus(query)

        // Check if query is a direct navigation command
        val destination = VoiceCommandRouter.resolve(query)
        if (!isSecurityQuery && destination != VoiceDestination.UNKNOWN && destination != VoiceDestination.AI_CHAT) {
            handleDirectNavigation(destination, query)
            return
        }

        // Query AI backend with factual system status injected
        activeQueryJob = viewModelScope.launch {
            val status = getSystemStatus()
            val factualContext = RoyalShieldSystemContext.formatSystemPromptContext(status)
            val isSecurityQuery = RoyalShieldSystemContext.isAskingAboutSecurityStatus(query)

            // Compose message with factual status when relevant
            val finalMessage = if (isSecurityQuery) {
                "$factualContext\n\nUser question: $query"
            } else {
                query
            }

            // Build history payload with session history
            val historyToSend = sessionHistory.takeLast(MAX_SESSION_HISTORY)

            val response = executeChatQuery(finalMessage, historyToSend)

            when (response) {
                is AssistantRepositoryResult.Success -> {
                    val reply = response.reply.trim()
                    
                    // Add to session memory
                    sessionHistory.add(AssistantHistoryEntry(role = "user", content = query))
                    sessionHistory.add(AssistantHistoryEntry(role = "assistant", content = reply))

                    _uiState.update {
                        it.copy(
                            agentReply = reply,
                            sessionTurnsCount = sessionHistory.size / 2,
                            statusText = if (isSpanishPreferred()) "Respondiendo..." else "Speaking..."
                        )
                    }

                    speakResponse(reply)
                }
                is AssistantRepositoryResult.Error -> {
                    val errorReply = if (isSecurityQuery) {
                        // Fallback: provide truthful factual status directly even if network fails
                        RoyalShieldSystemContext.generateDirectStatusResponse(status, isSpanishPreferred())
                    } else {
                        response.message
                    }

                    _uiState.update {
                        it.copy(
                            agentReply = errorReply,
                            state = VoiceAgentState.ERROR,
                            statusText = errorReply
                        )
                    }
                    speakResponse(errorReply, isError = true)
                }
            }
        }
    }

    private suspend fun executeChatQuery(
        message: String,
        history: List<AssistantHistoryEntry>
    ): AssistantRepositoryResult {
        return sender?.invoke(message, history)
            ?: AssistantRepository().sendMessage(
                message,
                history,
                SYSTEM_PROMPT + if (isSpanishPreferred()) "\nReply in professional Spanish." else "\nReply in professional English."
            )
    }

    private fun handleDirectNavigation(destination: VoiceDestination, query: String) {
        val verbalAck = when (destination) {
            VoiceDestination.VPN -> if (isSpanishPreferred()) "Abriendo Red Privada Virtual VPN." else "Opening Royal VPN."
            VoiceDestination.FILE_SCAN -> if (isSpanishPreferred()) "Iniciando escáner de seguridad y archivos." else "Starting File and Security Scanner."
            VoiceDestination.QR_SCANNER -> if (isSpanishPreferred()) "Abriendo escáner QR seguro." else "Opening secure QR scanner."
            VoiceDestination.PHISHING -> if (isSpanishPreferred()) "Abriendo protección contra phishing." else "Opening Phishing Protection."
            VoiceDestination.SOS -> if (isSpanishPreferred()) "Abriendo protocolo de emergencia SOS." else "Opening SOS emergency protocol."
            VoiceDestination.MAP -> if (isSpanishPreferred()) "Abriendo mapa interactivo de amenazas." else "Opening Threat Map."
            VoiceDestination.SETTINGS -> if (isSpanishPreferred()) "Abriendo ajustes de seguridad." else "Opening Security Settings."
            VoiceDestination.AUTOMATION -> if (isSpanishPreferred()) "Abriendo panel de automatización." else "Opening Automation panel."
            else -> query
        }

        sessionHistory.add(AssistantHistoryEntry(role = "user", content = query))
        sessionHistory.add(AssistantHistoryEntry(role = "assistant", content = verbalAck))

        _uiState.update {
            it.copy(
                agentReply = verbalAck,
                pendingNavigation = destination,
                sessionTurnsCount = sessionHistory.size / 2
            )
        }

        speakResponse(verbalAck)
    }

    fun onNavigationHandled() {
        _uiState.update { it.copy(pendingNavigation = null) }
    }

    private fun speakResponse(text: String, isError: Boolean = false) {
        if (_uiState.value.isMuted) {
            if (!isError) _uiState.update { it.copy(state = VoiceAgentState.IDLE) }
            return
        }

        if (!isError) {
            _uiState.update { it.copy(state = VoiceAgentState.SPEAKING) }
        }
        val utteranceId = "$UTTERANCE_ID_PREFIX${System.currentTimeMillis()}"

        if (textToSpeech != null && isTtsInitialized) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } else {
            // If TTS is not initialized or running in unit test
            if (!isError) {
                onSpeechPlaybackFinished()
            }
        }
    }

    private fun onSpeechPlaybackFinished() {
        viewModelScope.launch {
            delay(300)
            if (_uiState.value.state == VoiceAgentState.ERROR) {
                return@launch
            }
            if (isSessionActive && _uiState.value.isContinuousMode) {
                // Continuous turn-taking: automatically re-arm microphone
                startListening()
            } else {
                _uiState.update {
                    it.copy(
                        state = VoiceAgentState.IDLE,
                        statusText = if (isSpanishPreferred()) "Toca el orbe para hablar" else "Tap orb to speak"
                    )
                }
            }
        }
    }

    private fun handleSpeechRecognizerError(error: Int) {
        val (isRecoverable, errorMsg) = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                Pair(true, if (isSpanishPreferred()) "No escuché nada. Toca para hablar" else "Didn't catch that. Tap to speak")
            }
            SpeechRecognizer.ERROR_AUDIO -> Pair(false, "Microphone audio error")
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Pair(false, "Microphone permission not granted")
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> Pair(true, "Network error during speech recognition")
            else -> Pair(true, "Speech not recognized")
        }

        if (isRecoverable && _uiState.value.isContinuousMode && isSessionActive) {
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.IDLE,
                    statusText = errorMsg
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.ERROR,
                    statusText = errorMsg
                )
            }
        }
    }

    private fun handleNoSpeechResult() {
        if (_uiState.value.isContinuousMode && isSessionActive) {
            startListening()
        } else {
            _uiState.update {
                it.copy(
                    state = VoiceAgentState.IDLE,
                    statusText = if (isSpanishPreferred()) "Toca el orbe para hablar" else "Tap orb to speak"
                )
            }
        }
    }

    private fun getSystemStatus(): RealSystemSecurityStatus {
        return statusProvider?.invoke()
            ?: appContext?.let { RoyalShieldSystemContext.getRealStatus(it) }
            ?: RealSystemSecurityStatus(
                isSystemArmed = true,
                vpnStateDescription = "Disconnected",
                isVpnConnected = false,
                voiceCallsScreened = 0,
                voiceThreatsBlocked = 0,
                emergencyContactsCount = 0,
                userName = null
            )
    }

    // ===== Memory & Preferences Controls =====

    fun clearSessionMemory() {
        sessionHistory.clear()
        _uiState.update {
            it.copy(
                userTranscription = "",
                agentReply = "",
                sessionTurnsCount = 0,
                statusText = if (isSpanishPreferred()) "Memoria de conversación reiniciada." else "Conversation memory reset."
            )
        }
    }

    fun clearPersistentMemory() {
        clearSessionMemory()
        runCatching { PreferencesManager.clearVoicePreferences() }
        _uiState.update {
            it.copy(
                isContinuousMode = true,
                preferredLanguage = "auto"
            )
        }
    }

    fun toggleContinuousMode() {
        val newMode = !_uiState.value.isContinuousMode
        _uiState.update { it.copy(isContinuousMode = newMode) }
        runCatching { PreferencesManager.setVoiceContinuousModeEnabled(newMode) }
    }

    fun setPreferredLanguage(lang: String) {
        _uiState.update { it.copy(preferredLanguage = lang) }
        runCatching { PreferencesManager.setVoicePreferredLanguage(lang) }
        if (isTtsInitialized) {
            textToSpeech?.language = resolveTtsLocale()
        }
    }

    fun toggleMute() {
        val newMuted = !_uiState.value.isMuted
        if (newMuted) {
            stopSpeechPlayback()
        }
        _uiState.update { it.copy(isMuted = newMuted) }
    }

    fun isSpanishPreferred(): Boolean {
        return when (_uiState.value.preferredLanguage) {
            "es" -> true
            "en" -> false
            else -> appContext?.let(AppLanguage::current) == "es"
        }
    }

    private fun resolveTtsLocale(): Locale {
        return when (_uiState.value.preferredLanguage) {
            "es" -> Locale.forLanguageTag("es-ES")
            "en" -> Locale.US
            else -> Locale.forLanguageTag(appContext?.let(AppLanguage::current) ?: "en")
        }
    }

    fun onPauseSession() {
        isSessionActive = false
        activeQueryJob?.cancel()
        stopSpeechPlayback()
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
        _uiState.update { it.copy(state = VoiceAgentState.IDLE) }
    }

    override fun onCleared() {
        super.onCleared()
        isSessionActive = false
        activeQueryJob?.cancel()
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {}

        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
        } catch (_: Exception) {}
    }
}
