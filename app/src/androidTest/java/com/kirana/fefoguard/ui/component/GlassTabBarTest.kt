package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.glass.GlassTier
import com.kirana.fefoguard.ui.glass.LocalGlassTier
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.theme.FefoGuardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Behaviour of the Liquid Glass tab bar and dock: tab selection, drag-to-scrub, continuous
 * collapse/expand, the compact accessibility contract and the reduced-motion path.
 * The glass tier is pinned to Fallback so results do not depend on the emulator's GPU.
 */
class GlassTabBarTest {
    @get:Rule val compose = createComposeRule()

    private val items =
        listOf(
            ConvxNavItem("Home", KiranaIcons.Shopfront),
            ConvxNavItem("Inventory", KiranaIcons.Crates),
            ConvxNavItem("Scan", KiranaIcons.Scan),
            ConvxNavItem("Analytics", KiranaIcons.Chart),
            ConvxNavItem("More", KiranaIcons.Ledger),
        )

    private fun setBar(
        reduced: Boolean = false,
        initial: Int = 0,
        collapse: () -> Float = { 0f },
        onExpand: () -> Unit = {},
        onSelected: (Int) -> Unit = {},
    ) {
        compose.setContent {
            FefoGuardTheme(darkTheme = false, reducedMotion = reduced) {
                CompositionLocalProvider(LocalGlassTier provides GlassTier.Fallback) {
                    var selected by androidx.compose.runtime.remember { mutableIntStateOf(initial) }
                    Box(Modifier.width(380.dp).height(64.dp)) {
                        GlassTabBar(
                            items = items,
                            selectedIndex = selected,
                            onItemSelected = {
                                selected = it
                                onSelected(it)
                            },
                            fullWidth = 380.dp,
                            minimize = collapse,
                            onExpand = onExpand,
                            compactWidth = 72.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun tappingATabSelectsIt() {
        var last = -1
        setBar(onSelected = { last = it })
        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("Analytics").assertIsNotSelected().performClick()
        compose.waitForIdle()
        assertEquals(3, last)
        compose.onNodeWithText("Analytics").assertIsSelected()
        compose.onNodeWithText("Home").assertIsNotSelected()
    }

    @Test
    fun tabsExposeTabRole() {
        setBar()
        compose
            .onNodeWithText("Inventory")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.Role,
                    androidx.compose.ui.semantics.Role.Tab,
                ),
            )
    }

    @Test
    fun dragScrubSnapsToTabUnderFinger() {
        var last = -1
        setBar(onSelected = { last = it })
        compose.onNodeWithTag(GlassTabBarTags.Bar).performTouchInput {
            val itemW = width / 5f
            down(
                androidx.compose.ui.geometry
                    .Offset(itemW * 0.5f, centerY),
            )
            // Slow drag so momentum does not overshoot: finger rests on the 4th tab.
            for (step in 1..20) {
                moveTo(
                    androidx.compose.ui.geometry.Offset(
                        itemW * 0.5f + (itemW * 3f) * step / 20f,
                        centerY,
                    ),
                    delayMillis = 24,
                )
            }
            moveTo(
                androidx.compose.ui.geometry
                    .Offset(itemW * 3.5f, centerY),
                delayMillis = 120,
            )
            up()
        }
        compose.waitForIdle()
        assertEquals(3, last)
        compose.onNodeWithText("Analytics").assertIsSelected()
    }

    @Test
    fun compactBarHidesSideTabsAndExpandsOnTap() {
        var expanded = false
        var collapse by mutableFloatStateOf(1f)
        setBar(initial = 1, collapse = { collapse }, onExpand = {
            expanded = true
            collapse = 0f
        })
        // Compact: only the active destination is exposed, as an expand action.
        assertTrue(compose.onAllNodes(hasText("Home")).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasContentDescription("Expand navigation")).performClick()
        compose.waitForIdle()
        assertTrue(expanded)
        compose.onNodeWithText("Home").assertExists()
        compose.onNodeWithText("Inventory").assertIsSelected()
    }

    @Test
    fun chromeCollapseIsContinuousAndSettles() {
        val chrome = ChromeState(thresholdPx = 100f)
        compose.setContent {
            chrome.scope = rememberCoroutineScope()
        }
        compose.runOnIdle {
            chrome.onScrolled(150f)
            val partial = chrome.collapse
            assertTrue(
                "collapse follows scroll distance, got $partial",
                partial > 0f && partial < 1f,
            )
            chrome.onScrolled(400f)
            assertEquals(1f, chrome.collapse, 0.0001f)
            chrome.onScrolled(-60f)
            assertTrue(chrome.collapse < 1f)
            chrome.expand()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.runOnIdle { assertEquals(0f, chrome.collapse, 0.01f) }
    }

    @Test
    fun reducedMotionKeepsDockExpandedAndUsable() {
        val chrome = ChromeState(thresholdPx = 100f)
        var last = -1
        compose.setContent {
            FefoGuardTheme(darkTheme = true, reducedMotion = true) {
                CompositionLocalProvider(
                    LocalGlassTier provides GlassTier.Fallback,
                    LocalChromeState provides chrome,
                ) {
                    chrome.scope = rememberCoroutineScope()
                    Box(Modifier.fillMaxSize()) {
                        GlassDock(
                            chrome = chrome,
                            items = items,
                            selectedIndex = 0,
                            onSelect = { last = it },
                            cartCount = 0,
                            cartTotal = 0.0,
                            currency = "₹",
                            onOpenCart = {},
                            actions = listOf(DockAction("Receive stock", KiranaIcons.Receive) {}),
                            canvas = androidx.compose.ui.graphics.Color.Black,
                            navBottom = 0.dp,
                        )
                    }
                }
            }
        }
        compose.runOnIdle { chrome.onScrolled(1_000f) }
        compose.runOnIdle { assertEquals(0f, chrome.collapse, 0.0001f) }
        compose.onNodeWithText("More").performClick()
        compose.runOnIdle { assertEquals(4, last) }
        // Quick actions still open (as a short calm transition) and report their state.
        compose
            .onNodeWithTag(
                GlassDockTags.Add,
            ).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        compose.onNodeWithTag(GlassDockTags.Add).performClick()
        compose
            .onNodeWithTag(
                GlassDockTags.Add,
            ).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        compose.onNodeWithText("Receive stock").assertExists()
    }
}
