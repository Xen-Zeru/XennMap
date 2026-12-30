package com.xennmap.data.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

/** One magnetic azimuth reading, already corrected for screen rotation and device tilt. */
data class CompassSample(
    val magneticDeg: Float,
    /** True when Android reports low/unreliable magnetometer accuracy (calibration needed). */
    val unreliable: Boolean,
    val timestampMillis: Long,
)

/**
 * Device compass (magnetic heading) so the position marker keeps pointing
 * somewhere useful even while the boat is nearly stationary.
 *
 * The azimuth is remapped for the current display rotation (landscape is not off
 * by 90°) and for a phone held upright in a dashboard mount, where the plain
 * flat-phone azimuth becomes unstable.
 */
@Singleton
class CompassDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val sensorManager get() = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val displayManager by lazy { context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager }

    private fun displayRotation(): Int = runCatching {
        displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
    }.getOrNull() ?: Surface.ROTATION_0

    fun headings(): Flow<CompassSample> = callbackFlow {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            private val rotation = FloatArray(9)
            private val remapped = FloatArray(9)
            private val orientation = FloatArray(3)
            @Volatile private var unreliable = false

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                // rotation[8] is cos(tilt): ~1 when flat, ~0 when the phone stands upright.
                val upright = abs(rotation[8]) < UPRIGHT_COS_TILT
                val (axisX, axisY) = axesFor(displayRotation(), upright)
                SensorManager.remapCoordinateSystem(rotation, axisX, axisY, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val degrees = ((Math.toDegrees(orientation[0].toDouble()) % 360.0 + 360.0) % 360.0).toFloat()
                val vectorAccuracy = if (event.values.size > 4) event.values[4] else -1f
                trySend(CompassSample(degrees, unreliable || vectorAccuracy > UNRELIABLE_RADIANS, System.currentTimeMillis()))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                unreliable = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    fun rounded(deg: Float): Int = ((deg % 360f) + 360f).roundToInt() % 360

    private fun axesFor(displayRotation: Int, upright: Boolean): Pair<Int, Int> = if (!upright) {
        when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
    } else {
        // Upright: heading follows the direction the back camera faces.
        when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
        }
    }

    private companion object {
        /** cos(60°): beyond 60° of tilt the phone is treated as standing upright. */
        const val UPRIGHT_COS_TILT = 0.5f
        /** Rotation-vector heading accuracy worse than ~30° counts as unreliable. */
        const val UNRELIABLE_RADIANS = 0.52f
    }
}
