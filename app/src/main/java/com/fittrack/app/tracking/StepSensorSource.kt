package com.fittrack.app.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

interface StepSensorSource {
    fun start(onReading: (counter: Float, eventTimeNs: Long) -> Unit): Boolean

    fun stop()
}

class AndroidStepSensorSource(context: Context) : StepSensorSource, SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val stepSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var listener: ((Float, Long) -> Unit)? = null

    override fun start(onReading: (counter: Float, eventTimeNs: Long) -> Unit): Boolean {
        listener = onReading
        val sensor = stepSensor ?: return false
        return sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun stop() {
        sensorManager.unregisterListener(this)
        listener = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val callback = listener ?: return
        callback(event.values[0], event.timestamp)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
