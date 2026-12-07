package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.momentummm.app.R
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.ui.system.IconTile
import com.momentummm.app.ui.system.MomentumCard
import com.momentummm.app.ui.system.MomentumChip
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/** Pantalla del método: barra superior con «atrás» y una lista desplazable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MethodScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.momentum.canvas,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.method_back)
                        )
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.momentum.canvas)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = MomentumDesign.Spacing.screenHorizontal,
                end = MomentumDesign.Spacing.screenHorizontal,
                top = MomentumDesign.Spacing.small,
                bottom = MomentumDesign.Spacing.huge
            ),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.medium),
            content = content
        )
    }
}

/** Texto introductorio de una pantalla: una o dos frases, sin caja. */
@Composable
fun MethodIntro(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.momentum.textSecondary
    )
}

/** Título de sección con número de paso opcional. */
@Composable
fun MethodSectionTitle(title: String, step: Int? = null, subtitle: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MomentumDesign.Spacing.small),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary, MomentumDesign.Shapes.pill),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = step.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(MomentumDesign.Spacing.small))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.momentum.textPrimary
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.momentum.textSecondary
            )
        }
    }
}

/** Tarjeta plana que agrupa filas; las filas se separan con una línea fina. */
@Composable
fun MethodGroup(content: @Composable ColumnScope.() -> Unit) {
    MomentumCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MomentumDesign.Shapes.cardCompact,
        content = content
    )
}

@Composable
fun MethodDivider() {
    HorizontalDivider(
        color = MaterialTheme.momentum.border,
        modifier = Modifier.padding(start = 72.dp)
    )
}

/** Fila que lleva a una herramienta. */
@Composable
fun MethodToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = MomentumDesign.Spacing.medium, vertical = MomentumDesign.Spacing.compact),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon = icon, tint = accent, size = MomentumDesign.Size.iconTileSmall)
        Spacer(Modifier.width(MomentumDesign.Spacing.compact + 4.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.momentum.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.momentum.textSecondary
                )
            }
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.momentum.textTertiary
            )
        }
    }
}

/** Fila con interruptor. */
@Composable
fun MethodSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    MethodToolRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        trailing = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        },
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null
    )
}

/** Nota de contexto: por qué existe la herramienta o qué advierte el método. */
@Composable
fun MethodNote(text: String, icon: ImageVector? = null, accent: Color = MaterialTheme.momentum.info) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.momentum.surfaceSunken, MomentumDesign.Shapes.cardCompact)
            .padding(MomentumDesign.Spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.momentum.textSecondary
        )
    }
}

/** Grupo de chips de selección única o múltiple. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MethodChips(
    options: List<T>,
    isSelected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small),
        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
    ) {
        options.forEach { option ->
            MomentumChip(text = label(option), isSelected = isSelected(option), onClick = { onToggle(option) })
        }
    }
}

/** Campo de texto con etiqueta, en frases. */
@Composable
fun MethodTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        shape = MomentumDesign.Shapes.field,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth()
    )
}

/** Selector de número con «menos» y «más». */
@Composable
fun MethodStepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.momentum.textPrimary,
            modifier = Modifier.weight(1f)
        )
        val minusCd = stringResource(R.string.method_cd_less, label)
        val plusCd = stringResource(R.string.method_cd_more, label)
        IconButton(onClick = onMinus, enabled = minusEnabled, modifier = Modifier.semantics { contentDescription = minusCd }) {
            Icon(Icons.Filled.Remove, contentDescription = null)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.momentum.textPrimary,
            modifier = Modifier.width(64.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        IconButton(onClick = onPlus, enabled = plusEnabled, modifier = Modifier.semantics { contentDescription = plusCd }) {
            Icon(Icons.Filled.Add, contentDescription = null)
        }
    }
}

/** Selector de hora en pasos de 15 minutos. */
@Composable
fun MethodTimeStepper(label: String, minuteOfDay: Int, onChange: (Int) -> Unit) {
    MethodStepper(
        label = label,
        value = MinuteFormat.hhmm(minuteOfDay),
        onMinus = { onChange((minuteOfDay - 15 + 1440) % 1440) },
        onPlus = { onChange((minuteOfDay + 15) % 1440) }
    )
}

/**
 * Cuenta que sube cada vez que la pantalla vuelve a primer plano. Sirve de
 * clave para releer permisos: al volver de Ajustes tras conceder uno, la
 * pantalla lo nota sin esperar a que pase nada más.
 */
@Composable
fun rememberResumeTick(): Int {
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return tick
}

/** Hora actual que se refresca cada [periodMs]; para textos que dependen de la hora. */
@Composable
fun rememberNow(periodMs: Long = 30_000L): Long {
    var now by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(periodMs) {
        while (true) {
            kotlinx.coroutines.delay(periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * Antes de encender un aviso, pide el permiso de notificaciones si falta
 * (Android 13+). Sin él el aviso se programaba y nunca se veía. La acción se
 * aplica igual aunque el usuario lo niegue, para no perder su elección, y se
 * le dice que no le llegará.
 */
@Composable
fun rememberNotificationGate(): (() -> Unit) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val deniedText = stringResource(R.string.method_notif_permission_denied)
    var pending by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<(() -> Unit)?>(null) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        pending?.invoke()
        pending = null
        if (!granted) android.widget.Toast.makeText(context, deniedText, android.widget.Toast.LENGTH_LONG).show()
    }
    return { action ->
        val needsAsk = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needsAsk) {
            pending = action
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }
}

/** Cifra destacada con su etiqueta, para resúmenes. */
@Composable
fun MethodFigure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.momentum.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.momentum.textSecondary
        )
    }
}
