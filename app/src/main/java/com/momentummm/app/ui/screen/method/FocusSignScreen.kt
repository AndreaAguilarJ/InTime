package com.momentummm.app.ui.screen.method

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.AdHocBlock
import com.momentummm.app.data.method.BlockMode
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/**
 * Señal visible de «estoy concentrado». Un aviso claro hace que quien iba a
 * interrumpir se lo piense: el teléfono sobre la mesa o junto al monitor se
 * convierte en el cartel, con la hora a la que vuelves a estar disponible.
 *
 * Al mostrar el cartel también se protege ese rato: las apps «tragaperras» se
 * bloquean hasta la hora que marca.
 */
@Composable
fun FocusSignScreen(onBack: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableIntStateOf(45) }
    var message by rememberSaveable { mutableStateOf("") }
    var showingUntil by rememberSaveable { mutableStateOf<Long?>(null) }

    val until = showingUntil
    if (until != null) {
        // El cartel se retira solo a la hora que anuncia. Antes seguía en
        // pantalla diciendo «Vuelvo a las 10:45» a las 11:30.
        LaunchedEffect(until) {
            val left = until - System.currentTimeMillis()
            if (left > 0) kotlinx.coroutines.delay(left)
            showingUntil = null
        }
        SignFullScreen(
            message = message.ifBlank { stringResource(R.string.method_sign_default) },
            identity = state.identity,
            until = until,
            onClose = {
                // Quitarlo antes de tiempo termina también la protección de ese
                // rato. Antes el cartel desaparecía pero las tragaperras seguían
                // bloqueadas sin que nada en pantalla lo explicara.
                viewModel.update { s -> if (s.adHoc?.endAt == until) s.copy(adHoc = null) else s }
                showingUntil = null
            }
        )
        return
    }

    val statusText = stringResource(
        R.string.method_sign_share_text,
        MinuteFormat.hhmm(System.currentTimeMillis() + minutes * 60_000L)
    )
    val buddyText = stringResource(
        R.string.method_sign_buddy_text,
        MinuteFormat.hhmm(System.currentTimeMillis()),
        MinuteFormat.hhmm(System.currentTimeMillis() + minutes * 60_000L)
    )
    val signLabel = stringResource(R.string.method_sign_block_label)

    fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, null))
    }

    MethodScaffold(title = stringResource(R.string.method_sign_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_sign_intro)) }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
                ) {
                    MethodChips(
                        options = listOf(25, 45, 60, 90),
                        isSelected = { it == minutes },
                        label = { stringResource(R.string.method_minutes_short, it) },
                        onToggle = { minutes = it }
                    )
                    MethodTextField(
                        value = message,
                        onValueChange = { message = it.take(60) },
                        label = stringResource(R.string.method_sign_message),
                        placeholder = stringResource(R.string.method_sign_default),
                        singleLine = true
                    )
                    MomentumButton(
                        onClick = {
                            val end = System.currentTimeMillis() + minutes * 60_000L
                            viewModel.update { it.copy(adHoc = AdHocBlock(signLabel, BlockMode.FOCUS, System.currentTimeMillis(), end)) }
                            showingUntil = end
                        },
                        icon = Icons.Filled.ViewDay,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_sign_show)) }
                }
            }
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Share,
                    title = stringResource(R.string.method_sign_share),
                    subtitle = statusText,
                    onClick = { share(statusText) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.GroupAdd,
                    title = stringResource(R.string.method_sign_buddy),
                    subtitle = stringResource(R.string.method_sign_buddy_sub),
                    onClick = { share(buddyText) }
                )
            }
        }
        item { MethodNote(stringResource(R.string.method_sign_note)) }
    }
}

@Composable
private fun SignFullScreen(message: String, identity: String, until: Long, onClose: () -> Unit) {
    val view = LocalView.current
    // La pantalla se queda encendida mientras el cartel está a la vista.
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.momentum.canvas)
            .safeDrawingPadding()
            .padding(MomentumDesign.Spacing.extraLarge),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.large)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.momentum.textPrimary
            )
            Text(
                text = stringResource(R.string.method_sign_back_at, MinuteFormat.hhmm(until)),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.primary
            )
            if (identity.isNotBlank()) {
                Text(
                    text = identity,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.momentum.textSecondary
                )
            }
            MomentumButton(onClick = onClose, style = ButtonStyle.Text) {
                Text(stringResource(R.string.method_sign_close))
            }
        }
    }
}
