package com.momentummm.app.ui.screen.method

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.SavedRead
import com.momentummm.app.data.method.SharedLinkParser
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import kotlinx.coroutines.launch

/**
 * «Leer después». Un artículo interesante a mitad de una tarea es una puerta
 * a otra cosa: se guarda con un toque desde «Compartir» y se lee en el bloque
 * de lectura, o se escucha mientras se camina.
 */
@Composable
fun ReadLaterScreen(onBack: () -> Unit, onOpenWeek: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pasted by rememberSaveable { mutableStateOf("") }
    val unread = state.reads.filter { it.readAt == null }
    val done = state.reads.filter { it.readAt != null }.take(20)

    fun open(read: SavedRead) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(read.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    MethodScaffold(title = stringResource(R.string.method_read_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_read_intro)) }
        item { MethodNote(stringResource(R.string.method_read_how), icon = Icons.AutoMirrored.Filled.MenuBook) }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    MethodTextField(
                        value = pasted,
                        onValueChange = { pasted = it.take(600) },
                        label = stringResource(R.string.method_read_paste),
                        singleLine = true
                    )
                    val parsed = SharedLinkParser.parse(pasted, null)
                    MomentumButton(
                        onClick = {
                            parsed ?: return@MomentumButton
                            viewModel.update { s ->
                                if (s.reads.any { it.url == parsed.url && it.readAt == null }) s
                                else s.copy(reads = listOf(SavedRead(MethodStore.newId(), parsed.url, parsed.title, System.currentTimeMillis())) + s.reads)
                            }
                            pasted = ""
                        },
                        enabled = parsed != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_read_save)) }
                }
            }
        }

        if (unread.size > 15) {
            item { MethodNote(stringResource(R.string.method_read_too_many, unread.size), accent = MaterialTheme.momentum.warning) }
        }

        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.DirectionsWalk,
                    title = stringResource(R.string.method_read_bundle),
                    subtitle = stringResource(R.string.method_read_bundle_sub),
                    onClick = onOpenWeek
                )
            }
        }

        if (unread.isEmpty()) {
            item { MethodNote(stringResource(R.string.method_read_empty)) }
        } else {
            item { MethodSectionTitle(stringResource(R.string.method_read_pending, unread.size)) }
            item { ReadGroup(unread, onOpen = ::open, onDone = { r ->
                viewModel.update { s -> s.copy(reads = s.reads.map { if (it.id == r.id) it.copy(readAt = System.currentTimeMillis()) else it }) }
            }, onDelete = { r -> viewModel.update { s -> s.copy(reads = s.reads.filterNot { it.id == r.id }) } }) }
        }

        if (done.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_read_done)) }
            item { ReadGroup(done, onOpen = ::open, onDone = null, onDelete = { r ->
                viewModel.update { s -> s.copy(reads = s.reads.filterNot { it.id == r.id }) }
            }) }
        }
    }
}

@Composable
private fun ReadGroup(
    reads: List<SavedRead>,
    onOpen: (SavedRead) -> Unit,
    onDone: ((SavedRead) -> Unit)?,
    onDelete: (SavedRead) -> Unit,
) {
    MethodGroup {
        reads.forEachIndexed { i, read ->
            if (i > 0) MethodDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = MomentumDesign.Spacing.medium, top = MomentumDesign.Spacing.small, bottom = MomentumDesign.Spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(read.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        runCatching { Uri.parse(read.url).host?.removePrefix("www.") }.getOrNull() ?: read.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.momentum.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onOpen(read) }) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = stringResource(R.string.method_read_open, read.title))
                }
                if (onDone != null) {
                    IconButton(onClick = { onDone(read) }) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.method_read_mark), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = { onDelete(read) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.method_delete), tint = MaterialTheme.momentum.textTertiary)
                }
            }
        }
    }
}

/**
 * Destino de «Compartir» en otras apps: guarda el enlace para después y se
 * cierra sin abrir Momentum, para no sacar al usuario de lo que estaba haciendo.
 */
class ShareToReadLaterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val parsed = SharedLinkParser.parse(
            intent?.getStringExtra(Intent.EXTRA_TEXT),
            intent?.getStringExtra(Intent.EXTRA_SUBJECT)
        )
        if (parsed == null) {
            Toast.makeText(this, R.string.method_read_share_no_link, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        lifecycleScope.launch {
            val added = runCatching {
                MethodStore.get(this@ShareToReadLaterActivity).saveRead(parsed.url, parsed.title, System.currentTimeMillis())
            }.getOrDefault(false)
            Toast.makeText(
                this@ShareToReadLaterActivity,
                if (added) R.string.method_read_share_saved else R.string.method_read_share_dup,
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }
}
