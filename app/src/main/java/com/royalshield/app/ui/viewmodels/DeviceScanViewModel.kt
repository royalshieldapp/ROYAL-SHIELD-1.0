package com.royalshield.app.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royalshield.app.data.DeviceReport
import com.royalshield.app.data.DeviceScanRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class DeviceScanState(
    val running: Boolean = false, val checked: Int = 0, val total: Int = 0,
    val report: DeviceReport? = null, val failed: Boolean = false
)

class DeviceScanViewModel(application: Application) : AndroidViewModel(application) {
    private val current = MutableStateFlow(DeviceScanState())
    internal val state = current.asStateFlow()
    private var recorded: DeviceReport? = null

    internal fun takeSummary(report: DeviceReport): Boolean {
        if (recorded === report) return false
        recorded = report
        return true
    }

    fun scan() {
        if (current.value.running) return
        current.value = DeviceScanState(running = true)
        viewModelScope.launch {
            try {
                val report = DeviceScanRepository.scan(getApplication<Application>().packageManager) { done, total ->
                    current.value = DeviceScanState(running = true, checked = done, total = total)
                }
                current.value = DeviceScanState(report = report)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                current.value = DeviceScanState(failed = true)
            }
        }
    }
}
