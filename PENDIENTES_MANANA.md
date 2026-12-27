# ROYAL SHIELD — RESUMEN DE SESIÓN Y ESTADO PARA MAÑANA

**Fecha de Cierre:** 27 de Diciembre de 2026 (17:25)  
**Versión de Entrega:** **v1.5 (versionCode: 7)**  
**Google Play Billing:** **v8.0.0 (`com.android.billingclient:billing-ktx:8.0.0`)**  
**Estado General:** 🟢 **PROGRESO SINCRONIZADO EN GIT Y VERIFICADO**  

---

## 1. HITOS COMPLETADOS (26–27 DIC 2026)

1. **Navegación Real por Carreteras dentro de Royal Map (`RoyalMapInAppRoute.kt`, `RoyalMapScreen.kt`, `GlobalMapScreen.kt`):**
   - Eliminado cualquier salto externo a Google Maps (`google.navigation:` / `com.google.android.apps.maps`).
   - Integrado trazado real por calles y curvas mediante OSRM (`overview=full&geometries=geojson&steps=true`) con parser `Moshi`.
   - Añadidas instrucciones giro a giro en tiempo real, recálculo automático al desviarse > 80 m y detección ordenada de elementos en el camino (cámaras, policía, zonas seguras/de riesgo, recordatorios).
   - Corregido botón Back/Home desde el mapa en `Navigation.kt` con fallback explícito a `BottomNavItem.Home.route`.

2. **Dashboard & Agente Unificado (`DashboardScreen.kt`):**
   - Reemplazado fondo de tarjeta **Royal Map** (`app/src/main/res/drawable/card_tracking_child.webp`).
   - Reforzada animación táctil 3D al presionar las tarjetas del Dashboard (`scale = 0.93f`, `translationY = 8f`, inclinación 3D).
   - Eliminados los botones separados de asistente junto a SOS: el **Orbe** (`DashboardAgentCenter`) es el único punto de entrada del agente.

3. **Google Play Billing 8.0.0 y Planes (`BillingManager.kt`, `SubscriptionScreen.kt`):**
   - Re-conexión automática de `BillingClient` en `onBillingServiceDisconnected()` y `queryProducts()`.
   - Soporte de `oneTimePurchaseOfferDetailsList` y `offerToken` de Billing 8.0.0.
   - Añadido indicador de carga, mensaje real de Google Play y botones *Retry Google Play* / *Restore Purchases* en `SubscriptionScreen.kt`.

4. **AI Neural Hub (`AiManager.kt`, `assistant.py`):**
   - Eliminado `"model": "gpt-3.5-turbo"` hardcodeado; ampliados timeouts de `OkHttpClient` a 35s y añadido fallback automático a Gemini en backend.

5. **Diagnóstico de Smart Home & Render:**
   - **Smart Home (Google Home SDK):** El aviso *"App not verified"* proviene de la pantalla de consentimiento OAuth / Google Home Developer Console del proyecto `royalshield-fbd06`. Para pruebas locales agregar Gmail en *Test users* y registrar SHA-1 debug `5C:A7:E2:AF:63:5E:15:36:8F:B4:6E:A3:2C:D6:49:3E:3B:2F:18:DA`.
   - **Render (`server-beckend.onrender.com`):** Requiere desplegar los cambios actuales de `royal_shield_backend_unified` y promover el artefacto XGBoost en producción (en local `dev.db` sí tiene `forecast-20261112T031311Z` y 1,112 observaciones).

1. **Resolución de Conflicto de Versión en Google Play Console:**
   - Detectado error en Play Console: *"Version code 6 has already been used. Try another version code."*
   - Incrementado `versionCode` a **`7`** y `versionName` a **`"1.5"`** en `app/build.gradle.kts`.
   - Recompilado y reempaquetado el Android App Bundle (.aab) oficial.
   - Verificado con `aapt`: `package: name='com.royalshield.app' versionCode='7' versionName='1.5'`.

2. **Actualización a Google Play Billing 8.0.0 (Requisito Google Play 2026):**
   - Actualizada dependencia de `billing-ktx:6.1.0` a `billing-ktx:8.0.0` en `app/build.gradle.kts`.
   - Adaptada inicialización de `BillingClient` con `PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()` en `BillingManager.kt` y `BillingRepository.kt`.
   - Adaptado callback de consulta de productos a `QueryProductDetailsResult` y `queryProductDetailsResult.productDetailsList`.
   - Verificado que **PayPal NO es un método de pago**: en el código, PayPal está confinado exclusivamente a `PhishingDetectionService.kt` como marca protegida para detectar dominios falsos y páginas spoofing.

3. **Verificación de Compra de Prueba (PlayBilling8PurchaseTest):**
   - Creada suite unitaria `PlayBilling8PurchaseTest.kt` validando:
     - Inicialización de parámetros de compras pendientes en Play Billing 8.
     - Manejo de confirmación y subida de nivel de suscripción (ej. `SubscriptionTier.GOLD`) con verificación de firma y token de compra.
     - Rechazo estricto ante licencias o firmas alteradas.
     - Aislamiento completo de PayPal (sin pasarelas, SDKs ni intents de pago externos).
   - Resultado: Todos los tests pasaron (`BUILD SUCCESSFUL`).

4. **Rebuild Completo de Producción (versionCode 7):**
   - **`versionCode = 7`**
   - **`versionName = "1.5"`**
   - **Android App Bundle (.aab):**
     - Ruta: `app/build/outputs/bundle/release/app-release.aab` (91.36 MB)
     - Firmado con `royal_shield.jks`.
   - **Release APK (.apk):**
     - Ruta: `app/build/outputs/apk/release/app-release.apk` (122.60 MB)
     - Firmado con Esquema v2 válido (verificado con `apksigner`).
   - **Mapping ProGuard/R8:**
     - Ofuscación y reducción completa activada.

4. **Resolución de Forecast Engine y Botones Dorados:**
   - Corregido `RiskApiClient.kt` para apuntar al backend local (`http://10.0.2.2:8000/`) y soportar URL configurable por `BuildConfig.API_BASE_URL`.
   - Backend FastAPI unificado corriendo con base de datos SQLite durable (`dev.db`) con 1,112 observaciones reales y modelo XGBoost activo (`forecast-20261112T031311Z`).
   - Verificado en emulador: cabecera del mapa en vivo `ROYAL MAP PRO`, polígonos hexagonales H3 mostrados sobre Miami, y selección de zonas con 9 señales verificadas.

2. **Diseño de Botones Dorados con Iconos Descriptivos:**
   - `ForecastHorizonToggle`: botones `NOW` y `30 MIN` con wrapper dorado metálico oficial (`btn_gold_style.webp`) e iconos incrustados (`Sensors` e `QueryStats`).
   - `LiveRiskNavigationComponents`: botones de modos de transporte (`WALK`, `DRIVE`, `SCOOTER`, `BICYCLE`) y chips de horizonte temporal con wrapper dorado e iconos temáticos.
   - Pestañas `RoyalMapTabs` y acciones `ControlAction` adaptadas al estilo dorado metálico.
   - Botón de detalles en `SolutionEngineScreen` unificado a `RoyalGoldButton(style = PILL)`.

3. **Nueva Versión de Lanzamiento Compilada y Firmada:**
   - **`versionCode = 5`**
   - **`versionName = "1.4"`**
   - **Android App Bundle (.aab):**
     - Ruta: `app/build/outputs/bundle/release/app-release.aab` (91.3 MB)
     - Firmado con clave de producción `royal_shield.jks`.
   - **Release APK (.apk):**
     - Ruta: `app/build/outputs/apk/release/app-release.apk` (122.5 MB)
     - Verificado con `apksigner` (Esquema v2 válido).
   - **Mapping ProGuard/R8:**
     - Ruta: `app/build/outputs/mapping/release/mapping.txt`.

4. **Batería de Pruebas:**
   - Backend: 53 tests pasados (`100% OK`).
   - Android: Tests unitarios ejecutados y pasados (`BUILD SUCCESSFUL`).

---

## 2. PLAN DE ACCIÓN PARA MAÑANA

1. **Google Play Console:**
   - Subir `app-release.aab` a la pista de Producción / Pruebas Internas.
   - Pegar las notas de la versión 1.4.
2. **Backend en la nube:**
   - Despliegue de `royal_shield_backend_unified` con PostgreSQL + PostGIS si se requiere acceso remoto fuera del entorno local.
3. **Continuar con Casa Conectada** o cualquier módulo adicional según las indicaciones del usuario.
