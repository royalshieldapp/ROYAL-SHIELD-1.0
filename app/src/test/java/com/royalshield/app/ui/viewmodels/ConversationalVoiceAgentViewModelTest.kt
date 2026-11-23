package com.royalshield.app.ui.viewmodels

import com.royalshield.app.data.AssistantHistoryEntry
import com.royalshield.app.data.AssistantRepositoryResult
import com.royalshield.app.ui.voice.RealSystemSecurityStatus
import com.royalshield.app.ui.voice.RoyalShieldSystemContext
import com.royalshield.app.ui.voice.VoiceDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationalVoiceAgentViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private val fakeSecurityStatus = RealSystemSecurityStatus(
        isSystemArmed = true,
        vpnStateDescription = "Conectado y seguro",
        isVpnConnected = true,
        voiceCallsScreened = 4,
        voiceThreatsBlocked = 1,
        emergencyContactsCount = 2,
        userName = "Carlos"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun test01_naturalSpanishConversation() = testScope.runTest {
        var lastReceivedMessage: String? = null
        var lastReceivedHistory: List<AssistantHistoryEntry>? = null

        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { message, history ->
                lastReceivedMessage = message
                lastReceivedHistory = history
                AssistantRepositoryResult.Success("Tu dispositivo cuenta con monitoreo activo de red y protección en tiempo real.")
            },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.setPreferredLanguage("es")
        viewModel.processUserInput("¿Puedes explicarme cómo funciona la protección en tiempo real?")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("¿Puedes explicarme cómo funciona la protección en tiempo real?", state.userTranscription)
        assertEquals("Tu dispositivo cuenta con monitoreo activo de red y protección en tiempo real.", state.agentReply)
        assertEquals(1, state.sessionTurnsCount)
        assertEquals(VoiceAgentState.IDLE, state.state)
        assertNotNull(lastReceivedMessage)
    }

    @Test
    fun test02_cubanSpanishExpressions() = testScope.runTest {
        val cubanPhrases = listOf(
            "¿Qué bolá asere? Dime a ver cómo está mi protección",
            "Oye, ¿cómo está mi protección?",
            "¿Qué vuelta con el escudo?",
            "Dime a ver cómo anda la cosa"
        )

        for (phrase in cubanPhrases) {
            assertTrue(
                "La frase cubana '$phrase' debe ser detectada como consulta de estado de seguridad",
                RoyalShieldSystemContext.isAskingAboutSecurityStatus(phrase)
            )
        }

        var messageSentToAi: String? = null
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { message, _ ->
                messageSentToAi = message
                AssistantRepositoryResult.Success("¡Qué bolá Carlos! Tu escudo está armado y el VPN está conectado.")
            },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.processUserInput("¿Qué bolá asere? Dime a ver cómo está mi protección")
        advanceUntilIdle()

        assertNotNull(messageSentToAi)
        assertTrue(messageSentToAi!!.contains("[ESTADO REAL Y VERIFICADO DE ROYAL SHIELD]"))
        assertTrue(messageSentToAi!!.contains("ARMADO"))
        assertTrue(messageSentToAi!!.contains("Conectado y seguro"))
        assertEquals("¡Qué bolá Carlos! Tu escudo está armado y el VPN está conectado.", viewModel.uiState.value.agentReply)
    }

    @Test
    fun test03_englishConversation() = testScope.runTest {
        val englishQueries = listOf(
            "How is my protection?",
            "Is my system armed?",
            "What is my current security status?"
        )

        for (query in englishQueries) {
            assertTrue(
                "English query '$query' should be recognized as security status query",
                RoyalShieldSystemContext.isAskingAboutSecurityStatus(query)
            )
        }

        var receivedMessage: String? = null
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { message, _ ->
                receivedMessage = message
                AssistantRepositoryResult.Success("Your Royal Shield is fully armed and VPN is connected.")
            },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.setPreferredLanguage("en")
        assertFalse(viewModel.isSpanishPreferred())

        viewModel.processUserInput("How is my protection?")
        advanceUntilIdle()

        assertNotNull(receivedMessage)
        assertTrue(receivedMessage!!.contains("[ESTADO REAL Y VERIFICADO DE ROYAL SHIELD]"))
        assertEquals("Your Royal Shield is fully armed and VPN is connected.", viewModel.uiState.value.agentReply)
    }

    @Test
    fun test04_interruptingAgentWhileSpeaking() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ ->
                AssistantRepositoryResult.Success("Actualmente Royal Shield está monitoreando todas las conexiones...")
            },
            statusProvider = { fakeSecurityStatus }
        )

        // Process a query that sets state to speaking / finished
        viewModel.processUserInput("Dime un reporte largo")
        advanceUntilIdle()

        // User interrupts during speech
        viewModel.interruptSpeech()
        assertEquals(VoiceAgentState.INTERRUPTED, viewModel.uiState.value.state)

        // Give time for re-arm
        advanceUntilIdle()
        // Should safely transition without crash or overlapping audio
        assertNotNull(viewModel.uiState.value.statusText)
    }

    @Test
    fun test05_multipleFollowUpQuestions() = testScope.runTest {
        val recordedHistories = mutableListOf<List<AssistantHistoryEntry>>()

        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, history ->
                recordedHistories.add(history.toList())
                if (history.isEmpty()) {
                    AssistantRepositoryResult.Success("Se detectaron 3 intentos de phishing recientes.")
                } else {
                    AssistantRepositoryResult.Success("El más peligroso fue un enlace SMS de suplantación bancaria.")
                }
            },
            statusProvider = { fakeSecurityStatus }
        )

        // Turn 1
        viewModel.processUserInput("Muéstrame las amenazas recientes.")
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.sessionTurnsCount)
        assertEquals("Se detectaron 3 intentos de phishing recientes.", viewModel.uiState.value.agentReply)

        // Turn 2: Follow-up referencing turn 1
        viewModel.processUserInput("¿Y cuáles son las más peligrosas?")
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.sessionTurnsCount)
        assertEquals("El más peligroso fue un enlace SMS de suplantación bancaria.", viewModel.uiState.value.agentReply)

        // Verify history was properly maintained and passed in turn 2
        val turn2History = recordedHistories.last()
        assertTrue(turn2History.any { it.content == "Muéstrame las amenazas recientes." })
        assertTrue(turn2History.any { it.content == "Se detectaron 3 intentos de phishing recientes." })
    }

    @Test
    fun test06_switchingBetweenSpanishAndEnglish() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ -> AssistantRepositoryResult.Success("OK") },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.setPreferredLanguage("es")
        assertTrue(viewModel.isSpanishPreferred())
        assertEquals("es", viewModel.uiState.value.preferredLanguage)

        viewModel.setPreferredLanguage("en")
        assertFalse(viewModel.isSpanishPreferred())
        assertEquals("en", viewModel.uiState.value.preferredLanguage)

        viewModel.setPreferredLanguage("auto")
        assertEquals("auto", viewModel.uiState.value.preferredLanguage)
    }

    @Test
    fun test07_askingAboutActualRoyalShieldProtectionStatus() = testScope.runTest {
        val disarmedStatus = fakeSecurityStatus.copy(
            isSystemArmed = false,
            vpnStateDescription = "Desconectado",
            isVpnConnected = false
        )

        val promptContextArmed = RoyalShieldSystemContext.formatSystemPromptContext(fakeSecurityStatus)
        assertTrue(promptContextArmed.contains("ARMADO (Activo y Protegiendo)"))
        assertTrue(promptContextArmed.contains("Conectado y seguro"))
        assertTrue(promptContextArmed.contains("Carlos"))

        val promptContextDisarmed = RoyalShieldSystemContext.formatSystemPromptContext(disarmedStatus)
        assertTrue(promptContextDisarmed.contains("DESARMADO (Inactivo / En Espera)"))
        assertTrue(promptContextDisarmed.contains("Desconectado"))

        val directArmedEs = RoyalShieldSystemContext.generateDirectStatusResponse(fakeSecurityStatus, true)
        assertTrue(directArmedEs.contains("activo y protegiendo"))
        assertTrue(directArmedEs.contains("conectado"))

        val directDisarmedEs = RoyalShieldSystemContext.generateDirectStatusResponse(disarmedStatus, true)
        assertTrue(directDisarmedEs.contains("desarmado"))
        assertTrue(directDisarmedEs.contains("desconectado"))
    }

    @Test
    fun test08_directNavigationCommands() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ -> AssistantRepositoryResult.Success("OK") },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.setPreferredLanguage("es")

        viewModel.processUserInput("abre el vpn")
        advanceUntilIdle()
        assertEquals(VoiceDestination.VPN, viewModel.uiState.value.pendingNavigation)
        assertTrue(viewModel.uiState.value.agentReply.contains("VPN"))

        viewModel.onNavigationHandled()
        assertNull(viewModel.uiState.value.pendingNavigation)

        viewModel.processUserInput("escanear mis archivos")
        advanceUntilIdle()
        assertEquals(VoiceDestination.FILE_SCAN, viewModel.uiState.value.pendingNavigation)

        viewModel.onNavigationHandled()
        assertNull(viewModel.uiState.value.pendingNavigation)
    }

    @Test
    fun test09_networkDisconnectionDuringConversation() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ ->
                AssistantRepositoryResult.Error("No se pudo conectar con Royal Agent. Revisa tu conexión.")
            },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.setPreferredLanguage("es")
        // When asking about security status and network fails, fallback provides truthful local status
        viewModel.processUserInput("Oye, ¿cómo está mi protección?")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(VoiceAgentState.ERROR, state.state)
        // Truthful fallback was generated using local factual status
        assertTrue(state.agentReply.contains("activo y protegiendo"))
    }

    @Test
    fun test10_rapidConsecutiveVoiceRequests() = testScope.runTest {
        var processedCount = 0
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { message, _ ->
                processedCount++
                AssistantRepositoryResult.Success("Respuesta a: $message")
            },
            statusProvider = { fakeSecurityStatus }
        )

        // Send two requests rapidly
        viewModel.processUserInput("Primera consulta rápida")
        viewModel.processUserInput("Segunda consulta rápida")
        advanceUntilIdle()

        // Latest query should win
        assertEquals("Segunda consulta rápida", viewModel.uiState.value.userTranscription)
        assertEquals("Respuesta a: Segunda consulta rápida", viewModel.uiState.value.agentReply)
    }

    @Test
    fun test11_appBackgroundAndForegroundTransitions() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ -> AssistantRepositoryResult.Success("Respuesta") },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.processUserInput("Consulta previa a pausar")
        viewModel.onPauseSession()

        assertEquals(VoiceAgentState.IDLE, viewModel.uiState.value.state)
    }

    @Test
    fun test12_conversationMemoryReset() = testScope.runTest {
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ -> AssistantRepositoryResult.Success("Respuesta inicial") },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.processUserInput("Recuerda que mi mascota se llama Luna")
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.sessionTurnsCount)

        viewModel.clearSessionMemory()
        assertEquals(0, viewModel.uiState.value.sessionTurnsCount)
        assertEquals("", viewModel.uiState.value.userTranscription)
        assertEquals("", viewModel.uiState.value.agentReply)
        assertTrue(viewModel.uiState.value.statusText.contains("reiniciada") || viewModel.uiState.value.statusText.contains("reset"))
    }

    @Test
    fun test13_noDuplicateResponsesOrOverlappingAudio() = testScope.runTest {
        var speakCount = 0
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { _, _ ->
                speakCount++
                AssistantRepositoryResult.Success("Respuesta única")
            },
            statusProvider = { fakeSecurityStatus }
        )

        viewModel.processUserInput("Consulta única")
        advanceUntilIdle()

        assertEquals(1, speakCount)
        assertEquals("Respuesta única", viewModel.uiState.value.agentReply)
        assertEquals(1, viewModel.uiState.value.sessionTurnsCount)
    }

    @Test
    fun test14_noFabricatedSecurityResults() = testScope.runTest {
        // Disarmed state with 0 screened calls and disconnected VPN
        val disarmedStatus = RealSystemSecurityStatus(
            isSystemArmed = false,
            vpnStateDescription = "Desconectado",
            isVpnConnected = false,
            voiceCallsScreened = 0,
            voiceThreatsBlocked = 0,
            emergencyContactsCount = 0,
            userName = null
        )

        var contextPassedToAi: String? = null
        val viewModel = ConversationalVoiceAgentViewModel(
            sender = { message, _ ->
                contextPassedToAi = message
                AssistantRepositoryResult.Success("Tu escudo está desarmado y el VPN desconectado.")
            },
            statusProvider = { disarmedStatus }
        )

        viewModel.processUserInput("¿Cómo anda mi seguridad?")
        advanceUntilIdle()

        assertNotNull(contextPassedToAi)
        // Must contain truthful disarmed status
        assertTrue(contextPassedToAi!!.contains("DESARMADO"))
        assertTrue(contextPassedToAi!!.contains("Desconectado"))
        // Must contain critical rule never to invent results
        assertTrue(contextPassedToAi!!.contains("REGLA CRÍTICA"))
        assertTrue(contextPassedToAi!!.contains("NUNCA inventes o simules resultados"))
    }
}
