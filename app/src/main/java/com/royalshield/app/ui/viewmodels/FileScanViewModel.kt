package com.royalshield.app.ui.viewmodels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.royalshield.app.VirusTotalRepository
import com.royalshield.app.util.FileHashCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class ScanState {
    object Idle : ScanState()
    object Scanning : ScanState()
    data class ThreatDetected(val message: String, val maliciousCount: Int = 0, val suspiciousCount: Int = 0) : ScanState()
    data class Clean(val message: String, val enginesChecked: Int = 0) : ScanState()
    data class NotFound(val message: String) : ScanState()
    data class Unavailable(val title: String, val message: String) : ScanState()
    data class Error(val error: String) : ScanState()

    // Backwards-compatibility helper
    data class Result(val isThreat: Boolean, val message: String) : ScanState()
}

class FileScanViewModel(
    private val repository: VirusTotalRepository = VirusTotalRepository()
) : ViewModel() {

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    fun mapResultToState(hash: String, result: com.royalshield.app.ScanResult): ScanState {
        val truncatedHash = if (hash.length > 24) "${hash.take(24)}..." else hash
        return when (result.status) {
            com.royalshield.app.FileScanStatus.MALICIOUS,
            com.royalshield.app.FileScanStatus.SUSPICIOUS -> {
                ScanState.ThreatDetected(
                    message = "Threat Detected\n\n${result.message}\nSHA-256: $truncatedHash",
                    maliciousCount = result.malicious,
                    suspiciousCount = result.suspicious
                )
            }
            com.royalshield.app.FileScanStatus.CLEAN -> {
                val totalEngines = result.malicious + result.suspicious + result.harmless + result.undetected
                ScanState.Clean(
                    message = "${result.message}\nSHA-256: $truncatedHash",
                    enginesChecked = totalEngines
                )
            }
            com.royalshield.app.FileScanStatus.NOT_FOUND -> {
                ScanState.NotFound(
                    message = "File hash not found in threat database.\n\nSHA-256: $truncatedHash\n\nNo threat intelligence record exists for this file. This does not confirm the file is clean if it is newly generated or private."
                )
            }
            com.royalshield.app.FileScanStatus.CONFIG_MISSING -> {
                ScanState.Unavailable(
                    title = "SERVICE NOT CONFIGURED",
                    message = "VirusTotal threat intelligence provider is not configured. File threat lookup cannot be performed."
                )
            }
            com.royalshield.app.FileScanStatus.RATE_LIMITED -> {
                ScanState.Unavailable(
                    title = "RATE LIMIT EXCEEDED",
                    message = "Query limit reached for threat intelligence provider. Please try again later."
                )
            }
            com.royalshield.app.FileScanStatus.SERVICE_UNAVAILABLE -> {
                ScanState.Unavailable(
                    title = "INTELLIGENCE SERVICE UNAVAILABLE",
                    message = result.message.ifBlank { "Could not reach threat intelligence service." }
                )
            }
            com.royalshield.app.FileScanStatus.ERROR -> {
                ScanState.Error(
                    error = result.message.ifBlank { "An error occurred during file scanning." }
                )
            }
        }
    }

    fun scanHash(hash: String) {
        viewModelScope.launch {
            _scanState.value = ScanState.Scanning
            try {
                val result = repository.scanFileHash(hash)
                _scanState.value = mapResultToState(hash, result)
            } catch (e: Exception) {
                _scanState.value = ScanState.Error(e.message ?: "Unknown error")
            }
        }
    }

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    fun scanFile(context: Context, uri: Uri) {
        if (_scanState.value == ScanState.Scanning) return
        val resolver = context.applicationContext.contentResolver
        _progress.value = 0f
        _scanState.value = ScanState.Scanning
        viewModelScope.launch {
            _scanState.value = timedFileReview({ _progress.value = it }) {
                try {
                    val hash = withContext(Dispatchers.IO) {
                        resolver.openInputStream(uri)?.use { FileHashCalculator.calculateSha256(it) }
                    } ?: return@timedFileReview ScanState.Error("Unable to read the selected file.")
                    mapResultToState(hash, repository.scanFileHash(hash))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    ScanState.Error("Unable to complete the file check. Please try again.")
                }
            }
        }
    }

    fun reset() {
        _scanState.value = ScanState.Idle
    }
}

// The bar represents elapsed display time. Only the repository supplies a verdict.
internal suspend fun timedFileReview(progress: (Float) -> Unit, review: suspend () -> ScanState): ScanState =
    coroutineScope {
        val result = async { review() }
        repeat(100) { tick ->
            delay(50)
            progress((tick + 1) / 100f)
        }
        result.await()
    }
