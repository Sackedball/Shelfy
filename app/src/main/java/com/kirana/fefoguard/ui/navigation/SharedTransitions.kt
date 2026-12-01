@file:Suppress("ktlint:standard:property-naming")

package com.kirana.fefoguard.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.kirana.fefoguard.ui.motion.LocalReducedMotion

/**
 * Shared-element plumbing. The shell wraps NavHost in a SharedTransitionLayout and provides both
 * scopes; screens tag related views with the same key so they *become* each other across a
 * navigation (a Restock button growing into the product form, a More row's title flying into the
 * pushed screen's large title) instead of one fading out while another fades in.
 *
 * Outside the shell (previews, isolated tests) or with reduced motion the modifiers are no-ops.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Keys shared between screens. */
object SharedKeys {
    fun productForm(barcode: String?) = "product-form:" + (barcode ?: "")

    const val AdjustmentForm = "adjustment-form"

    fun title(route: String) = "title:$route"
}

/** Container morph: the tagged bounds grow/shrink into the matching bounds on the next screen. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedBoundsKey(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    if (LocalReducedMotion.current) return this
    return with(shared) {
        this@sharedBoundsKey.sharedBounds(rememberSharedContentState(key), animated)
    }
}

/** Element match: the same content (e.g. a title) travels from one screen to the next. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElementKey(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    if (LocalReducedMotion.current) return this
    return with(shared) {
        this@sharedElementKey.sharedElement(rememberSharedContentState(key), animated)
    }
}
