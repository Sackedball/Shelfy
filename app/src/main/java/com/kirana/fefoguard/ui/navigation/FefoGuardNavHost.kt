package com.kirana.fefoguard.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.ui.analytics.AnalyticsScreen
import com.kirana.fefoguard.ui.checkout.CartBottomSheet
import com.kirana.fefoguard.ui.component.ChromeScrollConnection
import com.kirana.fefoguard.ui.component.ChromeState
import com.kirana.fefoguard.ui.component.ConvxNavItem
import com.kirana.fefoguard.ui.component.DockAction
import com.kirana.fefoguard.ui.component.GlassDock
import com.kirana.fefoguard.ui.component.GlassSheet
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.LocalChromeState
import com.kirana.fefoguard.ui.component.TopChrome
import com.kirana.fefoguard.ui.glass.LocalGlassBackdrop
import com.kirana.fefoguard.ui.glass.glassBackdropSource
import com.kirana.fefoguard.ui.glass.rememberGlassBackdrop
import com.kirana.fefoguard.ui.home.HomeScreen
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.inventory.InventoryScreen
import com.kirana.fefoguard.ui.more.AdjustmentLogScreen
import com.kirana.fefoguard.ui.more.MoreScreen
import com.kirana.fefoguard.ui.more.NotificationsScreen
import com.kirana.fefoguard.ui.more.ResearchMetricsScreen
import com.kirana.fefoguard.ui.more.SalesHistoryScreen
import com.kirana.fefoguard.ui.more.StoreProfileScreen
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.Easings
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.scan.AdjustmentFormScreen
import com.kirana.fefoguard.ui.scan.ProductFormScreen
import com.kirana.fefoguard.ui.scan.ScanScreen
import com.kirana.fefoguard.ui.theme.Kirana

val LocalCurrency = compositionLocalOf { "₹" }

data class TopLevelRoute(
    val name: String,
    val route: String,
    val icon: ImageVector,
)

/**
 * App shell.
 *
 *   layer 1  content - screens inside a SharedTransitionLayout, recorded as the glass backdrop.
 *                      Flat, never glass.
 *   layer 2  chrome  - top chrome, the dock (tab bar + accessory + Add as one glass cluster) and
 *                      sheets. Real glass that refracts layer 1.
 *
 * Transitions: tab switches move a short distance in the direction of the tab (spatial order)
 * with depth; pushes slide with parallax underneath; related views morph via shared bounds.
 * Reduced motion turns every transition into a short cross-fade.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FefoGuardNavHost(
    modifier: Modifier = Modifier,
    cartManager: CartManager? = null,
    navController: NavHostController = rememberNavController(),
) {
    val isDark = isSystemInDarkTheme()
    val colors = Kirana.colors
    val canvas = colors.canvas
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    val topLevelRoutes =
        listOf(
            TopLevelRoute(
                stringResource(R.string.nav_home),
                Destinations.Home.route,
                KiranaIcons.Shopfront,
            ),
            TopLevelRoute(
                stringResource(R.string.nav_inventory),
                Destinations.Inventory.route,
                KiranaIcons.Crates,
            ),
            TopLevelRoute(stringResource(R.string.nav_scan), Destinations.Scan.route, KiranaIcons.Scan),
            TopLevelRoute(
                stringResource(R.string.nav_analytics),
                Destinations.Analytics.route,
                KiranaIcons.Chart,
            ),
            TopLevelRoute(
                stringResource(R.string.nav_more),
                Destinations.More.route,
                KiranaIcons.Ledger,
            ),
        )
    val topLevelOrder = remember(topLevelRoutes) { topLevelRoutes.map { it.route } }
    val navItems =
        remember(topLevelRoutes) { topLevelRoutes.map { ConvxNavItem(it.name, it.icon) } }
    val titles =
        mapOf(
            Destinations.Home.route to stringResource(R.string.today_title),
            Destinations.Inventory.route to stringResource(R.string.nav_inventory),
            Destinations.Analytics.route to stringResource(R.string.nav_analytics),
            Destinations.More.route to stringResource(R.string.more_title),
            Destinations.SalesHistory.route to stringResource(R.string.bill_history),
            Destinations.AdjustmentLog.route to stringResource(R.string.adjustment_log_title),
            Destinations.Notifications.route to stringResource(R.string.notifications_title),
            Destinations.StoreProfile.route to stringResource(R.string.store_profile_title),
            Destinations.ResearchMetrics.route to stringResource(R.string.research_title),
            "product_form" to stringResource(R.string.product_form_title_short),
            "adjustment_form" to stringResource(R.string.adjustment_title),
        )

    val cartItems =
        if (cartManager != null) {
            val items by cartManager.cart.collectAsStateWithLifecycle(emptyList())
            items
        } else {
            emptyList()
        }
    val cartItemCount = cartItems.size
    val cartTotal =
        cartItems.sumOf {
            Money.total(
                Money.discountedUnit(it.product.sellingPrice, it.discountPercent),
                it.quantity,
                it.product.unitScale,
            )
        }
    val currency = LocalCurrency.current

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route?.substringBefore("?")
    val isTopLevelDestination =
        topLevelRoutes.any { route ->
            currentDestination?.hierarchy?.any { it.route?.substringBefore("?") == route.route } == true
        }
    val selectedIndex =
        topLevelRoutes
            .indexOfFirst { route ->
                currentDestination?.hierarchy?.any { it.route?.substringBefore("?") == route.route } == true
            }.coerceAtLeast(0)

    var showCartSheet by remember { mutableStateOf(false) }

    val backdrop = rememberGlassBackdrop()
    val chrome = remember { ChromeState(with(density) { 48.dp.toPx() }) }
    chrome.scope = scope
    val scrollConnection = remember(chrome) { ChromeScrollConnection(chrome) }
    LaunchedEffect(currentRoute) { chrome.switchTo(currentRoute ?: "") }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val insets =
        if (isTopLevelDestination) {
            // Dock: bar 64 + gap 10 + accessory row 52 + 8 margin + breathing room.
            PaddingValues(
                top = statusTop + 56.dp,
                bottom =
                    navBottom + 8.dp + 64.dp + 10.dp + 52.dp + 28.dp,
            )
        } else {
            PaddingValues(top = statusTop + 60.dp, bottom = navBottom + 28.dp)
        }

    fun routeOf(entry: NavBackStackEntry) = entry.destination.route?.substringBefore("?")

    fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDirection(): Int? {
        val from = topLevelOrder.indexOf(routeOf(initialState))
        val to = topLevelOrder.indexOf(routeOf(targetState))
        if (from < 0 || to < 0) return null
        return if (to >= from) 1 else -1
    }

    val fadeQuick = tween<Float>(Durations.Micro + 30)
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val dir = tabDirection()
        when {
            reduced -> fadeIn(fadeQuick)
            dir != null ->
                slideInHorizontally(Springs.Gentle.spec()) { dir * it / 14 } +
                    fadeIn(tween(Durations.Short, easing = Easings.Standard)) +
                    scaleIn(Springs.Gentle.spec(), initialScale = 0.985f)
            else ->
                slideInHorizontally(tween(Durations.Long - 80, easing = Easings.Emphasized)) {
                    it
                }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val dir = tabDirection()
        when {
            reduced -> fadeOut(fadeQuick)
            dir != null ->
                slideOutHorizontally(Springs.Gentle.spec()) { -dir * it / 18 } +
                    fadeOut(tween(Durations.Micro, easing = Easings.Exit)) +
                    scaleOut(Springs.Gentle.spec(), targetScale = 0.985f)
            else ->
                slideOutHorizontally(tween(Durations.Long - 80, easing = Easings.Emphasized)) {
                    -it * 3 / 10
                } +
                    fadeOut(tween(Durations.Long - 80), targetAlpha = 0.55f)
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        val dir = tabDirection()
        when {
            reduced -> fadeIn(fadeQuick)
            dir != null -> enter(this)
            else ->
                slideInHorizontally(tween(Durations.Long - 80, easing = Easings.Emphasized)) {
                    -it * 3 / 10
                } +
                    fadeIn(tween(Durations.Long - 80), initialAlpha = 0.55f)
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        val dir = tabDirection()
        when {
            reduced -> fadeOut(fadeQuick)
            dir != null -> exit(this)
            else ->
                slideOutHorizontally(tween(Durations.Long - 80, easing = Easings.Emphasized)) {
                    it
                }
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier.fillMaxSize().onGloballyPositioned { chrome.shellCoordinates = it }) {
        CompositionLocalProvider(
            LocalChromeState provides chrome,
            LocalChromeInsets provides insets,
        ) {
            // ---- Layer 1: content (the backdrop source) -----------------------------------
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (chrome.sheetOpen) Modifier.clearAndSetSemantics { } else Modifier)
                    .nestedScroll(scrollConnection)
                    .glassBackdropSource(backdrop)
                    .background(canvas),
            ) {
                SharedTransitionLayout(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        NavHost(
                            navController = navController,
                            startDestination = Destinations.Home.route,
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = enter,
                            exitTransition = exit,
                            popEnterTransition = popEnter,
                            popExitTransition = popExit,
                        ) {
                            screen(Destinations.Home.route) {
                                HomeScreen(
                                    onNavigateToInventory = { filter ->
                                        navController.navigate(
                                            Destinations.Inventory.withFilter(filter),
                                        )
                                    },
                                    onRestock = { barcode ->
                                        navController.navigate(
                                            Destinations.ProductForm.createRoute(barcode),
                                        )
                                    },
                                    onCheckout = { showCartSheet = true },
                                    onNavigateToScan = {
                                        navigateTopLevel(Destinations.Scan.route)
                                    },
                                )
                            }
                            screen(
                                Destinations.Inventory.routeWithArgs,
                                arguments =
                                    listOf(
                                        navArgument("filter") {
                                            type = NavType.StringType
                                            nullable =
                                                true
                                            defaultValue = null
                                        },
                                    ),
                            ) {
                                InventoryScreen(onCheckoutClick = {
                                    showCartSheet = true
                                }, onEdit = {
                                    navController.navigate(
                                        Destinations.ProductForm.createRoute(it, true),
                                    )
                                })
                            }
                            screen(Destinations.Scan.route) {
                                ScanScreen(
                                    onNavigateToAddProduct = { barcode ->
                                        navController.navigate(
                                            Destinations.ProductForm.createRoute(barcode),
                                        )
                                    },
                                    onNavigateToLogAdjustment = { barcode ->
                                        navController.navigate(
                                            Destinations.StockAdjustmentForm.createRoute(barcode),
                                        )
                                    },
                                    onCheckoutClick = { showCartSheet = true },
                                )
                            }
                            // Retained routes: both open the active cart sheet (never commit before payment).
                            screen(Destinations.Checkout.route) {
                                CartBottomSheet(onDismissRequest = { navController.popBackStack() })
                            }
                            screen(Destinations.QrPayment.route) {
                                CartBottomSheet(onDismissRequest = { navController.popBackStack() })
                            }
                            screen(Destinations.Analytics.route) { AnalyticsScreen() }
                            screen(Destinations.More.route) {
                                MoreScreen(
                                    onOpenBills = { showCartSheet = true },
                                    onTools = { navController.navigate("tools/$it") },
                                    onNavigateToAddProduct = {
                                        navController.navigate(
                                            Destinations.ProductForm.createRoute(null),
                                        )
                                    },
                                    onNavigateToStockAdjustments = {
                                        navController.navigate(
                                            Destinations.StockAdjustmentForm.createRoute(null),
                                        )
                                    },
                                    onNavigateToStoreProfile = {
                                        navController.navigate(Destinations.StoreProfile.route)
                                    },
                                    onNavigateToSalesHistory = {
                                        navController.navigate(Destinations.SalesHistory.route)
                                    },
                                    onNavigateToAdjustmentLog = {
                                        navController.navigate(Destinations.AdjustmentLog.route)
                                    },
                                    onNavigateToNotifications = {
                                        navController.navigate(Destinations.Notifications.route)
                                    },
                                    onNavigateToResearchMetrics = {
                                        navController.navigate(Destinations.ResearchMetrics.route)
                                    },
                                )
                            }
                            composable(
                                "tools/{mode}",
                                arguments =
                                    listOf(
                                        navArgument("mode") {
                                            type =
                                                NavType.StringType
                                        },
                                    ),
                            ) { entry ->
                                val mode =
                                    entry.arguments?.getString(
                                        "mode",
                                    )
                                        ?: "restock"
                                if (mode in com.kirana.fefoguard.ui.more.ShopManageModes) {
                                    com.kirana.fefoguard.ui.more
                                        .ShopManageScreen(mode)
                                    return@composable
                                }
                                com.kirana.fefoguard.ui.more.ShopToolsScreen(
                                    mode,
                                    onReceive = {
                                        navController.navigate(
                                            Destinations.ProductForm.createRoute(it),
                                        )
                                    },
                                    onEdit = {
                                        navController.navigate(
                                            Destinations.ProductForm.createRoute(it, true),
                                        )
                                    },
                                )
                            }
                            screen(Destinations.StoreProfile.route) {
                                StoreProfileScreen(onBack = { navController.popBackStack() })
                            }
                            screen(Destinations.SalesHistory.route) { SalesHistoryScreen() }
                            screen(Destinations.AdjustmentLog.route) { AdjustmentLogScreen() }
                            screen(Destinations.Notifications.route) {
                                NotificationsScreen(onOpenInventory = { filter ->
                                    navController.navigate(
                                        if (filter ==
                                            "LOW_STOCK"
                                        ) {
                                            "tools/restock"
                                        } else {
                                            Destinations.Inventory.withFilter(filter)
                                        },
                                    )
                                })
                            }
                            screen(Destinations.ResearchMetrics.route) { ResearchMetricsScreen() }
                            screen(Destinations.ProductForm.route) {
                                ProductFormScreen(onNavigateUp = { navController.popBackStack() })
                            }
                            screen(Destinations.StockAdjustmentForm.route) {
                                AdjustmentFormScreen(onNavigateUp = {
                                    navController.popBackStack()
                                })
                            }
                        }
                    }
                }
            }

            // ---- Layer 2: glass chrome (samples layer 1) ---------------------------------
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                val showsTopChrome =
                    currentRoute != null &&
                        currentRoute != Destinations.Scan.route &&
                        currentRoute != Destinations.Checkout.route &&
                        currentRoute != Destinations.QrPayment.route
                if (showsTopChrome) {
                    TopChrome(
                        chrome = chrome,
                        title = titles[currentRoute] ?: "",
                        canvas = canvas,
                        statusTop = statusTop,
                        showBack = !isTopLevelDestination,
                        onBack = { navController.popBackStack() },
                        showBell = currentRoute == Destinations.Home.route,
                        onBell = { navController.navigate(Destinations.Notifications.route) },
                        isDark = isDark,
                    )
                }

                if (isTopLevelDestination) {
                    val actions =
                        buildList {
                            add(
                                DockAction(
                                    stringResource(R.string.dock_action_receive),
                                    KiranaIcons.Receive,
                                ) {
                                    navController.navigate(Destinations.ProductForm.createRoute(null))
                                },
                            )
                            add(
                                DockAction(
                                    stringResource(R.string.dock_action_adjust),
                                    KiranaIcons.Adjust,
                                ) {
                                    navController.navigate(
                                        Destinations.StockAdjustmentForm.createRoute(null),
                                    )
                                },
                            )
                            add(
                                DockAction(
                                    stringResource(R.string.dock_action_scan),
                                    KiranaIcons.Scan,
                                ) {
                                    navigateTopLevel(Destinations.Scan.route)
                                },
                            )
                            if (cartItemCount > 0) {
                                add(
                                    DockAction(
                                        stringResource(R.string.dock_action_bill),
                                        KiranaIcons.Bill,
                                    ) {
                                        showCartSheet =
                                            true
                                    },
                                )
                            }
                        }
                    GlassDock(
                        chrome = chrome,
                        items = navItems,
                        selectedIndex = selectedIndex,
                        onSelect = { index -> navigateTopLevel(topLevelRoutes[index].route) },
                        cartCount = cartItemCount,
                        cartTotal = cartTotal,
                        currency = currency,
                        onOpenCart = { showCartSheet = true },
                        actions = actions,
                        canvas = canvas,
                        navBottom = navBottom,
                        isDark = isDark,
                        accessoryHidden = chrome.sheetOpen,
                    )
                }

                chrome.screenSheet?.let { request ->
                    GlassSheet(
                        onDismissRequest = request.onDismiss,
                        isDark = isDark,
                        origin = request.origin,
                    ) {
                        request.content(this)
                    }
                }

                if (showCartSheet) {
                    CartBottomSheet(onDismissRequest = { showCartSheet = false })
                }
            }
        }
    }
}

/** A destination whose content can take part in shared-element transitions. */
private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable () -> Unit,
) {
    composable(route, arguments = arguments) {
        CompositionLocalProvider(LocalNavAnimatedScope provides this) { content() }
    }
}
