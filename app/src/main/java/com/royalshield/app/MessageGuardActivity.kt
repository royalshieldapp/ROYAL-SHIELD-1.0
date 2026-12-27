package com.royalshield.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.royalshield.app.services.MessageGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Standalone share target. Never forwards intents or opens the supplied links. */
class MessageGuardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val shared = if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            try {
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
            } catch (_: RuntimeException) { "" }
        } else ""
        intent = Intent()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFECC974), background = Color(0xFF090909)
            )) {
                Surface(Modifier.fillMaxSize()) {
                    LocalReview(shared) { finish() }
                }
            }
        }
    }
}

@Composable
private fun LocalReview(initial: String, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initial.take(MessageGuard.LIMIT + 1)) }
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<MessageGuard.Report?>(null) }
    val gold = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("ROYAL SHIELD", color = gold, style = MaterialTheme.typography.labelLarge)
        Text("Revisar mensaje", style = MaterialTheme.typography.headlineMedium)
        Text("Análisis local sin abrir enlaces. Puedes incluir From: y Reply-To: o De: y Responder a: en líneas separadas. Omite datos privados.")
        val tooLong = text.length > MessageGuard.LIMIT
        OutlinedTextField(
            value = text, onValueChange = {
                text = it.take(MessageGuard.LIMIT + 1)
                report = null
            },
            enabled = !busy, isError = tooLong,
            label = { Text("Correo, SMS o enlace") },
            minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth()
        )
        if (tooLong) Text("Texto recortado. Pega un fragmento de hasta 24 000 caracteres para analizarlo.", color = MaterialTheme.colorScheme.error)
        Button(
            enabled = !busy && !tooLong && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val input = text
                busy = true
                scope.launch {
                    try {
                        report = withContext(Dispatchers.Default) { MessageGuard.review(input) }
                    } finally { busy = false }
                }
            }
        ) { Text(if (busy) "Revisando…" else "Analizar en este dispositivo") }
        report?.let { result ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val high = result.level == MessageGuard.Level.HIGH
                    Text(when (result.level) {
                        MessageGuard.Level.HIGH -> "Riesgo alto"
                        MessageGuard.Level.REVIEW -> "Requiere revisión"
                        else -> "Sin señales claras"
                    }, color = if (high) MaterialTheme.colorScheme.error else gold,
                        style = MaterialTheme.typography.titleLarge)
                    result.reasons.forEach { Text("• " + it) }
                    Text("El texto por sí solo no confirma quién lo envió. Verifica la solicitud desde la app oficial y evita compartir códigos.")
                }
            }
        }
        TextButton(enabled = !busy, onClick = { text = ""; report = null }) { Text("Limpiar") }
        TextButton(onClick = close) { Text("Cerrar") }
    }
}
