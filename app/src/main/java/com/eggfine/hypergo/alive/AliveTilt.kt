package com.eggfine.hypergo.alive

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/** Tells a wallpaper how the phone is held. Only the bubbles and the words need it. */
internal class AliveTilt(context: Context, private val stage: AliveStage) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)

    fun start() {
        sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        fun share(i: Int) = (event.values[i] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
        stage.tilt(share(0), share(1))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
