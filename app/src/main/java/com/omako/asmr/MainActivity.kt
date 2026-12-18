package com.omako.asmr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.security.AppLockManager
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.core.theme.OmakoTheme
import com.omako.asmr.core.update.AppUpdateManager
import com.omako.asmr.data.repository.FxPresetRepository
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.AudioFxSheet
import com.omako.asmr.ui.components.MiniPlayerBar
import com.omako.asmr.ui.components.PinLockOverlay
import com.omako.asmr.ui.components.TopToastOverlay
import com.omako.asmr.ui.components.rememberTopToastState
import com.omako.asmr.ui.screens.catalog.CatalogFilterBus
import com.omako.asmr.ui.screens.catalog.CatalogFilterEvent
import com.omako.asmr.ui.screens.catalog.CatalogScreen
import com.omako.asmr.ui.screens.detail.WorkDetailScreen
import com.omako.asmr.ui.screens.downloads.DownloadsScreen
import com.omako.asmr.ui.screens.history.HistoryScreen
import com.omako.asmr.ui.screens.player.FullPlayerScreen
import com.omako.asmr.ui.screens.playlists.PlaylistsScreen
import com.omako.asmr.ui.screens.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private sealed class BottomTab(val route: String, val label: String, val icon: ImageVector) {
    data object Catalog : BottomTab("catalog", "Catalog", Icons.Default.Explore)
    data object Offline : BottomTab("offline", "Offline", Icons.Default.Download)
    data object Playlists : BottomTab("playlists", "Playlists", Icons.Default.PlaylistPlay)
    data object History : BottomTab("history", "History", Icons.Default.History)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var playbackController: PlaybackController
    @Inject lateinit var downloadCoordinator: DownloadQueueCoordinator
    @Inject lateinit var fxPresetRepository: FxPresetRepository
    @Inject lateinit var appLockManager: AppLockManager
    @Inject lateinit var catalogFilterBus: CatalogFilterBus
    @Inject lateinit var appUpdateManager: AppUpdateManager

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val config by configRepository.configFlow.collectAsState(initial = AppConfig())
            val isLocked by appLockManager.isLocked.collectAsState()

            OmakoTheme(paletteKey = config.themeKey) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalOmakoPalette.current.bgMain)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    OmakoRootContent(
                        config = config,
                        configRepository = configRepository,
                        playbackController = playbackController,
                        downloadCoordinator = downloadCoordinator,
                        fxPresetRepository = fxPresetRepository,
                        catalogFilterBus = catalogFilterBus,
                        appUpdateManager = appUpdateManager
                    )

                    AnimatedVisibility(
                        visible = isLocked,
                        enter = fadeIn(tween(200)) + scaleIn(initialScale = 1.03f, animationSpec = tween(220)),
                        exit = fadeOut(tween(180))
                    ) {
                        PinLockOverlay(
                            onVerifyPin = { pin -> appLockManager.unlock(pin) },
                            onUnlocked = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OmakoRootContent(
    config: AppConfig,
    configRepository: ConfigRepository,
    playbackController: PlaybackController,
    downloadCoordinator: DownloadQueueCoordinator,
    fxPresetRepository: FxPresetRepository,
    catalogFilterBus: CatalogFilterBus,
    appUpdateManager: AppUpdateManager
) {
    val palette = LocalOmakoPalette.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val playerState by playbackController.state.collectAsState()
    val batchProgress by downloadCoordinator.batchProgress.collectAsState()
    val customPresets by fxPresetRepository.observeCustomPresets().collectAsState(initial = emptyList())

    val topToastState = rememberTopToastState()
    val scope = rememberCoroutineScope()
    val showToast: (String) -> Unit = { msg ->
        topToastState.show(msg)
    }

    LaunchedEffect(Unit) {
        val currentCfg = configRepository.current()
        val now = System.currentTimeMillis()
        val oneDayMs = 24L * 60L * 60L * 1000L
        if (currentCfg.autoCheckUpdate && (now - currentCfg.lastUpdateCheckAt) >= oneDayMs) {
            configRepository.update { it.copy(lastUpdateCheckAt = now) }
            appUpdateManager.checkForUpdate().onSuccess { info ->
                if (info.isUpdateAvailable) {
                    val sha = info.remoteCommitSha?.take(7) ?: info.tagName
                    showToast("Update tersedia ($sha) — buka Settings untuk install")
                }
            }
        }
    }

    var showFullPlayer by remember { mutableStateOf(false) }
    var showFxSheet by remember { mutableStateOf(false) }

    val tabs = listOf(BottomTab.Catalog, BottomTab.Offline, BottomTab.Playlists, BottomTab.History)
    val showBottomBar = tabs.any { it.route == currentRoute }

    if (showFxSheet) {
        AudioFxSheet(
            fxState = playerState.fxState,
            customPresets = customPresets,
            onUpdateFx = { playbackController.updateFxState(it) },
            onApplyPreset = { playbackController.applyFxPreset(it) },
            onSaveCustomPreset = { name ->
                scope.launch {
                    fxPresetRepository.saveCustomPreset(name, playerState.fxState)
                    showToast("Saved FX preset: $name")
                }
            },
            onDeleteCustomPreset = { key ->
                scope.launch {
                    fxPresetRepository.deleteCustomPreset(key)
                    showToast("Deleted preset")
                }
            },
            onReset = { playbackController.resetFx() },
            onDismiss = { showFxSheet = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = palette.bgMain,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = playerState.currentTrack != null && !showFullPlayer,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) + expandVertically(animationSpec = tween(240)) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(200, easing = FastOutSlowInEasing)
                    ) + shrinkVertically(animationSpec = tween(200)) + fadeOut(tween(160))
                ) {
                    MiniPlayerBar(
                        playerState = playerState,
                        blurCovers = config.blurCovers,
                        onTogglePlayPause = { playbackController.togglePlayPause() },
                        onNext = { playbackController.next() },
                        onPrevious = { playbackController.previous() },
                        onOpenFx = { showFxSheet = true },
                        onOpenFullPlayer = { showFullPlayer = true },
                        onDismiss = { playbackController.dismissPlayer() }
                    )
                }

                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    ) + expandVertically(animationSpec = tween(220)) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(200, easing = FastOutSlowInEasing)
                    ) + shrinkVertically(animationSpec = tween(200)) + fadeOut(tween(150))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (batchProgress.activeCount > 0) {
                            LinearProgressIndicator(
                                progress = { (batchProgress.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = palette.accent,
                                trackColor = palette.border
                            )
                        }
                        NavigationBar(
                            containerColor = palette.bgSidebar,
                            contentColor = palette.textPrimary
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(BottomTab.Catalog.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    if (tab == BottomTab.Offline && batchProgress.activeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = palette.accent, contentColor = palette.bgMain) {
                                                    Text("${batchProgress.activeCount}", fontSize = 10.sp)
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary,
                                    indicatorColor = palette.accentDim.copy(alpha = 0.4f)
                                )
                            )
                        }
                    }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val tabIndexMap = remember {
                tabs.mapIndexed { index, tab -> tab.route to index }.toMap()
            }
            NavHost(
                navController = navController,
                startDestination = BottomTab.Catalog.route,
                enterTransition = {
                    val fromIdx = tabIndexMap[initialState.destination.route]
                    val toIdx = tabIndexMap[targetState.destination.route]
                    if (fromIdx != null && toIdx != null) {
                        val dir = if (toIdx >= fromIdx) 1 else -1
                        slideInHorizontally(
                            initialOffsetX = { dir * (it / 16) },
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(200))
                    } else {
                        slideInHorizontally(
                            initialOffsetX = { (it * 0.25f).toInt() },
                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                        ) + scaleIn(
                            initialScale = 0.97f,
                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(240))
                    }
                },
                exitTransition = {
                    val fromIdx = tabIndexMap[initialState.destination.route]
                    val toIdx = tabIndexMap[targetState.destination.route]
                    if (fromIdx != null && toIdx != null) {
                        val dir = if (toIdx >= fromIdx) -1 else 1
                        slideOutHorizontally(
                            targetOffsetX = { dir * (it / 16) },
                            animationSpec = tween(200, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(180))
                    } else {
                        slideOutHorizontally(
                            targetOffsetX = { -(it * 0.08f).toInt() },
                            animationSpec = tween(280, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(200))
                    }
                },
                popEnterTransition = {
                    val fromIdx = tabIndexMap[initialState.destination.route]
                    val toIdx = tabIndexMap[targetState.destination.route]
                    if (fromIdx != null && toIdx != null) {
                        fadeIn(tween(200))
                    } else {
                        slideInHorizontally(
                            initialOffsetX = { -(it * 0.08f).toInt() },
                            animationSpec = tween(280, easing = FastOutSlowInEasing)
                        ) + fadeIn(tween(220))
                    }
                },
                popExitTransition = {
                    val fromIdx = tabIndexMap[initialState.destination.route]
                    val toIdx = tabIndexMap[targetState.destination.route]
                    if (fromIdx != null && toIdx != null) {
                        fadeOut(tween(180))
                    } else {
                        slideOutHorizontally(
                            targetOffsetX = { (it * 0.25f).toInt() },
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) + scaleOut(
                            targetScale = 0.97f,
                            animationSpec = tween(260, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(200))
                    }
                }
            ) {
                composable(BottomTab.Catalog.route) {
                    CatalogScreen(
                        onOpenWork = { workId, offline ->
                            navController.navigate("detail/$workId/$offline")
                        },
                        onOpenSettings = { navController.navigate("settings") },
                        onToast = showToast
                    )
                }

                composable(BottomTab.Offline.route) {
                    DownloadsScreen(
                        onOpenWork = { workId, offline ->
                            navController.navigate("detail/$workId/$offline")
                        },
                        onToast = showToast
                    )
                }

                composable(BottomTab.Playlists.route) {
                    PlaylistsScreen(
                        onOpenWork = { workId, offline ->
                            navController.navigate("detail/$workId/$offline")
                        },
                        onToast = showToast
                    )
                }

                composable(BottomTab.History.route) {
                    HistoryScreen(
                        onOpenWork = { workId, offline ->
                            navController.navigate("detail/$workId/$offline")
                        },
                        onToast = showToast
                    )
                }

                composable(
                    route = "detail/{workId}/{preferOffline}",
                    arguments = listOf(
                        navArgument("workId") { type = NavType.LongType },
                        navArgument("preferOffline") { type = NavType.BoolType }
                    )
                ) { entry ->
                    val workId = entry.arguments?.getLong("workId") ?: 0L
                    val preferOffline = entry.arguments?.getBoolean("preferOffline") ?: false
                    WorkDetailScreen(
                        workId = workId,
                        preferOffline = preferOffline,
                        onBack = { navController.popBackStack() },
                        onFilterCatalogByVa = { va ->
                            catalogFilterBus.send(CatalogFilterEvent.ByVa(va))
                            navController.popBackStack(BottomTab.Catalog.route, inclusive = false)
                        },
                        onFilterCatalogByTag = { tagId ->
                            catalogFilterBus.send(CatalogFilterEvent.ByTagId(tagId))
                            navController.popBackStack(BottomTab.Catalog.route, inclusive = false)
                        },
                        onFilterCatalogByCircle = { circle ->
                            catalogFilterBus.send(CatalogFilterEvent.ByCircle(circle))
                            navController.popBackStack(BottomTab.Catalog.route, inclusive = false)
                        },
                        onToast = showToast
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onToast = showToast
                    )
                }
            }

            AnimatedVisibility(
                visible = showFullPlayer,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(320, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(220)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(200))
            ) {
                FullPlayerScreen(
                    playbackController = playbackController,
                    configRepository = configRepository,
                    onOpenFx = { showFxSheet = true },
                    onOpenWork = { workId, offline ->
                        showFullPlayer = false
                        navController.navigate("detail/$workId/$offline") {
                            launchSingleTop = true
                        }
                    },
                    onClose = { showFullPlayer = false },
                    onToast = showToast
                )
            }
        }
    }

        TopToastOverlay(
            state = topToastState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
