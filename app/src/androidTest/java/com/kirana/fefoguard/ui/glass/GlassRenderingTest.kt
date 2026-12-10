package com.kirana.fefoguard.ui.glass

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class GlassRenderingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun backdropBlursAndUpdatesAfterContentChanges() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        val changed = mutableStateOf(false)
        compose.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(Modifier.size(240.dp)) {
                Canvas(Modifier.fillMaxSize().glassBackdropSource(backdrop)) {
                    if (changed.value) {
                        drawRect(Color.Red)
                    } else {
                        drawRect(Color.Black)
                        for (x in 0 until size.width.toInt() step 8) {
                            drawRect(Color.White, Offset(x.toFloat(), 0f), Size(4f, size.height))
                        }
                    }
                }
                CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(160.dp)
                            .testTag("glass")
                            .liquidGlass(style = GlassStyle.Bar, isDark = true),
                    )
                }
            }
        }
        compose.waitForIdle()
        val pixels = compose.onNodeWithTag("glass").captureToImage().toPixelMap()
        val center = pixels.width / 2
        val samples = (center - 20..center + 20).map { pixels[it, pixels.height / 2].red }
        assertTrue(
            "Glass must blur the stripe contrast, not just tint the sharp background",
            samples.max() - samples.min() < 0.2f,
        )
        assertTrue("The recorded backdrop must contribute visible pixels", samples.average() > 0.08)
        compose.runOnIdle { changed.value = true }
        compose.waitForIdle()
        val next = compose.onNodeWithTag("glass").captureToImage().toPixelMap()
        val color = next[next.width / 2, next.height / 2]
        assertTrue(
            "Glass must sample changed content instead of retaining a stale frame",
            color.red > color.green + 0.2f,
        )
    }
}
