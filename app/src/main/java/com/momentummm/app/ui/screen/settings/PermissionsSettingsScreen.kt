package com.momentummm.app.ui.screen.settings

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.momentummm.app.R
import com.momentummm.app.ui.disclosure.AccessibilityDisclosureDialog
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsSettingsScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current

    // Estados de permisos
    val hasUsageStatsPermission = remember { mutableStateOf(checkUsageStatsPermission(context)) }
    val hasOverlayPermission = remember { mutableStateOf(checkOverlayPermission(context)) }
    val hasNotificationPermission = remember { mutableStateOf(checkNotificationPermission(context)) }
    val hasAccessibilityPermission = remember { mutableStateOf(checkAccessibilityPermission(context)) }
    val hasWebBlockPermission = remember {
        mutableStateOf(com.momentummm.app.util.BlockingCapabilities.isWebsiteBlockingEnabled(context))
    }
    val isDefaultLauncher = remember { mutableStateOf(checkIsDefaultLauncher(context)) }

    // Google Play exige el aviso destacado antes de abrir los ajustes de
    // accesibilidad; el propio diálogo los abre si la persona acepta.
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(onDismiss = { showAccessibilityDisclosure = false })
    }

    // Refrescar permisos al volver a primer plano.
    //
    // BUG CORREGIDO: el comentario decía «periódicamente», pero sólo había un
    // `delay(500)` dentro de un LaunchedEffect(Unit), es decir UNA vez al
    // entrar. El usuario iba a los ajustes de Android, concedía el permiso,
    // volvía, y la pantalla seguía diciendo que faltaba.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageStatsPermission.value = checkUsageStatsPermission(context)
                hasOverlayPermission.value = checkOverlayPermission(context)
                hasNotificationPermission.value = checkNotificationPermission(context)
                hasAccessibilityPermission.value = checkAccessibilityPermission(context)
                hasWebBlockPermission.value =
                    com.momentummm.app.util.BlockingCapabilities.isWebsiteBlockingEnabled(context)
                isDefaultLauncher.value = checkIsDefaultLauncher(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.permissions_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Información general
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.permissions_header_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.permissions_header_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Sección: Permisos esenciales
            item {
                Text(
                    text = stringResource(R.string.permissions_section_essential),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // 1. Estadísticas de uso
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_usage_stats_title),
                    description = stringResource(R.string.permission_usage_stats_desc),
                    icon = Icons.Default.BarChart,
                    isGranted = hasUsageStatsPermission.value,
                    onClick = {
                        openUsageStatsSettings(context)
                    }
                )
            }

            // 2. Superponer sobre otras apps
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_overlay_title),
                    description = stringResource(R.string.permission_overlay_desc),
                    icon = Icons.Default.Layers,
                    isGranted = hasOverlayPermission.value,
                    onClick = {
                        openOverlaySettings(context)
                    }
                )
            }

            // 3. Notificaciones
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_notifications_title),
                    description = stringResource(R.string.permission_notifications_desc),
                    icon = Icons.Default.Notifications,
                    isGranted = hasNotificationPermission.value,
                    onClick = {
                        openNotificationSettings(context)
                    }
                )
            }

            // 4. Servicios de accesibilidad. Son DOS y Android los activa por
            // separado. Antes había una sola fila «Bloqueo de sitios web» que
            // comprobaba el servicio de apps, así que salía como concedida
            // aunque el bloqueo de sitios web estuviera apagado.
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_in_app_block_title),
                    description = stringResource(R.string.permission_in_app_block_desc),
                    icon = Icons.Default.Security,
                    isGranted = hasAccessibilityPermission.value,
                    onClick = {
                        showAccessibilityDisclosure = true
                    }
                )
            }
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_web_block_title),
                    description = stringResource(R.string.permission_web_block_desc),
                    icon = Icons.Default.Language,
                    isGranted = hasWebBlockPermission.value,
                    onClick = {
                        showAccessibilityDisclosure = true
                    }
                )
            }

            // Sección: Permisos opcionales
            item {
                Text(
                    text = stringResource(R.string.permissions_section_optional),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            // 5. Launcher predeterminado (Modo teléfono mínimo)
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_default_launcher_title),
                    description = stringResource(R.string.permission_default_launcher_desc),
                    icon = Icons.Default.Home,
                    isGranted = isDefaultLauncher.value,
                    onClick = {
                        openDefaultLauncherSettings(context)
                    }
                )
            }

            // 6. Contactos y llamadas
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_contacts_calls_title),
                    description = stringResource(R.string.permission_contacts_calls_desc),
                    icon = Icons.Default.Contacts,
                    isGranted = false, // Se puede mejorar checkeando estos permisos
                    onClick = {
                        openAppSettings(context)
                    }
                )
            }

            // 7. Cámara y multimedia
            item {
                PermissionCard(
                    title = stringResource(R.string.permission_camera_media_title),
                    description = stringResource(R.string.permission_camera_media_desc),
                    icon = Icons.Default.CameraAlt,
                    isGranted = false,
                    onClick = {
                        openAppSettings(context)
                    }
                )
            }

            // 8. Acceso completo a configuración
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.permissions_full_settings_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.permissions_full_settings_desc),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { openAppSettings(context) },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.permissions_open_settings))
                        }
                    }
                }
            }

            // Botón de refrescar
            item {
                OutlinedButton(
                    onClick = {
                        hasUsageStatsPermission.value = checkUsageStatsPermission(context)
                        hasOverlayPermission.value = checkOverlayPermission(context)
                        hasNotificationPermission.value = checkNotificationPermission(context)
                        hasAccessibilityPermission.value = checkAccessibilityPermission(context)
                        isDefaultLauncher.value = checkIsDefaultLauncher(context)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.permissions_refresh_status))
                }
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (isGranted) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.permissions_granted_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = stringResource(R.string.permissions_not_granted_cd),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isGranted) {
                        stringResource(R.string.permissions_status_granted)
                    } else {
                        stringResource(R.string.permissions_status_not_granted)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = stringResource(R.string.permissions_go_to_settings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Funciones auxiliares para verificar permisos
private fun checkUsageStatsPermission(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }
}

private fun checkOverlayPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/**
 * ¿Está habilitado NUESTRO servicio de accesibilidad?
 *
 * BUG CORREGIDO: antes se leía el ajuste global `accessibility_enabled`, que
 * está a 1 si el usuario tiene habilitado CUALQUIER servicio de accesibilidad
 * —TalkBack, un teclado, otra app—. La pantalla mostraba «concedido» mientras
 * Momentum seguía apagado, y el bloqueo dentro de apps no funcionaba sin que
 * nada lo indicara.
 *
 * Se reutiliza la comprobación específica que ya usaban `InAppBlockScreen` y
 * `BlockingCapabilities`, en vez de mantener una tercera versión distinta.
 */
private fun checkAccessibilityPermission(context: Context): Boolean =
    com.momentummm.app.util.BlockingCapabilities.isAccessibilityEnabled(context)

private fun checkIsDefaultLauncher(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
    }
    val resolveInfo = context.packageManager.resolveActivity(intent, 0)
    return resolveInfo?.activityInfo?.packageName == context.packageName
}

// Funciones para abrir configuraciones
private fun openUsageStatsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS)
            context.startActivity(fallback)
        } catch (_: Exception) { }
    }
}

private fun openOverlaySettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS)
            context.startActivity(fallback)
        } catch (_: Exception) { }
    }
}

private fun openNotificationSettings(context: Context) {
    try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS)
            context.startActivity(fallback)
        } catch (_: Exception) { }
    }
}

private fun openDefaultLauncherSettings(context: Context) {
    try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        } else {
            Intent(Settings.ACTION_HOME_SETTINGS)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS)
            context.startActivity(fallback)
        } catch (_: Exception) { }
    }
}

private fun openAppSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SETTINGS)
            context.startActivity(fallback)
        } catch (_: Exception) { }
    }
}

