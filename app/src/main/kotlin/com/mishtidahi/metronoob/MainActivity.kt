package com.mishtidahi.metronoob

import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.mishtidahi.metronoob.audio.AndroidAudioOutput
import com.mishtidahi.metronoob.audio.EngineState
import com.mishtidahi.metronoob.audio.MetronomeEngine

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var playback by mutableStateOf(EngineState())
    private var screenVisible by mutableStateOf(false)
    private val engine = MetronomeEngine(AndroidAudioOutput::open) {
        mainHandler.post { if (!isDestroyed) playback = engineState() }
    }

    private fun engineState(): EngineState = engine.state

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("metronome", MODE_PRIVATE)
        val controls = MetronomeControls(
            currentState = ::engineState,
            setTempo = engine::setTempo,
            start = engine::start,
            stop = engine::stop,
            saveTempo = { bpm -> preferences.edit { putInt(TempoKey, bpm) } },
        )
        controls.restoreTempo(preferences.savedTempo())
        playback = engine.state
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                MetronomeScreen(playback, screenVisible, controls, engine::beginContinuousAdjustment)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        screenVisible = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) engine.cancelContinuousAdjustment()
    }

    override fun onStop() {
        screenVisible = false
        engine.stop()
        super.onStop()
    }

    override fun onDestroy() {
        engine.stop()
        super.onDestroy()
    }

    private fun SharedPreferences.savedTempo(): Int? = try {
        getInt(TempoKey, 0)
    } catch (_: ClassCastException) {
        null
    }

    private companion object {
        const val TempoKey = "applied_bpm"
    }
}
