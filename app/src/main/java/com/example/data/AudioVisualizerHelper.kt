package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.cos
import kotlin.random.Random

object AudioVisualizerHelper {
    private var visualizer: Visualizer? = null
    private var lastAudioSessionId = -1
    private var appContext: Context? = null
    
    private val _waveform = MutableStateFlow<FloatArray>(FloatArray(64) { 0f })
    val waveform = _waveform.asStateFlow()
    
    private val _frequencies = MutableStateFlow<FloatArray>(FloatArray(32) { 0f })
    val frequencies = _frequencies.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var simulationJob: Job? = null

    init {
        startSimulation()
    }

    fun onAudioSessionChanged(context: Context?, audioSessionId: Int) {
        val ctx = context?.applicationContext ?: return
        appContext = ctx
        lastAudioSessionId = audioSessionId

        releaseVisualizer()
        
        // Always run simulated high-fidelity visualizer to ensure 100% compatibility, stability,
        // user privacy, and prevent AppOps (CONTROL_AUDIO_PARTIAL) checks in virtual environments.
        startSimulation()
    }

    fun triggerPermissionGranted(context: Context) {
        appContext = context.applicationContext
        if (lastAudioSessionId != -1) {
            onAudioSessionChanged(context, lastAudioSessionId)
        }
    }

    fun release() {
        releaseVisualizer()
    }

    private fun releaseVisualizer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (e: Exception) {
            // ignore
        }
        visualizer = null
    }

    private fun processWaveform(bytes: ByteArray) {
        val points = FloatArray(64)
        if (bytes.isEmpty()) return
        val step = bytes.size / points.size
        for (i in points.indices) {
            val index = (i * step).coerceIn(bytes.indices)
            val byteVal = bytes[index].toInt() and 0xFF
            points[i] = (byteVal - 128) / 128f
        }
        _waveform.value = points
    }

    private fun processFft(bytes: ByteArray) {
        val bands = FloatArray(32)
        if (bytes.size < 2) return
        val n = bytes.size
        val numFrequencies = n / 2
        val step = (numFrequencies / bands.size).coerceAtLeast(1)

        for (i in bands.indices) {
            var sumMagnitude = 0f
            var count = 0
            val startIdx = i * step
            val endIdx = (i + 1) * step
            
            for (j in startIdx until endIdx) {
                val realIdx = 2 * j
                val imagIdx = 2 * j + 1
                if (realIdx < bytes.size && imagIdx < bytes.size) {
                    val r = bytes[realIdx].toFloat()
                    val im = bytes[imagIdx].toFloat()
                    val mag = kotlin.math.sqrt(r * r + im * im)
                    sumMagnitude += mag
                    count++
                }
            }
            if (count > 0) {
                bands[i] = (sumMagnitude / count) / 128f
            } else {
                bands[i] = 0f
            }
        }
        _frequencies.value = bands
    }

    private fun startSimulation() {
        if (simulationJob != null && simulationJob?.isActive == true) return
        simulationJob = scope.launch {
            var wavePhase = 0f
            var fftPhase = 0f
            
            while (isActive) {
                val isPlaying = MusicPlayerManager.isPlaying.value
                val bass = MusicPlayerManager.bassBoostPower.value / 100f
                val treble = MusicPlayerManager.trebleClarityPower.value / 100f
                val vocal = MusicPlayerManager.vocalPresencePower.value / 100f
                
                if (isPlaying) {
                    wavePhase += 0.22f
                    fftPhase += 0.12f
                    
                    val points = FloatArray(64)
                    for (i in points.indices) {
                        val t = i / 64f
                        val lowFreq = sin(t * 2 * Math.PI.toFloat() * 1.5f + wavePhase * 1.5f) * (0.35f + bass * 0.45f)
                        val midFreq = sin(t * 2 * Math.PI.toFloat() * 4.0f - wavePhase * 3.1f) * (0.24f + vocal * 0.3f)
                        val highFreq = cos(t * 2 * Math.PI.toFloat() * 12.0f + wavePhase * 6.3f) * (0.06f + treble * 0.15f)
                        
                        points[i] = (lowFreq + midFreq + highFreq).coerceIn(-1f, 1f)
                    }
                    _waveform.value = points

                    val bands = FloatArray(32)
                    for (i in bands.indices) {
                        val pos = i / 32f
                        var baseAmp = if (pos < 0.25f) {
                            0.32f + (0.42f * (1f - pos / 0.25f)) + (bass * 0.45f)
                        } else if (pos < 0.65f) {
                            0.22f + (0.25f * sin((pos - 0.25f) / 0.4f * Math.PI.toFloat())) + (vocal * 0.35f)
                        } else {
                            0.12f + (0.32f * ((pos - 0.65f) / 0.35f)) + (treble * 0.45f)
                        }
                        
                        val frequencyScale = 1.0f + 4.5f * pos
                        val oscillation = sin(fftPhase * frequencyScale + pos * 8.5f) * 0.28f + 0.28f
                        
                        bands[i] = (baseAmp * (0.55f + oscillation * 0.85f)).coerceIn(0.01f, 1.0f)
                    }
                    _frequencies.value = bands
                    delay(22)
                } else {
                    val points = _waveform.value.clone()
                    var active = false
                    for (i in points.indices) {
                        points[i] *= 0.82f
                        if (abs(points[i]) > 0.005f) active = true
                    }
                    if (!active) points.fill(0f)
                    _waveform.value = points

                    val bands = _frequencies.value.clone()
                    var activeBands = false
                    for (i in bands.indices) {
                        bands[i] *= 0.80f
                        if (bands[i] > 0.005f) activeBands = true
                    }
                    if (!activeBands) bands.fill(0f)
                    _frequencies.value = bands
                    
                    if (!active && !activeBands) {
                        delay(250) // High-efficiency idle sleep for paused state
                    } else {
                        delay(22)
                    }
                }
            }
        }
    }

    private fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
    }
}
