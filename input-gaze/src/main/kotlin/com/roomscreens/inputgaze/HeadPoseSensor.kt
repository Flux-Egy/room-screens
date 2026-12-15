package com.roomscreens.inputgaze

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.roomscreens.spatial.HeadPose
import com.roomscreens.spatial.SpatialConstants

data class SensorAvailability(
    val hasRotationVector: Boolean,
    val hasGameRotationVector: Boolean,
    val hasGyroscope: Boolean,
)

/**
 * Platform-fused head orientation source (section 7.1, R-03).
 * Uses TYPE_ROTATION_VECTOR (or TYPE_GAME_ROTATION_VECTOR when magnetic drift mitigation is enabled).
 * Never derives yaw from accelerometer alone. When no rotation sensor is present,
 * notifies caller so the app falls back cleanly to touch-look mode (section 17).
 */
class HeadPoseSensor(
    context: Context,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var onPose: ((HeadPose) -> Unit)? = null
    private var activeSensor: Sensor? = null
    private var zeroYawRad: Float? = null
    private var zeroPitchRad: Float? = null
    var horizonLockEnabled: Boolean = true
    var useGameRotationVector: Boolean = false
    @Volatile var displayRotation: Int = Surface.ROTATION_0

    fun probeAvailability(): SensorAvailability {
        val sm = sensorManager ?: return SensorAvailability(false, false, false)
        return SensorAvailability(
            hasRotationVector = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null,
            hasGameRotationVector = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null,
            hasGyroscope = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
        )
    }

    fun start(listener: (HeadPose) -> Unit): Boolean {
        val sm = sensorManager ?: return false
        val preferredType = if (useGameRotationVector) {
            Sensor.TYPE_GAME_ROTATION_VECTOR
        } else {
            Sensor.TYPE_ROTATION_VECTOR
        }
        val fallbackType = if (useGameRotationVector) {
            Sensor.TYPE_ROTATION_VECTOR
        } else {
            Sensor.TYPE_GAME_ROTATION_VECTOR
        }
        val sensor = sm.getDefaultSensor(preferredType) ?: sm.getDefaultSensor(fallbackType) ?: return false
        activeSensor = sensor
        onPose = listener
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        return true
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
        activeSensor = null
        onPose = null
    }

    fun recenterZero() {
        zeroYawRad = null
        zeroPitchRad = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size < 3) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        // Remap according to display rotation with -Z forward (works in portrait & landscape)
        SensorManager.remapCoordinateSystem(
            rotationMatrix,
            axisXForDisplayRotation(displayRotation),
            SensorManager.AXIS_Z,
            remappedMatrix,
        )
        SensorManager.getOrientation(remappedMatrix, orientationAngles)
        val rawYawRad = orientationAngles[0]
        val rawPitchRad = orientationAngles[1]
        if (zeroYawRad == null) zeroYawRad = rawYawRad
        if (zeroPitchRad == null) zeroPitchRad = rawPitchRad
        val relYawDeg = SpatialConstants.normalizeAngleDeg(
            Math.toDegrees((rawYawRad - (zeroYawRad ?: 0f)).toDouble()).toFloat(),
        )
        val pitchDeg = (-Math.toDegrees((rawPitchRad - (zeroPitchRad ?: 0f)).toDouble()).toFloat()).coerceIn(-85f, 85f)
        val rollDeg = if (horizonLockEnabled) {
            0f
        } else {
            Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
        }

        onPose?.invoke(
            HeadPose(
                yawDeg = relYawDeg,
                pitchDeg = pitchDeg,
                rollDeg = rollDeg,
                timestampMs = event.timestamp / 1_000_000L,
            ),
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        fun axisXForDisplayRotation(displayRotation: Int): Int = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X
            Surface.ROTATION_270 -> SensorManager.AXIS_Y
            else -> SensorManager.AXIS_X
        }
    }
}
