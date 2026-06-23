package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class AirGesture {
    SINGLE_WAVE, DOUBLE_WAVE, HOVER_PAUSE, COVER_MUTE
}

class AirGestureManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val proximitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private val _onGestureDetected = MutableSharedFlow<AirGesture>(extraBufferCapacity = 1)
    val onGestureDetected = _onGestureDetected.asSharedFlow()

    private var isNear = false
    private var lastNearTime = 0L
    private var waveCount = 0

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var hoverJob: Job? = null
    private var waveTimerJob: Job? = null

    fun startListening() {
        proximitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stopListening() {
        sensorManager.unregisterListener(this)
        scope.cancel()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_PROXIMITY) {
            val distance = event.values[0]
            val maxRange = event.sensor.maximumRange
            val currentNear = distance < maxRange && distance < 5f

            if (currentNear && !isNear) {
                // Hand just hovered over
                isNear = true
                lastNearTime = System.currentTimeMillis()
                
                // Cancel wave timer because hand came back (might be a double wave)
                waveTimerJob?.cancel()

                // Start hover timer
                hoverJob = scope.launch {
                    delay(1500)
                    _onGestureDetected.tryEmit(AirGesture.HOVER_PAUSE)
                    delay(1500) // Total 3 seconds
                    _onGestureDetected.tryEmit(AirGesture.COVER_MUTE)
                }

            } else if (!currentNear && isNear) {
                // Hand moved away
                isNear = false
                hoverJob?.cancel()
                
                val duration = System.currentTimeMillis() - lastNearTime
                if (duration in 50..1000) {
                    waveCount++
                    if (waveCount == 2) {
                        _onGestureDetected.tryEmit(AirGesture.DOUBLE_WAVE)
                        waveCount = 0
                    } else {
                        // Wait to see if a second wave comes
                        waveTimerJob = scope.launch {
                            delay(500) // 500ms window for double wave
                            if (waveCount == 1) {
                                _onGestureDetected.tryEmit(AirGesture.SINGLE_WAVE)
                                waveCount = 0
                            }
                        }
                    }
                } else {
                    waveCount = 0
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
