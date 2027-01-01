package com.royalshield.app

import com.royalshield.app.ui.theme.RoyalText
import java.util.concurrent.atomic.AtomicInteger
import java.util.Date

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import com.royalshield.app.ui.components.RoyalIcon as Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.royalshield.app.ui.navigation.RoyalShieldNavGraph
import com.royalshield.app.ui.components.RoyalShieldBottomBar
import com.royalshield.app.ui.theme.*
import com.royalshield.app.managers.BillingManager
import com.royalshield.app.managers.PreferencesManager
import com.royalshield.app.ui.screens.PremiumEliteScreen
import com.royalshield.app.ui.screens.RegistrationScreen
import com.royalshield.app.ui.screens.PhoneAuthScreen
import com.royalshield.app.ui.screens.SecuritySetupScreen
import com.royalshield.app.securitysetup.EncryptedSecuritySetupStore
import com.royalshield.app.services.RoyalShieldService
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import com.royalshield.app.features.smarthome.google.GoogleHomeClientManager

class MainActivity : LocalizedActivity() {

    // State to hold the current theme style AND dark mode
    private val _themeStyle = mutableStateOf("Gold")
    private val _isDarkMode = mutableStateOf(true)

    // Listener for SharedPreferences changes
    private val preferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PreferencesManager.KEY_THEME_STYLE) {
            _themeStyle.value = PreferencesManager.getThemeStyle()
        }
        if (key == "key_dark_mode_enabled") { // Hardcoded key check matching PreferencesManager
            _isDarkMode.value = PreferencesManager.isDarkModeEnabled()
        }
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PreferencesManager.init(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            GoogleHomeClientManager.registerPermissionCaller(this)
        }

        // Initialize state with current preference
        _themeStyle.value = PreferencesManager.getThemeStyle()
        _isDarkMode.value = PreferencesManager.isDarkModeEnabled()

        // Register listener
        PreferencesManager.registerListener(preferenceListener)

        checkNotificationPermission()

        enableEdgeToEdge()
        setContent {
            // Pass the state value to the theme
            Royal_shieldTheme(
                style = _themeStyle.value,
                darkTheme = _isDarkMode.value
            ) {
                AppMainFlow()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        PreferencesManager.unregisterListener(preferenceListener)
    }
}

enum class AppState {
    SPLASH, PREMIUM_PROMO, REGISTRATION, PHONE_AUTH, SECURITY_SETUP, MAIN
}

@Composable
fun AppMainFlow() {
    val context = LocalContext.current
    val securitySetupStore = remember(context) { EncryptedSecuritySetupStore(context) }

    fun postAuthState(): AppState {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return AppState.REGISTRATION
        return if (securitySetupStore.needsSetup(uid)) AppState.SECURITY_SETUP else AppState.MAIN
    }

    var currentState by rememberSaveable { mutableStateOf(AppState.SPLASH) }

    DisposableEffect(Unit) {
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            if (!com.royalshield.app.subscription.EntitlementStore.DEV_SUPERPOWERS &&
                firebaseAuth.currentUser == null &&
                currentState != AppState.SPLASH &&
                currentState != AppState.REGISTRATION &&
                currentState != AppState.PHONE_AUTH
            ) {
                currentState = AppState.REGISTRATION
            }
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    // Initialize BillingManager
    val billingManager = remember { BillingManager(context) }

    // Initialize New Subscription System
    LaunchedEffect(Unit) {
        billingManager.initialize()
    }

    // Simplified transition to avoid emulator rendering issues with expensive animations
    Crossfade(targetState = currentState, label = "AppFlow") { state ->
        when (state) {
            AppState.SPLASH -> SplashScreen {
                currentState = if (com.royalshield.app.subscription.EntitlementStore.DEV_SUPERPOWERS) AppState.MAIN else AppState.REGISTRATION
            }
            AppState.PREMIUM_PROMO -> PremiumEliteScreen(
                billingManager = billingManager,
                onContinue = { currentState = AppState.MAIN },
                onPurchaseSuccess = {
                    currentState = AppState.MAIN
                }
            )
            AppState.REGISTRATION -> RegistrationScreen(
                onRegistrationSuccess = { currentState = AppState.PREMIUM_PROMO },
                onNavigateToPhoneAuth = { currentState = AppState.PHONE_AUTH }
            )
            AppState.PHONE_AUTH -> PhoneAuthScreen(
                onBack = { currentState = AppState.REGISTRATION },
                onAuthSuccess = { currentState = AppState.PREMIUM_PROMO }
            )
            AppState.SECURITY_SETUP -> {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid == null) {
                    LaunchedEffect(Unit) { currentState = AppState.REGISTRATION }
                } else {
                    SecuritySetupScreen(
                        uid = uid,
                        store = securitySetupStore,
                        onComplete = { currentState = AppState.MAIN },
                    )
                }
            }
            AppState.MAIN -> RoyalShieldApp(
                billingManager = billingManager,
                onSignedOut = { currentState = AppState.REGISTRATION }
            )
        }
    }
}

private val SplashMatrixPalette = listOf(
    Color(0xFFFF3B45),
    Color(0xFF34E572),
    Color(0xFF3989FF)
)

@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) <= 0f
    }
    com.royalshield.app.ui.components.RoyalSplash(
        crestId = R.drawable.royal_crest,
        titleId = R.drawable.royal_name,
        reduceMotion = reduceMotion,
        onFinished = onTimeout,
    )
}

@Composable
private fun SplashScreenPrevious(onTimeout: () -> Unit) {
    val messages = listOf(
        "INITIALIZING PROTECTION...",
        "SCANNING THREAT SURFACE...",
        "VERIFYING ENCRYPTION...",
        "FIREWALL LOCKED...",
        "SYSTEM FULLY PROTECTED"
    )
    var messageIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (messageIndex < messages.lastIndex) {
            delay(900)
            messageIndex++
        }
        delay(1200)
        onTimeout()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "royal_splash")
    val heartbeatProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "heartbeat_progress"
    )
    val logoScale by animateFloatAsState(
        targetValue = when {
            heartbeatProgress in 0.34f..0.40f -> 1.18f
            heartbeatProgress in 0.47f..0.55f -> 1.28f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "heartbeat_logo_scale"
    )

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(420.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            RoyalGold.copy(alpha = 0.22f),
                            RoyalGold.copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = R.drawable.royal_crest),
                contentDescription = "Royal Shield Logo",
                modifier = Modifier
                    .size(200.dp)
                    .graphicsLayer {
                        scaleX = logoScale
                        scaleY = logoScale
                    }
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "ROYAL SHIELD",
                color = RoyalGold,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                messages[messageIndex],
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 32.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Spacer(
                modifier = Modifier
                    .width(260.dp)
                    .height(54.dp)
                    .drawWithCache {
                        val baseline = size.height * 0.55f
                        val trace = Path().apply {
                            moveTo(0f, baseline)
                            lineTo(size.width * 0.28f, baseline)
                            lineTo(size.width * 0.34f, size.height * 0.25f)
                            lineTo(size.width * 0.39f, size.height * 0.82f)
                            lineTo(size.width * 0.45f, size.height * 0.16f)
                            lineTo(size.width * 0.52f, baseline)
                            lineTo(size.width, baseline)
                        }
                        val traceMeasure = PathMeasure().apply { setPath(trace, forceClosed = false) }
                        val outerGlowBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                RoyalGold.copy(alpha = 0.22f),
                                Color(0xFFFFD54F).copy(alpha = 0.30f),
                                RoyalGold.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                        val midGlowBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                RoyalGold.copy(alpha = 0.50f),
                                Color(0xFFFFE082).copy(alpha = 0.60f),
                                RoyalGold.copy(alpha = 0.50f),
                                Color.Transparent
                            )
                        )
                        val coreBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                RoyalGold.copy(alpha = 0.90f),
                                Color(0xFFFFF3C4),
                                RoyalGold.copy(alpha = 0.90f),
                                Color.Transparent
                            )
                        )
                        val cap = androidx.compose.ui.graphics.StrokeCap.Round
                        val join = androidx.compose.ui.graphics.StrokeJoin.Round
                        val outerGlowStyle = Stroke(width = 14.dp.toPx(), cap = cap, join = join)
                        val midGlowStyle = Stroke(width = 7.dp.toPx(), cap = cap, join = join)
                        val coreStyle = Stroke(width = 2.6.dp.toPx(), cap = cap, join = join)
                        val pulseOuterRadius = 16.dp.toPx()
                        val pulseCoreRadius = 3.5.dp.toPx()

                        onDrawBehind {
                            drawPath(trace, brush = outerGlowBrush, style = outerGlowStyle)
                            drawPath(trace, brush = midGlowBrush, style = midGlowStyle)
                            drawPath(trace, brush = coreBrush, style = coreStyle)
                            if (traceMeasure.length > 0f) {
                                val pos = traceMeasure.getPosition(traceMeasure.length * heartbeatProgress)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFFFF3C4).copy(alpha = 0.95f),
                                            RoyalGold.copy(alpha = 0.50f),
                                            RoyalGold.copy(alpha = 0.14f),
                                            Color.Transparent
                                        ),
                                        center = pos,
                                        radius = pulseOuterRadius
                                    ),
                                    radius = pulseOuterRadius,
                                    center = pos
                                )
                                drawCircle(
                                    color = Color(0xFFFFF8E1),
                                    radius = pulseCoreRadius,
                                    center = pos
                                )
                            }
                        }
                    }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = RoyalGold,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "24/7",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    fontFamily = RoyalText
                )
            }
        }
    }
}

@Composable
fun SplashScreenLegacy(onTimeout: () -> Unit) {
    // Animation states
    var showFirstMessage by remember { mutableStateOf(false) }
    var showSecondMessage by remember { mutableStateOf(false) }

    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val backgroundColor = MaterialTheme.colorScheme.background
    val primaryTextColor = if (isLight) Color.Black else Color.White
    val secondaryTextColor = if (isLight) Color.DarkGray else Color.White.copy(alpha = 0.9f)

    LaunchedEffect(Unit) {
        delay(800) // Wait before showing first message
        showFirstMessage = true
        delay(600) // Wait before showing second message
        showSecondMessage = true
        delay(1600) // Wait before transitioning
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        // Main Logo Content
        Column(horizontalAlignment = Alignment.CenterHorizontally) {

            // Adjust logotint if needed or assume logo works on both
            // If logo is white-only, valid tinting might be needed for light mode
            // For now, assuming the drawable resource is compatible or needs tint
            val logoTint = if (isLight) RoyalGold else Color.Unspecified

            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = R.drawable.royal_shield_logo),
                contentDescription = "Royal Shield Logo",
                modifier = Modifier.size(180.dp),
                colorFilter = if (isLight) androidx.compose.ui.graphics.ColorFilter.tint(RoyalGold) else null
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "ROYAL SHIELD",
                color = primaryTextColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp
            )
            Spacer(modifier = Modifier.height(24.dp))

            // Animated Tagline Messages
            AnimatedVisibility(
                visible = showFirstMessage,
                enter = fadeIn(animationSpec = tween(600)) + slideInVertically(
                    initialOffsetY = { 20 },
                    animationSpec = tween(600)
                )
            ) {
                Text(
                    "Cybersecurity at Your Fingertips",
                    color = RoyalGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(horizontal = 32.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedVisibility(
                visible = showSecondMessage,
                enter = fadeIn(animationSpec = tween(600)) + slideInVertically(
                    initialOffsetY = { 20 },
                    animationSpec = tween(600)
                )
            ) {
                Text(
                    "ðŸ”’ Secure Your Digital Life",
                    color = secondaryTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(horizontal = 32.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // Bottom Elements
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 24/7 Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = RoyalGold,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "24/7",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    fontFamily = RoyalText
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Version
            Text(
                "Version 1.0",
                color = Color.Gray,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun RoyalShieldApp(
    billingManager: com.royalshield.app.managers.BillingManager,
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val hasPremiumAccess by billingManager.hasPremiumAccess.collectAsState()
    val showAds = !hasPremiumAccess

    // Service activation (Safe Mode) - Enabled
    // Service activation (Safe Mode) - Enabled
    /*
    LaunchedEffect(Unit) {
        try {
            val serviceIntent = Intent(context, RoyalShieldService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            android.util.Log.e("RoyalShield", "Could not start service: ${e.message}")
        }
    }
    */

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { RoyalShieldBottomBar(navController, showAds = showAds) }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            RoyalShieldNavGraph(
                navController = navController,
                billingManager = billingManager,
                showAds = showAds,
                onTriggerSOS = {
                    if (SosManager.emergencyNumbers(context).isEmpty()) {
                        navController.navigate("contacts") { launchSingleTop = true }
                    } else {
                        SosManager.triggerSos(context)
                    }
                },
                onSignedOut = onSignedOut
            )
        }
    }
}
