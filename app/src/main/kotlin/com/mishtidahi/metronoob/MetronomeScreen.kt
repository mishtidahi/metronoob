package com.mishtidahi.metronoob

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.mishtidahi.metronoob.audio.ContinuousTempoAdjustment
import com.mishtidahi.metronoob.audio.EngineState
import com.mishtidahi.metronoob.audio.Playback
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetronomeScreen(
    state: EngineState,
    visible: Boolean,
    controls: MetronomeControls,
    beginAdjustment: () -> ContinuousTempoAdjustment,
) {
    var edit by remember { mutableStateOf<TempoEdit?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val closeEditor = {
        edit?.cancel()
        edit = null
        keyboard?.hide()
        focusManager.clearFocus()
    }
    BackHandler(enabled = edit != null, onBack = closeEditor)

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            val applied = stringResource(R.string.applied_tempo, state.bpm)
            val currentEdit = edit
            if (currentEdit == null) {
                val editLabel = stringResource(R.string.edit_tempo, state.bpm)
                OutlinedButton(
                    onClick = { edit = controls.editTempo() },
                    modifier = Modifier.semantics { contentDescription = editLabel },
                ) {
                    Text(applied, style = MaterialTheme.typography.headlineLarge)
                }
                Text(stringResource(R.string.tap_to_edit))
            } else {
                var draft by remember(currentEdit) {
                    val value = currentEdit.initialText
                    mutableStateOf(TextFieldValue(value, selection = TextRange(0, value.length)))
                }
                var invalid by remember(currentEdit) { mutableStateOf(false) }
                val confirm = {
                    if (currentEdit.confirm(draft.text)) closeEditor() else invalid = true
                }
                Text(applied, style = MaterialTheme.typography.titleLarge)
                val requester = remember { FocusRequester() }
                val imeVisible by rememberUpdatedState(WindowInsets.isImeVisible)
                LaunchedEffect(currentEdit) {
                    snapshotFlow { imeVisible }.collect { visible ->
                        if (currentEdit.updateImeVisibility(visible) && edit === currentEdit) {
                            closeEditor()
                        }
                    }
                }
                LaunchedEffect(requester) {
                    requester.requestFocus()
                    keyboard?.show()
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        invalid = false
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(requester),
                    label = { Text(stringResource(R.string.tempo_label)) },
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.invalid_tempo), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                    } else null,
                    isError = invalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { confirm() }),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = confirm) { Text(stringResource(R.string.apply_tempo)) }
                    OutlinedButton(onClick = closeEditor) { Text(stringResource(R.string.cancel_edit)) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TempoAdjustment(
                    "−", stringResource(R.string.decrease_tempo), TempoDirection.Down,
                    state.bpm, visible, controls, beginAdjustment,
                )
                TempoAdjustment(
                    "+", stringResource(R.string.increase_tempo), TempoDirection.Up,
                    state.bpm, visible, controls, beginAdjustment,
                )
            }

            Text(stringResource(R.string.presets), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (bpm in tempoPresets) {
                    FilterChip(
                        selected = state.bpm == bpm,
                        onClick = {
                            if (edit != null) closeEditor()
                            controls.applyTempo(bpm)
                        },
                        label = { Text(stringResource(R.string.preset_tempo, bpm)) },
                    )
                }
            }

            val playbackLabel = when (state.playback) {
                Playback.Stopped -> R.string.start
                Playback.Playing -> R.string.stop
                Playback.Starting -> R.string.starting
                Playback.Stopping -> R.string.stopping
                Playback.Error -> R.string.retry_playback
            }
            Button(
                onClick = controls::togglePlayback,
                enabled = visible && state.playback != Playback.Starting && state.playback != Playback.Stopping,
                modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(stringResource(playbackLabel))
            }
            state.error?.let {
                Text(
                    stringResource(R.string.playback_error, it),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun TempoAdjustment(
    symbol: String,
    label: String,
    direction: TempoDirection,
    bpm: Int,
    visible: Boolean,
    controls: MetronomeControls,
    beginAdjustment: () -> ContinuousTempoAdjustment,
) {
    val enabled = direction.canAdjust(bpm)
    val interactions = remember { MutableInteractionSource() }
    var press by remember { mutableStateOf<PressInteraction.Press?>(null) }
    var adjustment by remember { mutableStateOf<ContinuousTempoAdjustment?>(null) }
    val window = LocalWindowInfo.current
    val canAdjust = enabled && visible && window.isWindowFocused
    fun endAdjustment() {
        adjustment?.close()
        adjustment = null
    }

    DisposableEffect(Unit) {
        onDispose { endAdjustment() }
    }

    LaunchedEffect(interactions, canAdjust) {
        press = null
        endAdjustment()
        if (!canAdjust) return@LaunchedEffect
        interactions.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    press = event
                }
                is PressInteraction.Release -> if (press == event.press) {
                    press = null
                    endAdjustment()
                }
                is PressInteraction.Cancel -> if (press == event.press) {
                    press = null
                    endAdjustment()
                }
            }
        }
    }

    val activeAdjustment = adjustment
    LaunchedEffect(activeAdjustment, canAdjust) {
        if (activeAdjustment == null || !canAdjust) return@LaunchedEffect
        try {
            while (true) {
                delay(100)
                if (adjustment !== activeAdjustment || press == null || !window.isWindowFocused) break
                if (!controls.repeatAdjustment(direction, activeAdjustment)) break
            }
        } finally {
            activeAdjustment.close()
            if (adjustment === activeAdjustment) adjustment = null
        }
    }

    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (enabled) colors.secondaryContainer else colors.onSurface.copy(alpha = 0.12f),
        contentColor = if (enabled) colors.onSecondaryContainer else colors.onSurface.copy(alpha = 0.38f),
    ) {
        Box(
            modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                .onFocusChanged { if (!it.hasFocus) endAdjustment() }
                .pointerInput(Unit) {
                    // Observe held gestures without taking clicks or scrolls from combinedClickable.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val held = event.changes.firstOrNull { it.id == down.id }
                            if (held == null || !held.pressed || held.isOutOfBounds(size, extendedTouchPadding)) {
                                press = null
                                endAdjustment()
                                break
                            }
                        }
                    }
                }
                .combinedClickable(
                    enabled = enabled && visible,
                    role = Role.Button,
                    interactionSource = interactions,
                    indication = LocalIndication.current,
                    onClick = { if (window.isWindowFocused) controls.adjustTempo(direction) },
                    onLongClickLabel = label,
                    onLongClick = {
                        if (window.isWindowFocused) {
                            if (press == null) {
                                // Accessibility can invoke the long-click action without a held pointer.
                                controls.adjustTempo(direction)
                            } else {
                                val session = beginAdjustment()
                                adjustment = session
                                if (!controls.repeatAdjustment(direction, session)) endAdjustment()
                            }
                        }
                    },
                )
                .semantics { contentDescription = label }
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(symbol, style = MaterialTheme.typography.titleLarge)
        }
    }
}
