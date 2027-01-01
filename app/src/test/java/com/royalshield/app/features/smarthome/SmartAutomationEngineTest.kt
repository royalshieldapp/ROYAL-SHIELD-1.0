package com.royalshield.app.features.smarthome

import com.royalshield.app.features.smarthome.domain.AutomationTemplateCatalog
import com.royalshield.app.features.smarthome.domain.OrbAutomationParser
import com.royalshield.app.features.smarthome.domain.OrbIntentKind
import com.royalshield.app.features.smarthome.domain.SurveillanceMode
import com.royalshield.app.features.smarthome.domain.TemplateCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAutomationEngineTest {
    @Test
    fun templateCatalogContainsAtLeastThirtyConfigurableTemplates() {
        assertTrue(AutomationTemplateCatalog.all.size >= 30)
        assertTrue(AutomationTemplateCatalog.all.all { it.requirements.isNotEmpty() })
        assertTrue(AutomationTemplateCatalog.byCategory(TemplateCategory.SECURITY).isNotEmpty())
        assertTrue(AutomationTemplateCatalog.byCategory(TemplateCategory.BUSINESS).isNotEmpty())
        assertTrue(AutomationTemplateCatalog.byCategory(TemplateCategory.ENERGY).isNotEmpty())
    }

    @Test
    fun allSixSurveillanceModesAreDefined() {
        val titles = SurveillanceMode.entries.map { it.title }
        assertEquals(
            listOf("Home", "Away", "Night", "Vacation", "Business", "Custom"),
            titles
        )
    }

    @Test
    fun orbParserConvertsSpanishAndEnglishRequestsSafely() {
        val leave = OrbAutomationParser.parse("Activa la vigilancia cuando salga de casa.")
        assertEquals(OrbIntentKind.CREATE_RULE_PREVIEW, leave.kind)
        assertTrue(leave.requiresUserConfirmation)

        val cameras = OrbAutomationParser.parse("Muéstrame las cámaras disponibles.")
        assertEquals(OrbIntentKind.SHOW_CAMERAS, cameras.kind)

        val history = OrbAutomationParser.parse("¿Qué sucedió anoche en mi casa?")
        assertEquals(OrbIntentKind.QUERY_EVENTS, history.kind)

        val sensitive = OrbAutomationParser.parse("Desactiva la alarma y abre cerradura")
        assertEquals(OrbIntentKind.CREATE_RULE_PREVIEW, sensitive.kind)
        assertTrue(sensitive.requiresEnhancedAuth)
        assertTrue(sensitive.requiresUserConfirmation)
    }
}
