package com.kirana.fefoguard.ui.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * The motion system. One vocabulary for the whole app, so it moves like one object.
 *
 * Character: physical and brief. Springs carry things toward where they are going (causality),
 * nothing waits for an animation to finish before the shop can continue, and every animation is
 * interruptible because everything physical is a spring driven by Animatable/animate*AsState.
 *
 * Reduced motion: every token has a calm equivalent ([Motion.spring]/[Motion.fade] pick it
 * automatically from [LocalReducedMotion]). Movement becomes a snap or a short cross-fade.
 */
object Durations {
    /** Press feedback, ticks, colour shifts. */
    const val Micro = 120

    /** Cross-fades, small reveals, reduced-motion replacements. */
    const val Short = 220

    /** Content swaps, sheet content condensing in. */
    const val Medium = 350

    /** Charts drawing, receipt printing: data that should be watched once. */
    const val Long = 500

    /** Gap between items in a staggered entrance (30-60ms range; 40 reads as one gesture). */
    const val Stagger = 40

    /** Stagger never runs longer than this in total, however long the list is. */
    const val StaggerCap = 360
}

object Easings {
    /** Decelerate into place. The default for anything entering. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** iOS-like push curve: fast start, long soft landing. Screen transitions. */
    val Emphasized: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    /** Leaving: accelerate away, never decelerate out of view. */
    val Exit: Easing = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    /** Chart strokes drawing: even speed reads as "measuring". */
    val Draw: Easing = CubicBezierEasing(0.45f, 0f, 0.2f, 1f)

    val Linear: Easing = LinearEasing
}

/** A named spring. Stiffness in N/m-ish Compose units, damping ratio 0..1. */
@Immutable
data class SpringToken(
    val dampingRatio: Float,
    val stiffness: Float,
    val name: String,
) {
    fun <T> spec(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(
            dampingRatio = dampingRatio,
            stiffness = stiffness,
            visibilityThreshold = visibilityThreshold,
        )
}

object Springs {
    /** Presses, toggles, ticks. Arrives at once, no wobble. */
    val Snappy = SpringToken(dampingRatio = 0.86f, stiffness = 900f, name = "Snappy")

    /** Layout changes, collapsing chrome, settling. Calm, no overshoot. */
    val Gentle = SpringToken(dampingRatio = 0.96f, stiffness = 240f, name = "Gentle")

    /** Confirmations and arrivals that deserve a little joy (count badge, checkmark pop). */
    val Bouncy = SpringToken(dampingRatio = 0.52f, stiffness = 520f, name = "Bouncy")

    /** Glass: the droplet bead, sheets condensing, metaball bridges. Fluid overshoot, quick settle. */
    val Liquid = SpringToken(dampingRatio = 0.64f, stiffness = 340f, name = "Liquid")

    /** The trailing edge of a moving droplet: lags behind the leading [Liquid] edge. */
    val LiquidTrail = SpringToken(dampingRatio = 0.78f, stiffness = 160f, name = "LiquidTrail")

    /** A finger lifting off glass: loose, jelly-like return. */
    val Release = SpringToken(dampingRatio = 0.45f, stiffness = 300f, name = "Release")
}

/** Resolves tokens against the reduced-motion setting. */
object Motion {
    @Composable
    @ReadOnlyComposable
    fun reduced(): Boolean = LocalReducedMotion.current

    /** A spring, or a snap when motion is reduced (positions/sizes should jump, not glide). */
    @Composable
    @ReadOnlyComposable
    fun <T> spring(token: SpringToken): FiniteAnimationSpec<T> = spring(token, LocalReducedMotion.current)

    fun <T> spring(
        token: SpringToken,
        reduced: Boolean,
    ): FiniteAnimationSpec<T> = if (reduced) snap() else token.spec()

    /** A tween; under reduced motion a short calm fade of the same property. */
    @Composable
    @ReadOnlyComposable
    fun <T> fade(
        durationMillis: Int = Durations.Short,
        easing: Easing = Easings.Standard,
    ): FiniteAnimationSpec<T> = fade(durationMillis, easing, LocalReducedMotion.current)

    fun <T> fade(
        durationMillis: Int,
        easing: Easing,
        reduced: Boolean,
    ): FiniteAnimationSpec<T> =
        if (reduced) {
            tween(
                Durations.Micro,
                easing = LinearEasing,
            )
        } else {
            tween(durationMillis, easing = easing)
        }

    /** For opacity changes that should stay visible as a gentle fade even when motion is reduced. */
    @Composable
    @ReadOnlyComposable
    fun <T> calm(durationMillis: Int = Durations.Short): FiniteAnimationSpec<T> =
        tween(
            if (LocalReducedMotion.current) Durations.Short else durationMillis,
            easing = Easings.Standard,
        )

    /** Staggered entrance delay for item [index]; zero when reduced. */
    fun staggerDelay(
        index: Int,
        reduced: Boolean,
        step: Int = Durations.Stagger,
    ): Long = if (reduced) 0L else minOf(index * step, Durations.StaggerCap).toLong()
}

/**
 * Compatibility layer: the previous token names, now expressed in the new vocabulary. Callers
 * outside composition read the system setting directly.
 */
object MotionTokens {
    const val PressStiffness = 900f
    const val SelectStiffness = 750f
    const val AppearStiffness = 450f
    const val StandardStiffness = 240f

    private fun reduced() = !ValueAnimator.areAnimatorsEnabled()

    fun <T> glassPress(): FiniteAnimationSpec<T> = Motion.spring(Springs.Snappy, reduced())

    fun <T> glassRelease(): FiniteAnimationSpec<T> = Motion.spring(Springs.Release, reduced())

    fun <T> lens(): FiniteAnimationSpec<T> = Motion.spring(Springs.Liquid, reduced())

    fun <T> minimize(): FiniteAnimationSpec<T> = Motion.spring(Springs.Gentle, reduced())

    fun <T> sheetOpen(): FiniteAnimationSpec<T> = Motion.spring(Springs.Liquid, reduced())

    fun <T> sheetClose(): FiniteAnimationSpec<T> = if (reduced()) snap() else spring(dampingRatio = 1f, stiffness = 420f)

    fun <T> settle(): FiniteAnimationSpec<T> = Motion.spring(Springs.Gentle, reduced())

    fun <T> entrance(): FiniteAnimationSpec<T> = Motion.spring(Springs.Gentle, reduced())

    fun <T> push(durationMillis: Int = 420): FiniteAnimationSpec<T> = if (reduced()) snap() else tween(durationMillis, easing = Easings.Emphasized)

    fun <T> press(animationsEnabled: Boolean = !reduced()): FiniteAnimationSpec<T> = Motion.spring(Springs.Snappy, !animationsEnabled)

    fun <T> select(animationsEnabled: Boolean = !reduced()): FiniteAnimationSpec<T> = Motion.spring(Springs.Liquid, !animationsEnabled)

    fun <T> standard(animationsEnabled: Boolean = !reduced()): FiniteAnimationSpec<T> = Motion.spring(Springs.Gentle, !animationsEnabled)

    fun <T> appear(animationsEnabled: Boolean = !reduced()): FiniteAnimationSpec<T> = Motion.spring(Springs.Bouncy, !animationsEnabled)

    fun <T> fade(
        durationMillis: Int = Durations.Short,
        animationsEnabled: Boolean = !reduced(),
    ): FiniteAnimationSpec<T> = Motion.fade(durationMillis, Easings.Emphasized, !animationsEnabled)
}
