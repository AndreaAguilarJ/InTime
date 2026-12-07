package com.momentummm.app.ui.screen.method

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

/**
 * Pantallas del método. Se registran desde el NavHost principal con una sola
 * llamada para no engordar `MomentumApp.kt` con catorce destinos más.
 *
 * Todas comparten el `MethodViewModel` de su propia entrada: el estado vive en
 * [com.momentummm.app.data.method.MethodStore], así que no hace falta que el
 * ViewModel sobreviva entre pantallas para que vean los mismos datos.
 */
fun NavGraphBuilder.methodGraph(navController: NavController) {
    val back: () -> Unit = { navController.popBackStack() }
    // Si la pantalla ya está en la pila (Revisión → Semana → Revisión), se
    // vuelve a ella en vez de apilar otra copia: «atrás» no debe dar vueltas.
    val go: (String) -> Unit = { route ->
        if (!navController.popBackStack(route, inclusive = false)) {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    composable(MethodRoutes.HUB) { MethodHubScreen(onBack = back, onNavigate = go) }
    composable(MethodRoutes.LOG) { DistractionLogScreen(onBack = back) }
    composable(MethodRoutes.URGE) { UrgeSurfScreen(onBack = back) }
    composable(MethodRoutes.CHALLENGE) { TaskChallengeScreen(onBack = back) }
    composable(MethodRoutes.VALUES) { ValuesScreen(onBack = back, onOpenWeek = { go(MethodRoutes.WEEK) }) }
    composable(MethodRoutes.WEEK) { WeekPlanScreen(onBack = back, onOpenCleanup = { go(MethodRoutes.CLEANUP) }) }
    composable(MethodRoutes.REVIEW) {
        WeeklyReviewScreen(onBack = back, onOpenWeek = { go(MethodRoutes.WEEK) }, onOpenPeople = { go(MethodRoutes.PEOPLE) })
    }
    composable(MethodRoutes.PEOPLE) { PeopleScreen(onBack = back, onOpenWeek = { go(MethodRoutes.WEEK) }) }
    composable(MethodRoutes.CLEANUP) {
        PhoneCleanupScreen(
            onBack = back,
            onOpenNotifications = { go(MethodRoutes.NOTIFICATIONS) },
            onOpenMinimalPhone = { go("minimal_phone") }
        )
    }
    composable(MethodRoutes.NOTIFICATIONS) { NotificationAuditScreen(onBack = back) }
    composable(MethodRoutes.SIGN) { FocusSignScreen(onBack = back) }
    composable(MethodRoutes.READ_LATER) { ReadLaterScreen(onBack = back, onOpenWeek = { go(MethodRoutes.WEEK) }) }
    composable(MethodRoutes.PACTS) { PactsScreen(onBack = back, onNavigate = go) }
    composable(MethodRoutes.RITUAL) { RitualScreen(onBack = back, onOpenPacts = { go(MethodRoutes.PACTS) }) }
    composable(MethodRoutes.LIFE) { LifeAreasScreen(onBack = back, onNavigate = go) }
    composable(MethodRoutes.LESSONS) { LessonsScreen(onBack = back, onNavigate = go) }
}
