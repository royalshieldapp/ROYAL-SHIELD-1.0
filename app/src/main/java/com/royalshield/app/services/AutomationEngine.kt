package com.royalshield.app.services

import android.content.Context
import android.util.Log
import com.royalshield.app.data.db.AppDatabase
import com.royalshield.app.data.db.ActionType
import com.royalshield.app.data.db.AutomationRule
import com.royalshield.app.data.db.TriggerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object AutomationEngine {
    private const val TAG = "AutomationEngine"

    fun processEvent(context: Context, triggerType: TriggerType, params: String = "") {
        val database = AppDatabase.getDatabase(context)
        val scope = CoroutineScope(Dispatchers.IO)

        scope.launch {
            try {
                val rules = database.automationDao().getAllRules().first()
                val activeRules = rules.filter { it.isEnabled && it.triggerType == triggerType }

                activeRules.forEach { rule ->
                    Log.d(TAG, "Executing rule: ${rule.name}")
                    executeAction(context, rule)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing automation event", e)
            }
        }
    }

    private fun executeAction(context: Context, rule: AutomationRule) {
        Log.i(TAG, "Action ${rule.actionType} triggered by rule ${rule.name}")
        
        when (rule.actionType) {
            ActionType.TOGGLE_VPN -> {
                Log.w(
                    TAG,
                    "VPN automation skipped: a verified authenticated VPN profile must be requested interactively"
                )
            }
            else -> {
                // Other actions (Cameras, etc.) - implement as needed
                Log.d(TAG, "Action ${rule.actionType} not yet implemented")
            }
        }
    }
    
}
