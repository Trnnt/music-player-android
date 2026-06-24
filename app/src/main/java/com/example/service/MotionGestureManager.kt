package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.math.sqrt

enum class MotionGesture {
    SHAKE_SHUFFLE, FLIP_PAUSE
}

class MotionGestureManager(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _onMotionDetected = MutableSharedFlow<MotionGesture>(extraBufferCapacity = 1)
    val onMotionDetected = _onMotionDetected.asSharedFlow()

    // Shake detection vars
    private var lastShakeTime = 0L

    // Flip detection vars
    private var isFlipped = false

    fun startListening() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stopListening() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            // 1. Shake Detection
            // Remove gravity to get net acceleration factor
            val gX = x / SensorManager.GRAVITY_EARTH
            val gY = y / SensorManager.GRAVITY_EARTH
            val gZ = z / SensorManager.GRAVITY_EARTH

            val gForce = sqrt((gX * gX + gY * gY + gZ * gZ).toDouble()).toFloat()

            if (gForce > 2.0f) { // Shake detected (2g)
                val now = System.currentTimeMillis()
                if (now - lastShakeTime > 1500) { // debounce 1.5 seconds
                    lastShakeTime = now
                    _onMotionDetected.tryEmit(MotionGesture.SHAKE_SHUFFLE)
                }
            }

            // 2. Flip Detection
            // If z is close to -9.8 and x, y are near 0, the phone is face down on a flat surface.
            val isFlat = kotlin.math.abs(x) < 2.5f && kotlin.math.abs(y) < 2.5f
            if (z < -8.5f && isFlat && !isFlipped) {
                isFlipped = true
                _onMotionDetected.tryEmit(MotionGesture.FLIP_PAUSE)
            } else if (z > 0f || !isFlat) {
                isFlipped = false
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
