package com.kirana.fefoguard.ui.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import kotlin.math.abs

/** About 30 readings a second: plenty for a drifting highlight, and half the cost of the "game" rate. */
private const val SAMPLE_PERIOD_MICROS = 33_000

/**
 * Feeds device tilt into [state] so the glass specular light drifts as the phone moves.
 *
 * - Uses the gravity sensor (fused, low noise) and falls back to the accelerometer.
 * - No permission is required: ~30 Hz stays well under the 200 Hz cap that would need
 *   HIGH_SAMPLING_RATE_SENSORS on Android 12+.
 * - Registered only while the screen is RESUMED, unregistered on pause and on dispose.
 * - Two filters: a low-pass smooths jitter; a slow high-pass re-centres the baseline, so holding
 *   the phone at any angle reads as neutral and only *movement* shimmers.
 * - Disabled entirely under reduced motion (tilt resets to zero).
 */
@Composable
fun TiltEffect(
    state: LiquidGlassState,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduced = LocalReducedMotion.current
    // The tilt shimmer is cosmetic: not worth a sensor on low-end devices or in battery saver.
    val active = enabled && !reduced && rememberGlassTier() != GlassTier.Fallback

    DisposableEffect(context, lifecycleOwner, active) {
        if (!active) {
            state.tilt = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor =
            manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) return@DisposableEffect onDispose { }

        val listener =
            object : SensorEventListener {
                private var baseX = Float.NaN
                private var baseY = Float.NaN
                private var lpX = 0f
                private var lpY = 0f

                override fun onSensorChanged(event: SensorEvent) {
                    val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                    val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                    if (baseX.isNaN()) {
                        baseX = gx
                        baseY = gy
                    }
                    baseX += (gx - baseX) * 0.015f
                    baseY += (gy - baseY) * 0.015f
                    // Phone x-axis: right; screen light moves opposite to the tilt like a reflection.
                    val tx = (-(gx - baseX) * 3.2f).coerceIn(-1f, 1f)
                    val ty = ((gy - baseY) * 3.2f).coerceIn(-1f, 1f)
                    lpX += (tx - lpX) * 0.18f
                    lpY += (ty - lpY) * 0.18f
                    val current = state.tilt
                    if (abs(current.x - lpX) > 0.01f || abs(current.y - lpY) > 0.01f) {
                        state.tilt = Offset(lpX, lpY)
                    }
                }

                override fun onAccuracyChanged(
                    sensor: Sensor?,
                    accuracy: Int,
                ) = Unit
            }

        var registered = false

        fun register() {
            if (!registered) {
                registered =
                    manager.registerListener(listener, sensor, SAMPLE_PERIOD_MICROS)
            }
        }

        fun unregister() {
            if (registered) {
                manager.unregisterListener(listener)
                registered = false
            }
            state.tilt = Offset.Zero
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> register()
                    Lifecycle.Event.ON_PAUSE -> unregister()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) register()

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
}
