package com.momentummm.app.ui.screen

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.momentummm.app.MomentumApplication
import com.momentummm.app.R
import com.momentummm.app.ui.theme.momentum
import com.momentummm.app.ui.viewmodel.DashboardViewModelFactory
import com.momentummm.app.ui.viewmodel.LifeWeeksViewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.ui.screen.auth.WelcomeScreen
import com.momentummm.app.ui.screen.auth.SignUpScreen
import com.momentummm.app.ui.screen.auth.SignInScreen
import com.momentummm.app.minimal.MinimalPhoneScreen
import kotlinx.coroutines.launch
import com.momentummm.app.data.UserPreferencesRepository
import com.momentummm.app.data.model.SubscriptionValidity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.momentummm.app.widget.LifeWeeksWidget
import com.momentummm.app.ui.screen.onboarding.EnhancedOnboardingScreen
import com.momentummm.app.data.account.AccountAccess
import com.momentummm.app.ui.screen.tutorial.AppTutorialScreen
import com.momentummm.app.data.appwrite.models.AppwriteUserSettings
import com.momentummm.app.ui.settings.NotificationSettingsScreen
import com.momentummm.app.ui.screen.settings.HelpScreen
import com.momentummm.app.ui.screen.settings.WidgetSetupScreen
import com.momentummm.app.ui.viewmodel.OnboardingViewModel
import com.momentummm.app.ui.viewmodel.OnboardingViewModelFactory
import com.momentummm.app.security.AppLockManager
import com.momentummm.app.security.BiometricPromptManager
import com.momentummm.app.ui.password.LockScreen
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.Groups
import javax.inject.Inject
import dagger.hilt.android.AndroidEntryPoint
import com.momentummm.app.ui.screen.method.methodGraph

import androidx.compose.runtime.saveable.rememberSaveable

sealed class Screen(val route: String, val icon: ImageVector, val titleRes: Int) {
    object Today : Screen("today", Icons.Filled.Home, R.string.nav_today)
    object MyLife : Screen("my_life", Icons.Filled.Person, R.string.nav_my_life)
    object Analytics : Screen("analytics", Icons.Filled.Analytics, R.string.nav_analytics)
    object Focus : Screen("focus", Icons.Filled.Psychology, R.string.nav_focus)
    object Community : Screen("community", Icons.Filled.Groups, R.string.nav_community)
    object Settings : Screen("settings", Icons.Filled.Settings, R.string.nav_settings)
    object MinimalPhone : Screen("minimal_phone", Icons.Filled.PhoneAndroid, R.string.nav_minimal_phone)
    object Subscription : Screen("subscription", Icons.Filled.Star, R.string.nav_subscription)
}

enum class AuthState {
    Loading,
    NotAuthenticated,
    Authenticated
}

enum class AuthScreen {
    Welcome,
    SignUp,
    SignIn
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentumApp() {
    val context = LocalContext.current
    val application = context.applicationContext as MomentumApplication
    val coroutineScope = rememberCoroutineScope()

    // Authentication state - usar rememberSaveable para sobrevivir process death
    val isLoggedIn by application.appwriteService.isLoggedIn.collectAsStateWithLifecycle()
    val isAuthReady by application.appwriteService.isAuthReady.collectAsStateWithLifecycle()
    
    // Guardar el estado de autenticación para sobrevivir a la muerte del proceso
    var authStateOrdinal by rememberSaveable { mutableStateOf(AuthState.Loading.ordinal) }
    // Proteger contra IndexOutOfBoundsException si el enum cambia entre versiones
    val authState = AuthState.entries.getOrNull(authStateOrdinal) ?: AuthState.Loading
    
    var cachedSettings by remember { mutableStateOf<AppwriteUserSettings?>(null) }
    val onboardingCompleted by UserPreferencesRepository
        .isOnboardingCompletedFlow(context)
        .collectAsStateWithLifecycle(initialValue = false)

    // La cuenta es opcional. Si el servidor de cuentas no atiende (por ejemplo,
    // proyecto de Appwrite en solo lectura), la bienvenida solo llevaría a un
    // error: se entra directamente sin cuenta.
    val serverState by application.appwriteService.serverState.collectAsStateWithLifecycle()
    val localMode by application.localModeStore.localMode.collectAsStateWithLifecycle()
    LaunchedEffect(isAuthReady, isLoggedIn, serverState) {
        if (isAuthReady && AccountAccess.shouldAutoEnterLocal(serverState, isLoggedIn)) {
            application.localModeStore.setLocalMode(true)
        }
    }

    LaunchedEffect(isAuthReady, isLoggedIn, localMode) {
        authStateOrdinal = if (!isAuthReady) {
            AuthState.Loading.ordinal
        } else if (AccountAccess.entersApp(isLoggedIn, localMode)) {
            AuthState.Authenticated.ordinal
        } else {
            AuthState.NotAuthenticated.ordinal
        }
    }

    when (authState) {
        AuthState.Loading -> {
            LoadingScreen()
        }
        AuthState.NotAuthenticated -> {
            AuthenticationFlow(
                application = application,
                onAuthSuccess = { authStateOrdinal = AuthState.Authenticated.ordinal }
            )
        }
        AuthState.Authenticated -> {
            // Sync settings for authenticated users
            LaunchedEffect(Unit) {
                val currentUser = application.appwriteService.currentUser.value
                currentUser?.let { user ->
                    val appwriteSettingsFlow = application.appwriteUserRepository.getUserSettings(user.id)
                    val localSettingsFlow = application.userRepository.getUserSettings()

                    kotlinx.coroutines.flow.combine(appwriteSettingsFlow, localSettingsFlow) { appwrite, local ->
                        appwrite to local
                    }.collect { (appwrite, local) ->
                        cachedSettings = appwrite
                        val appwriteCompleted = appwrite?.isOnboardingCompleted ?: false
                        val localCompleted = local?.isOnboardingCompleted ?: false

                        if (appwriteCompleted != localCompleted) {
                            if (appwriteCompleted) {
                                application.userRepository.completeOnboarding()
                            } else if (localCompleted) {
                                application.appwriteUserRepository.completeOnboarding(user.id)
                            }
                        }

                        if (appwriteCompleted || localCompleted) {
                            UserPreferencesRepository.setOnboardingCompleted(context, true)
                        }

                        val dobIso = appwrite?.birthDate
                        if (!dobIso.isNullOrBlank()) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                UserPreferencesRepository.setDobIso(context, dobIso)
                            }
                        }
                    }
                }
            }

            // Verificar si el tutorial debe mostrarse después del onboarding
            val localSettings by application.userRepository.getUserSettings().collectAsStateWithLifecycle(initialValue = null)
            // CRITICAL FIX: Cambiar default de true a false
            // Antes, durante la carga (null), asumía tutorial visto = saltaba para nuevos usuarios
            val hasSeenTutorial = localSettings?.hasSeenTutorial ?: false
            
            val startDestination = when {
                !onboardingCompleted -> "onboarding"
                !hasSeenTutorial -> "tutorial_flow"
                else -> "home"
            }
            
            androidx.compose.runtime.key(startDestination) {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = startDestination
                ) {
                    composable("onboarding") {
                        val onboardingViewModel: OnboardingViewModel = viewModel(
                            factory = OnboardingViewModelFactory(context, application.userRepository)
                        )
                        EnhancedOnboardingScreen(
                            viewModel = onboardingViewModel,
                            onCompleted = {
                                // Después del onboarding, ir al tutorial
                                navController.navigate("tutorial_flow") {
                                    popUpTo("onboarding") { inclusive = true }
                                }
                            }
                        )
                    }
                    composable("tutorial_flow") {
                        AppTutorialScreen(
                            existingDobIso = cachedSettings?.birthDate,
                            initialLivedColor = cachedSettings?.livedWeeksColor,
                            initialFutureColor = cachedSettings?.futureWeeksColor,
                            onBirthDateSelected = { birthDate ->
                                // La persistencia LOCAL va primero y SIN condiciones. Antes esto
                                // empezaba con `?: return@AppTutorialScreen` sobre la sesión de
                                // Appwrite, así que un usuario invitado o sin red completaba el
                                // tutorial y su fecha se descartaba en silencio, dejando «Mi Vida
                                // en Semanas» sin el único dato del que depende.
                                val userId = application.appwriteService.currentUser.value?.id
                                val iso = birthDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                coroutineScope.launch {
                                    try {
                                        UserPreferencesRepository.setDobIso(context, iso)
                                        // Locale.ROOT: es un formato legible por máquina. Con el
                                        // locale del dispositivo, un calendario no gregoriano
                                        // (por ejemplo th-TH) interpretaría mal el año.
                                        val dateFormatter = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                                        val date = dateFormatter.parse(iso)
                                        if (date != null) {
                                            application.userRepository.setBirthDate(date)
                                        }
                                        LifeWeeksWidget.updateAllWidgets(context)
                                    } catch (e: Exception) {
                                        android.util.Log.e("TutorialFlow", "Error guardando la fecha en local", e)
                                    }
                                    // La nube es un extra: si falla o no hay sesión, lo local ya quedó guardado.
                                    if (userId != null) {
                                        try {
                                            val existing = cachedSettings ?: AppwriteUserSettings(userId = userId, birthDate = "")
                                            val updated = existing.copy(birthDate = iso)
                                            application.appwriteUserRepository.updateUserSettings(userId, updated)
                                        } catch (e: Exception) {
                                            android.util.Log.e("TutorialFlow", "Error sincronizando la fecha con Appwrite", e)
                                        }
                                    }
                                }
                            },
                            onColorPreferencesSelected = { livedColor, futureColor ->
                                val userId = application.appwriteService.currentUser.value?.id
                                coroutineScope.launch {
                                    try {
                                        UserPreferencesRepository.setWidgetColors(context, livedColor, futureColor)
                                        application.userRepository.updateColors(livedColor, futureColor, "#FFFFFF")
                                        LifeWeeksWidget.updateAllWidgets(context)
                                    } catch (e: Exception) {
                                        android.util.Log.e("TutorialFlow", "Error guardando los colores en local", e)
                                    }
                                    if (userId != null) {
                                        try {
                                            val existing = cachedSettings ?: AppwriteUserSettings(userId = userId, birthDate = cachedSettings?.birthDate ?: "")
                                            val updated = existing.copy(livedWeeksColor = livedColor, futureWeeksColor = futureColor)
                                            application.appwriteUserRepository.updateUserSettings(userId, updated)
                                        } catch (e: Exception) {
                                            android.util.Log.e("TutorialFlow", "Error sincronizando los colores con Appwrite", e)
                                        }
                                    }
                                }
                            },
                            onCompleted = {
                                coroutineScope.launch {
                                    try {
                                        application.userRepository.markTutorialAsSeen()
                                        application.userRepository.completeOnboarding()
                                        UserPreferencesRepository.setOnboardingCompleted(context, true)
                                        LifeWeeksWidget.updateAllWidgets(context)
                                    } catch (e: Exception) {
                                        android.util.Log.e("TutorialFlow", "Error completing tutorial", e)
                                    }
                                }
                                navController.navigate("home") {
                                    popUpTo("tutorial_flow") { inclusive = true }
                                }
                            }
                        )
                    }
                    composable("home") {
                        MainAppContent(
                            application = application,
                            cachedSettings = cachedSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun AuthenticationFlow(
    application: MomentumApplication,
    onAuthSuccess: () -> Unit
) {
    // Usar rememberSaveable para sobrevivir a process death
    var currentScreenOrdinal by rememberSaveable { mutableStateOf(AuthScreen.Welcome.ordinal) }
    // Proteger contra IndexOutOfBoundsException si el enum cambia entre versiones
    val currentScreen = AuthScreen.entries.getOrNull(currentScreenOrdinal) ?: AuthScreen.Welcome
    var isLoading by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    when (currentScreen) {
        AuthScreen.Welcome -> {
            WelcomeScreen(
                onSignUpClick = { currentScreenOrdinal = AuthScreen.SignUp.ordinal },
                onSignInClick = { currentScreenOrdinal = AuthScreen.SignIn.ordinal },
                onUseWithoutAccount = { application.localModeStore.setLocalMode(true) }
            )
        }
        AuthScreen.SignUp -> {
            SignUpScreen(
                onSignUp = { name, email, password ->
                    isLoading = true
                    errorMessage = null
                    coroutineScope.launch {
                        try {
                            val result = application.appwriteService.createAccount(email, password, name)
                            if (result.isSuccess) {
                                onAuthSuccess()
                            } else {
                                errorMessage = com.momentummm.app.util.ErrorHandler.getErrorMessage(
                                    result.exceptionOrNull() ?: Exception("Error desconocido"),
                                    context
                                )
                            }
                        } catch (e: Exception) {
                            errorMessage = com.momentummm.app.util.ErrorHandler.getErrorMessage(e, context)
                        } finally {
                            isLoading = false
                        }
                    }
                },
                onBackToWelcome = {
                    currentScreenOrdinal = AuthScreen.Welcome.ordinal
                    errorMessage = null
                },
                isLoading = isLoading,
                errorMessage = errorMessage
            )
        }
        AuthScreen.SignIn -> {
            SignInScreen(
                onSignIn = { email, password ->
                    isLoading = true
                    errorMessage = null
                    coroutineScope.launch {
                        try {
                            val result = application.appwriteService.login(email, password)
                            if (result.isSuccess) {
                                onAuthSuccess()
                            } else {
                                errorMessage = com.momentummm.app.util.ErrorHandler.getErrorMessage(
                                    result.exceptionOrNull() ?: Exception("Error desconocido"),
                                    context
                                )
                            }
                        } catch (e: Exception) {
                            errorMessage = com.momentummm.app.util.ErrorHandler.getErrorMessage(e, context)
                        } finally {
                            isLoading = false
                        }
                    }
                },
                onBackToWelcome = {
                    currentScreenOrdinal = AuthScreen.Welcome.ordinal
                    errorMessage = null
                },
                isLoading = isLoading,
                errorMessage = errorMessage
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MainAppContent(
    application: MomentumApplication,
    cachedSettings: AppwriteUserSettings?
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val minimalPhoneManager = application.minimalPhoneManager
    val isMinimalModeEnabled by minimalPhoneManager.isMinimalModeEnabled.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    // Sistema de bloqueo
    val appLockManager = application.appLockManager
    val biometricPromptManager = application.biometricPromptManager
    val shouldShowLockScreen by appLockManager.shouldShowLockScreen.collectAsStateWithLifecycle()

    // Suscripción guardada en Appwrite. Antes nada la leía al entrar con
    // sesión, así que un premium o una prueba guardados en el servidor no se
    // aplicaban hasta pulsar «Probar gratis». Las pantallas leen
    // isPremiumState.value dentro de su destino para redibujarse cuando llega.
    val currentUser by application.appwriteService.currentUser.collectAsStateWithLifecycle()
    LaunchedEffect(currentUser?.id) {
        currentUser?.id?.let { userId ->
            runCatching { application.subscriptionRepository.getUserSubscription(userId) }
                .onFailure { android.util.Log.w("Subscription", "No se pudo cargar la suscripción", it) }
        }
    }
    val subscriptionState = application.subscriptionRepository.userSubscription
        .collectAsStateWithLifecycle(initialValue = null)
    val isPremiumState = remember {
        derivedStateOf { SubscriptionValidity.isPremium(subscriptionState.value, LocalDate.now()) }
    }

    // Box para manejar la pantalla de bloqueo sobre todo lo demás
    Box(modifier = Modifier.fillMaxSize()) {
        // Contenido principal de la app
        if (isMinimalModeEnabled) {
            MinimalPhoneScreen(
                minimalPhoneManager = minimalPhoneManager,
                onSettingsClick = {
                    coroutineScope.launch {
                        minimalPhoneManager.disableMinimalMode()
                    }
                    navController.navigate(Screen.Settings.route)
                },
                onExitMinimalMode = {
                    coroutineScope.launch {
                        minimalPhoneManager.disableMinimalMode()
                    }
                }
            )
        } else {
            val screens = listOf(
                Screen.Today,
                Screen.Analytics,
                Screen.Community,
                Screen.Focus,
                Screen.MinimalPhone,
                Screen.Settings
            )

            Scaffold(
            containerColor = MaterialTheme.momentum.canvas,
            bottomBar = {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                val navItems = screens.map { screen ->
                    com.momentummm.app.ui.system.MomentumNavItem(
                        route = screen.route,
                        icon = screen.icon,
                        label = stringResource(screen.titleRes),
                    )
                }
                val selectedRoute = screens.firstOrNull { screen ->
                    currentDestination?.hierarchy?.any { it.route == screen.route } == true
                }?.route

                com.momentummm.app.ui.system.MomentumNavBar(
                    items = navItems,
                    selectedRoute = selectedRoute,
                    onSelect = { item ->
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Screen.Today.route,
                // El Scaffold raíz ya aplica innerPadding (status bar arriba, barra de
                // navegación + bottom bar abajo). consumeWindowInsets marca esos insets
                // como YA consumidos para que las pantallas hijas —Dashboard/Analytics con
                // statusBarsPadding, y los settings con su propio Scaffold+TopAppBar— no los
                // apliquen otra vez y desaparezca el doble hueco sobre el título.
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                composable(Screen.Today.route) {
                    val viewModel: com.momentummm.app.ui.viewmodel.DashboardViewModel = viewModel(
                        factory = DashboardViewModelFactory(
                            application.userRepository,
                            application.usageStatsRepository,
                            application.quotesRepository,
                            application.gamificationManager,
                            context
                        )
                    )
                    DashboardScreen(
                        viewModel = viewModel,
                        isPremiumUser = isPremiumState.value,
                        onUpgradeClick = {
                            navController.navigate(Screen.Subscription.route)
                        },
                        // Las monedas, el nivel y el XP llevan al detalle de
                        // gamificacion, que es donde esos datos se explican.
                        onCoinsClick = {
                            navController.navigate("gamification_settings")
                        },
                        onOpenMethod = { route ->
                            navController.navigate(route) { launchSingleTop = true }
                        }
                    )
                }
                composable(Screen.MyLife.route) {
                    val viewModel: com.momentummm.app.ui.viewmodel.LifeWeeksViewModel = viewModel(
                        factory = LifeWeeksViewModelFactory(application.userRepository, application)
                    )
                    // La fecha se pone en «Mi vida en semanas», que guarda en el
                    // teléfono. Ajustes de cuenta exigía sesión y sin cuenta solo
                    // respondía «inicia sesión».
                    LifeWeeksScreen(viewModel = viewModel, onNavigateToAccountSettings = { navController.navigate("mi_vida_en_semanas") })
                }
                composable(Screen.Analytics.route) {
                    com.momentummm.app.ui.screen.analytics.AdvancedAnalyticsScreen(
                        isPremiumUser = isPremiumState.value,
                        onUpgradeClick = {
                            navController.navigate(Screen.Subscription.route)
                        }
                    )
                }
                composable(Screen.Focus.route) {
                    com.momentummm.app.ui.screen.focus.FocusSessionScreen(
                        isPremiumUser = isPremiumState.value,
                        onUpgradeClick = {
                            navController.navigate(Screen.Subscription.route)
                        }
                    )
                }
                composable(Screen.Community.route) {
                    com.momentummm.app.ui.screen.community.CommunityScreen(
                        isPremiumUser = isPremiumState.value,
                        onUpgradeClick = {
                            navController.navigate(Screen.Subscription.route)
                        }
                    )
                }
                composable(Screen.MinimalPhone.route) {
                    MinimalPhoneScreen(
                        minimalPhoneManager = minimalPhoneManager,
                        onSettingsClick = {
                            navController.navigate(Screen.Settings.route)
                        },
                        onExitMinimalMode = {
                            coroutineScope.launch {
                                minimalPhoneManager.disableMinimalMode()
                            }
                            navController.navigate(Screen.Today.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    inclusive = false
                                }
                            }
                        }
                    )
                }
                composable(Screen.Subscription.route) {
                    com.momentummm.app.ui.screen.subscription.SubscriptionScreen(
                        // OJO: NO conectar esto a subscriptionRepository.upgradeToPremium.
                        // SubscriptionScreen.kt:153 llama a este callback al pulsar «suscribirse»
                        // SIN haber lanzado ningún cobro: BillingManager tiene un
                        // launchPurchaseFlow() real (BillingManager.kt:149) pero NINGUNA pantalla
                        // lo invoca. Conceder premium aquí sería regalar la suscripción a
                        // cualquiera que pulse el botón. Queda como bloqueo declarado: hace falta
                        // crear los productos en Play Console, lanzar el flujo real de compra y
                        // verificar la compra antes de conceder nada.
                        onSubscriptionSelected = { plan, isYearly ->
                            android.util.Log.w(
                                "Subscription",
                                "Compra solicitada (plan=$plan, anual=$isYearly) pero el flujo de " +
                                    "Google Play no está cableado; no se concede premium sin cobro verificado."
                            )
                        },
                        // La prueba gratuita sí es segura de cablear: no implica cobro.
                        // Antes era una lambda vacía, así que el botón no hacía absolutamente nada.
                        onStartTrial = {
                            val userId = application.appwriteService.currentUser.value?.id
                            coroutineScope.launch {
                                if (userId == null) {
                                    android.util.Log.w("Subscription", "Prueba gratuita sin sesión: no hay usuario al que asociarla")
                                    return@launch
                                }
                                try {
                                    val iniciada = application.subscriptionRepository.startFreeTrial(userId)
                                    android.util.Log.i("Subscription", "Prueba gratuita iniciada=$iniciada")
                                } catch (e: Exception) {
                                    android.util.Log.e("Subscription", "Error iniciando la prueba gratuita", e)
                                }
                            }
                        },
                        onBackClick = { navController.popBackStack() },
                        isTrialAvailable = application.subscriptionRepository.isTrialAvailable(),
                        remainingTrialDays = application.subscriptionRepository.getRemainingTrialDays()
                    )
                }
                composable(Screen.Settings.route) {
                    SettingsScreen(
                        onNavigateToScreen = { screen ->
                            when (screen) {
                                // Cuenta
                                "account_settings" -> navController.navigate("account_settings")
                                "help" -> navController.navigate("help")
                                "logout" -> {
                                    // Manejar logout: limpiar navegación y volver al login
                                    coroutineScope.launch {
                                        application.appwriteService.logout()
                                    }
                                }
                                "tutorial" -> navController.navigate("tutorial")
                                
                                // Seguridad y Privacidad
                                "password_setup" -> navController.navigate("password_setup")
                                "password_manage" -> navController.navigate("password_manage")
                                "password_protection" -> navController.navigate("password_protection")
                                
                                // Bienestar Digital
                                "app_limits" -> navController.navigate("app_limits")
                                "in_app_blocking" -> navController.navigate("in_app_blocking")
                                "website_blocks" -> navController.navigate("website_blocks")
                                "app_whitelist" -> navController.navigate("app_whitelist")
                                "smart_blocking" -> navController.navigate("smart_blocking")
                                
                                // Personalización y Datos
                                "language_settings" -> navController.navigate("language_settings")
                                "gamification_settings" -> navController.navigate("gamification_settings")
                                "notification_settings" -> navController.navigate("notification_settings")
                                "motivational_messages_settings" -> navController.navigate("motivational_messages_settings")
                                "motivational_messages_library" -> navController.navigate("motivational_messages_library")
                                "mi_vida_en_semanas" -> navController.navigate("mi_vida_en_semanas")
                                "theme_settings" -> navController.navigate("theme_settings")
                                "widget_setup" -> navController.navigate("widget_setup")
                                "backup_settings" -> navController.navigate("backup_settings")
                                "sync_settings" -> navController.navigate("sync_settings")
                                
                                // Información
                                "about" -> navController.navigate("about")
                                "permissions_settings" -> navController.navigate("permissions_settings")

                                // Estas dos entradas existen en SettingsScreen (líneas 422 y
                                // 468) y sus pantallas están declaradas más abajo, pero no
                                // tenían rama aquí: el toque se descartaba en silencio y las
                                // dos pantallas eran inalcanzables.
                                "protection_settings" -> navController.navigate("protection_settings")
                                "app_categories" -> navController.navigate("app_categories")

                                // Sin `else`, un destino sin cablear vuelve a fallar en
                                // silencio y nadie se entera. Que quede en el log.
                                else -> android.util.Log.w(
                                    "MomentumApp",
                                    "Ajustes pidió navegar a un destino no gestionado: $screen"
                                )
                            }
                        }
                    )
                }

                composable("theme_settings") {
                    com.momentummm.app.ui.screen.settings.ThemeSettingsScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("mi_vida_en_semanas") {
                    com.momentummm.app.ui.screen.settings.LifeWeeksSettingsScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("backup_settings") {
                    com.momentummm.app.ui.screen.settings.BackupSettingsScreen(
                        onBackClick = { navController.popBackStack() },
                        backupSyncManager = application.backupSyncManager,
                        exportManager = application.exportManager
                    )
                }

                composable("sync_settings") {
                    com.momentummm.app.ui.screen.settings.SyncSettingsScreen(
                        autoSyncManager = application.autoSyncManager,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable("tutorial") {
                    AppTutorialScreen(
                        existingDobIso = cachedSettings?.birthDate,
                        initialLivedColor = cachedSettings?.livedWeeksColor,
                        initialFutureColor = cachedSettings?.futureWeeksColor,
                        onBirthDateSelected = { birthDate ->
                            val userId = application.appwriteService.currentUser.value?.id ?: return@AppTutorialScreen
                            val iso = birthDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            coroutineScope.launch {
                                try {
                                    // Guardar en Appwrite
                                    val existing = cachedSettings ?: AppwriteUserSettings(userId = userId, birthDate = "")
                                    val updated = existing.copy(birthDate = iso)
                                    application.appwriteUserRepository.updateUserSettings(userId, updated)
                                    
                                    // Guardar en preferencias del usuario
                                    UserPreferencesRepository.setDobIso(context, iso)
                                    
                                    // Guardar en base de datos local de Room
                                    val dateFormatter = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                                    val date = dateFormatter.parse(iso)
                                    if (date != null) {
                                        application.userRepository.setBirthDate(date)
                                    }
                                    
                                    // Actualizar widgets con el nuevo método estático
                                    LifeWeeksWidget.updateAllWidgets(context)
                                } catch (e: Exception) {
                                    android.util.Log.e("Tutorial", "Error saving birth date", e)
                                }
                            }
                        },
                        onColorPreferencesSelected = { livedColor, futureColor ->
                            val userId = application.appwriteService.currentUser.value?.id ?: return@AppTutorialScreen
                            coroutineScope.launch {
                                try {
                                    // Guardar en Appwrite
                                    val existing = cachedSettings ?: AppwriteUserSettings(userId = userId, birthDate = cachedSettings?.birthDate ?: "")
                                    val updated = existing.copy(livedWeeksColor = livedColor, futureWeeksColor = futureColor)
                                    application.appwriteUserRepository.updateUserSettings(userId, updated)
                                    
                                    // Guardar en preferencias locales
                                    UserPreferencesRepository.setWidgetColors(context, livedColor, futureColor)
                                    
                                    // Guardar colores en base de datos local
                                    application.userRepository.updateColors(livedColor, futureColor, "#FFFFFF")
                                    
                                    // Actualizar widgets con el nuevo método estático
                                    LifeWeeksWidget.updateAllWidgets(context)
                                } catch (e: Exception) {
                                    android.util.Log.e("Tutorial", "Error saving colors", e)
                                }
                            }
                        },
                        onCompleted = {
                            coroutineScope.launch {
                                try {
                                    // Marcar tutorial como visto
                                    application.userRepository.markTutorialAsSeen()
                                    application.userRepository.completeOnboarding()
                                    UserPreferencesRepository.setOnboardingCompleted(context, true)
                                    
                                    // Actualizar widget final con toda la configuración
                                    LifeWeeksWidget.updateAllWidgets(context)
                                } catch (e: Exception) {
                                    android.util.Log.e("Tutorial", "Error completing tutorial", e)
                                }
                            }
                            navController.popBackStack()
                        }
                    )
                }

                composable("app_limits") {
                    com.momentummm.app.ui.screen.applimits.AppLimitsScreen(
                        onBackClick = { navController.popBackStack() },
                        onNavigateToWhitelist = { navController.navigate("app_whitelist") }
                    )
                }

                composable("in_app_blocking") {
                    com.momentummm.app.ui.inappblock.InAppBlockScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable("app_whitelist") {
                    com.momentummm.app.ui.screen.applimits.AppWhitelistScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable("website_blocks") {
                    com.momentummm.app.ui.screen.websiteblock.WebsiteBlockScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("account_settings") {
                    com.momentummm.app.ui.screen.settings.AccountSettingsScreen(
                        onBackClick = { navController.popBackStack() },
                        // "Colores del widget / Personaliza los colores de tu visualización"
                        // apuntaba a un TODO vacío. El destino ya existía: LifeWeeksSettingsScreen,
                        // que es justo donde se eligen esos colores.
                        onCustomizeColors = { navController.navigate("mi_vida_en_semanas") }
                    )
                }

                composable("language_settings") {
                    com.momentummm.app.ui.screen.settings.LanguageSettingsScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("permissions_settings") {
                    com.momentummm.app.ui.screen.settings.PermissionsSettingsScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("notification_settings") {
                    NotificationSettingsScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenMotivationalSettings = { navController.navigate("motivational_messages_settings") },
                        onOpenPermissions = { navController.navigate("permissions_settings") }
                    )
                }

                composable("gamification_settings") {
                    com.momentummm.app.ui.screen.settings.GamificationSettingsScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("about") {
                    com.momentummm.app.ui.screen.settings.AboutScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                // Ruta de Ayuda
                composable("help") {
                    HelpScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                // Ruta de configuración de Widgets
                composable("widget_setup") {
                    WidgetSetupScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                composable("password_protection") {
                    com.momentummm.app.ui.password.PasswordProtectionManageScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSetup = { navController.navigate("password_setup") }
                    )
                }

                composable("password_manage") {
                    com.momentummm.app.ui.password.PasswordProtectionManageScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToSetup = { navController.navigate("password_setup") }
                    )
                }

                composable("password_setup") {
                    com.momentummm.app.ui.password.PasswordProtectionSetupScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                // Smart Blocking (Bloqueo Inteligente)
                composable("smart_blocking") {
                    com.momentummm.app.ui.screen.settings.SmartBlockingScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                // Protection Settings (Device Admin + Day Start Hour)
                composable("protection_settings") {
                    com.momentummm.app.ui.screen.settings.ProtectionSettingsScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                // App Categories Screen
                composable("app_categories") {
                    com.momentummm.app.ui.screen.categories.AppCategoriesScreen(
                        onBackClick = { navController.popBackStack() }
                    )
                }

                // Motivational Messages Settings
                composable("motivational_messages_settings") {
                    com.momentummm.app.ui.screen.settings.MotivationalMessagesSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenLibrary = { navController.navigate("motivational_messages_library") }
                    )
                }

                // Motivational Messages Library
                composable("motivational_messages_library") {
                    com.momentummm.app.ui.screen.settings.MotivationalMessagesLibraryScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                // Tu método: las herramientas basadas en «Indistraible».
                methodGraph(navController)
            }

            // Destino pedido por una notificación tocada. Va DENTRO del
            // contenido del Scaffold, justo después del NavHost: ese contenido
            // se compone en una subcomposición durante el layout, y desde aquí
            // el grafo ya está asignado cuando el efecto se ejecuta.
            val pendingDestination by com.momentummm.app.notification.PendingNavigation
                .destination.collectAsStateWithLifecycle()
            LaunchedEffect(pendingDestination) {
                val destination = pendingDestination ?: return@LaunchedEffect
                navigateFromNotification(navController, destination)
                com.momentummm.app.notification.PendingNavigation.consume(destination)
            }
        }
        } // Cierre del else block

        // Pantalla de bloqueo superpuesta (z-index alto)
        if (shouldShowLockScreen) {
            // CRITICAL FIX: Interceptar el back gesture/button para que NO pueda bypasear el lock
            androidx.activity.compose.BackHandler(enabled = true) {
                // No hacer nada - el usuario DEBE desbloquear, no puede saltar con back
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(Float.MAX_VALUE)
            ) {
                LockScreen(
                    appLockManager = appLockManager,
                    biometricPromptManager = biometricPromptManager
                )
            }
        }
    } // Cierre del Box
}

/**
 * Lleva al usuario a la pantalla de la que habla la notificación que tocó.
 *
 * Las pestañas se abren igual que desde la barra inferior (sin apilar copias);
 * el resto se apila sobre la pantalla actual para que «atrás» vuelva a donde
 * estaba. Un fallo de navegación no debe tumbar la app: en el peor caso el
 * usuario se queda donde estaba, como antes de este cambio.
 */
private fun navigateFromNotification(
    navController: androidx.navigation.NavHostController,
    destination: String
) {
    runCatching {
        if (destination in com.momentummm.app.notification.NotificationRoutes.TAB_ROUTES) {
            navController.navigate(destination) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(destination) { launchSingleTop = true }
        }
    }.onFailure {
        android.util.Log.w("MomentumApp", "No se pudo abrir el destino de la notificación: $destination", it)
    }
}
