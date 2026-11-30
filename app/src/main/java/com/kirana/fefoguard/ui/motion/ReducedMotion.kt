package com.kirana.fefoguard.ui.motion

import android.animation.ValueAnimator
import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * True when the user has asked the system to remove animations
 * (Settings > Accessibility > Remove animations, i.e. ANIMATOR_DURATION_SCALE == 0).
 *
 * When true the app replaces springs and morphs with short, calm cross-fades, disables tilt
 * shimmer, parallax and droplet morphing, and keeps every control fully usable.
 * Tests can force either path with `CompositionLocalProvider(LocalReducedMotion provides true)`.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Reads the current system setting (non-composable callers, e.g. ViewModel-free helpers). */
fun systemReducedMotion(resolver: ContentResolver?): Boolean {
    if (!ValueAnimator.areAnimatorsEnabled()) return true
    if (resolver == null) return false
    return runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

/**
 * Observes the setting live, so flipping it in Quick Settings takes effect without a restart.
 * [override] lets tests and previews pin a value.
 */
@Composable
fun ProvideReducedMotion(
    override: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    var reduced by remember {
        mutableStateOf(override ?: (!inspection && systemReducedMotion(context.contentResolver)))
    }

    DisposableEffect(context, override) {
        if (override != null || inspection) return@DisposableEffect onDispose { }
        val resolver = context.contentResolver
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    reduced = systemReducedMotion(resolver)
                }
            }
        runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        }
        reduced = systemReducedMotion(resolver)
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }

    CompositionLocalProvider(LocalReducedMotion provides (override ?: reduced), content = content)
}
