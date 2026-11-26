package com.momentummm.app.ui.screen.websiteblock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentummm.app.R
import com.momentummm.app.data.entity.WebsiteBlock
import com.momentummm.app.data.entity.WebsiteCategory
import com.momentummm.app.ui.theme.momentum
import com.momentummm.app.ui.theme.DataSeries
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.system.MomentumCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.remember
import com.momentummm.app.ui.disclosure.AccessibilityDisclosureDialog
import com.momentummm.app.util.BlockingCapabilities
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebsiteBlockScreen(
    viewModel: WebsiteBlockViewModel = hiltViewModel(),
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var selectedBlockForDelete by remember { mutableStateOf<WebsiteBlock?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    // El bloqueo de sitios web depende de su propio servicio de accesibilidad,
    // «Momentum: bloqueo de sitios web». Esta pantalla nunca lo comprobaba: se
    // podían añadir sitios con el servicio apagado y no se bloqueaba nada.
    val context = androidx.compose.ui.platform.LocalContext.current
    var webServiceOn by remember {
        mutableStateOf(BlockingCapabilities.isWebsiteBlockingEnabled(context))
    }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(onDismiss = { showAccessibilityDisclosure = false })
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                webServiceOn = BlockingCapabilities.isWebsiteBlockingEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Show error message
    uiState.error?.let { error ->
        LaunchedEffect(error) {
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.website_block_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            Icons.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.website_block_back_cd)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showCategoryDialog = true }) {
                        Icon(
                            Icons.Filled.Category,
                            contentDescription = stringResource(R.string.website_block_add_category_cd)
                        )
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = stringResource(R.string.website_block_add_site_cd)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.05f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                ),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!webServiceOn) {
                item {
                    WebsiteServiceOffCard(onEnable = { showAccessibilityDisclosure = true })
                }
            }

            // Stats Card
            item {
                WebsiteBlockStatsCard(stats = uiState.stats)
            }

            // Info Card
            item {
                InfoCard()
            }

            // Group by category
            val groupedBlocks = uiState.websiteBlocks.groupBy { it.category }

            groupedBlocks.forEach { (category, blocks) ->
                item {
                    CategoryHeader(
                        category = category,
                        count = blocks.count { it.isEnabled },
                        onDeleteCategory = {
                            viewModel.deleteBlocksByCategory(category)
                        }
                    )
                }

                items(blocks) { block ->
                    WebsiteBlockItem(
                        block = block,
                        onToggle = { viewModel.toggleBlock(block) },
                        onDelete = { selectedBlockForDelete = block }
                    )
                }
            }

            if (uiState.websiteBlocks.isEmpty() && !uiState.isLoading) {
                item {
                    EmptyState(onAddClick = { showAddDialog = true })
                }
            }
        }
    }

    // Dialogs
    if (showAddDialog) {
        AddWebsiteDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { url, name, category ->
                viewModel.addWebsiteBlock(url, name, category)
                showAddDialog = false
            }
        )
    }

    if (showCategoryDialog) {
        AddCategoryDialog(
            onDismiss = { showCategoryDialog = false },
            onConfirm = { category ->
                viewModel.addPredefinedBlocks(category)
                showCategoryDialog = false
            }
        )
    }

    selectedBlockForDelete?.let { block ->
        AlertDialog(
            onDismissRequest = { selectedBlockForDelete = null },
            title = { Text(stringResource(R.string.website_block_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.website_block_delete_message,
                        block.displayName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteBlock(block)
                        selectedBlockForDelete = null
                    }
                ) {
                    Text(
                        stringResource(R.string.website_block_delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedBlockForDelete = null }) {
                    Text(stringResource(R.string.website_block_cancel_button))
                }
            }
        )
    }
}

@Composable
private fun WebsiteBlockStatsCard(stats: WebsiteBlockStats) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatItem(
                    label = stringResource(R.string.website_block_stat_total),
                    value = stats.totalBlocks.toString(),
                    icon = Icons.Filled.Language
                )
                StatItem(
                    label = stringResource(R.string.website_block_stat_active),
                    value = stats.enabledBlocks.toString(),
                    icon = Icons.Filled.Block
                )
                StatItem(
                    label = stringResource(R.string.website_block_stat_adult),
                    value = stats.adultContentBlocked.toString(),
                    icon = Icons.Filled.Warning
                )
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, icon: ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Aviso de que el servicio de sitios web está apagado; «Activar» abre el aviso destacado. */
@Composable
private fun WebsiteServiceOffCard(onEnable: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.WarningAmber, contentDescription = null)
                Column {
                    Text(
                        text = stringResource(R.string.website_block_service_off_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.website_block_service_off_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onEnable, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.website_block_service_off_action))
            }
        }
    }
}

@Composable
private fun InfoCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Column {
                Text(
                    text = stringResource(R.string.website_block_info_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.website_block_info_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun CategoryHeader(
    category: WebsiteCategory,
    count: Int,
    onDeleteCategory: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                getCategoryIcon(category),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = getCategoryName(category),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.website_block_active_count, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(onClick = onDeleteCategory) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.website_block_delete_category_cd),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun WebsiteBlockItem(
    block: WebsiteBlock,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    // No hay favicons disponibles sin red, así que se genera un avatar de letra con
    // color estable a partir del dominio: da identidad a cada entrada y hace la
    // lista escaneable sin depender de descargas.
    val initial = block.displayName.trim().firstOrNull()?.uppercaseChar() ?: '#'
    val seriesColor = remember(block.url) {
        DataSeries[(block.url.hashCode().absoluteValue) % DataSeries.size]
    }
    val enabled = block.isEnabled

    MomentumCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MomentumDesign.Spacing.compact),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
        ) {
            Box(
                modifier = Modifier
                    .size(MomentumDesign.Size.iconTile)
                    .clip(RoundedCornerShape(MomentumDesign.CornerRadius.small))
                    .background(
                        seriesColor.copy(
                            alpha = if (enabled) {
                                MomentumDesign.Alpha.soft
                            } else {
                                MomentumDesign.Alpha.subtle
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) seriesColor else MaterialTheme.momentum.textTertiary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) {
                        MaterialTheme.momentum.textPrimary
                    } else {
                        MaterialTheme.momentum.textTertiary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = block.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.momentum.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = { onToggle() }
            )

            // Borrar como tile circular en vez de IconButton suelto: el rojo pleno
            // competía con el switch por la atención en cada fila.
            //
            // El círculo visible mide 36dp, por debajo del mínimo táctil de 48dp. Al ser
            // una acción destructiva y tener el switch al lado, un toque desviado podía
            // activar el interruptor en su lugar. El área táctil se amplía a 48dp con
            // requiredSize, que ignora las restricciones del padre y desborda el hueco:
            // así el diseño no se mueve ni un píxel y el objetivo cumple el mínimo.
            // (Material3 1.2 trae minimumInteractiveComponentSize para esto; aquí hay 1.1.2.)
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .requiredSize(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.momentum.surfaceSunken),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.website_block_delete_cd),
                            tint = MaterialTheme.momentum.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAddClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            Icons.Filled.Language,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Text(
            text = stringResource(R.string.website_block_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.website_block_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        Button(onClick = onAddClick) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.website_block_add_site_button))
        }
    }
}

private fun getCategoryIcon(category: WebsiteCategory): ImageVector {
    return when (category) {
        WebsiteCategory.ADULT_CONTENT -> Icons.Filled.Warning
        WebsiteCategory.SOCIAL_MEDIA -> Icons.Filled.Group
        WebsiteCategory.ENTERTAINMENT -> Icons.Filled.Movie
        WebsiteCategory.GAMING -> Icons.Filled.SportsEsports
        WebsiteCategory.NEWS -> Icons.Filled.Newspaper
        WebsiteCategory.SHOPPING -> Icons.Filled.ShoppingCart
        WebsiteCategory.CUSTOM -> Icons.Filled.Language
    }
}

@Composable
private fun getCategoryName(category: WebsiteCategory): String {
    return when (category) {
        WebsiteCategory.ADULT_CONTENT -> stringResource(R.string.website_block_category_adult)
        WebsiteCategory.SOCIAL_MEDIA -> stringResource(R.string.website_block_category_social)
        WebsiteCategory.ENTERTAINMENT -> stringResource(R.string.website_block_category_entertainment)
        WebsiteCategory.GAMING -> stringResource(R.string.website_block_category_gaming)
        WebsiteCategory.NEWS -> stringResource(R.string.website_block_category_news)
        WebsiteCategory.SHOPPING -> stringResource(R.string.website_block_category_shopping)
        WebsiteCategory.CUSTOM -> stringResource(R.string.website_block_category_custom)
    }
}
