package com.mishtidahi.metronoob

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mishtidahi.metronoob.audio.AndroidAudioOutput
import com.mishtidahi.metronoob.audio.EngineState
import com.mishtidahi.metronoob.audio.MetronomeEngine
import com.mishtidahi.metronoob.audio.Playback

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var playback by mutableStateOf(EngineState())
    private val engine = MetronomeEngine(AndroidAudioOutput::open) { next ->
        mainHandler.post { playback = next }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                AudioTestHarness(playback, engine::setTempo, engine::start, engine::stop)
            }
        }
    }

    override fun onStop() {
        engine.stop()
        super.onStop()
    }

    override fun onDestroy() {
        engine.stop()
        super.onDestroy()
    }
}

@Composable
private fun AudioTestHarness(
    state: EngineState,
    applyTempo: (Int) -> Boolean,
    start: () -> Unit,
    stop: () -> Unit,
) {
    var input by remember { mutableStateOf(state.bpm.toString()) }
    var invalid by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val apply = {
        val bpm = input.toIntOrNull()
        invalid = bpm == null || !applyTempo(bpm)
        if (!invalid) focus.clearFocus()
    }
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.audio_harness), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    invalid = false
                },
                label = { Text(stringResource(R.string.tempo_label)) },
                isError = invalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply() }),
            )
            if (invalid) Text(stringResource(R.string.invalid_tempo), color = MaterialTheme.colorScheme.error)
            Button(onClick = apply) { Text(stringResource(R.string.apply_tempo)) }
            Text(stringResource(R.string.applied_tempo, state.bpm))
            Text(stringResource(R.string.playback_status, state.playback.name))
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = start, enabled = state.playback == Playback.Stopped || state.playback == Playback.Error) {
                    Text(stringResource(R.string.start))
                }
                OutlinedButton(onClick = stop, enabled = state.playback == Playback.Playing || state.playback == Playback.Starting) {
                    Text(stringResource(R.string.stop))
                }
            }
        }
    }
}
