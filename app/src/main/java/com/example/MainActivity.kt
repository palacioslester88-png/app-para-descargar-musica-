package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.SonoraViewModel
import com.example.ui.components.QualityInspectorSheet
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted

enum class SonoraDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    EXPLORE("explore", R.string.nav_explore, Icons.Filled.Search, Icons.Outlined.Search, "nav_explore"),
    QUEUE("queue", R.string.nav_queue, Icons.Filled.Downloading, Icons.Outlined.Downloading, "nav_queue"),
    HISTORY("history", R.string.nav_history, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_history"),
    SOURCES("sources", R.string.nav_sources, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_sources")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        setContent {
            SonoraTheme {
                SonoraApp()
            }
        }
    }
}

@Composable
fun SonoraApp(viewModel: SonoraViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SonoraDestination.EXPLORE.route

    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val queueTasks by viewModel.queueTasks.collectAsStateWithLifecycle()
    val historyTasks by viewModel.completedHistory.collectAsStateWithLifecycle()
    val inspectedTrack by viewModel.inspectedTrack.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val activeQueueBadge = remember(queueTasks) {
        queueTasks.count { !it.status.isTerminal }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navigateTo: (SonoraDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        SonoraDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        activeQueueCount = activeQueueBadge
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        SonoraDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    NavIconWithBadge(
                                        dest = dest,
                                        selected = selected,
                                        activeQueueCount = activeQueueBadge
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = SonoraDestination.EXPLORE.route
                    ) {
                        composable(SonoraDestination.EXPLORE.route) {
                            ExploreScreen(
                                query = query,
                                searchState = searchState,
                                settings = settings,
                                onQueryChange = viewModel::onQueryChanged,
                                onSearch = viewModel::executeSearch,
                                onToggleAutoMaxQuality = viewModel::setAutoMaxQuality,
                                onQuickDownloadMax = { track -> viewModel.downloadTrack(track) },
                                onInspectTrack = viewModel::openQualityInspector
                            )
                        }
                        composable(SonoraDestination.QUEUE.route) {
                            QueueScreen(
                                tasks = queueTasks,
                                settings = settings,
                                onCancelTask = viewModel::cancelDownload,
                                onRetryTask = viewModel::retryDownload,
                                onDeleteTask = viewModel::deleteDownload,
                                onClearFinished = viewModel::clearFinishedQueue,
                                onNavigateToExplore = { navigateTo(SonoraDestination.EXPLORE) }
                            )
                        }
                        composable(SonoraDestination.HISTORY.route) {
                            HistoryScreen(
                                historyTasks = historyTasks,
                                onDeleteEntry = viewModel::deleteDownload,
                                onShowMessage = viewModel::showToastMessage,
                                onNavigateToExplore = { navigateTo(SonoraDestination.EXPLORE) }
                            )
                        }
                        composable(SonoraDestination.SOURCES.route) {
                            SettingsScreen(
                                settings = settings,
                                onAutoMaxQualityChange = viewModel::setAutoMaxQuality,
                                onPreferredCodecChange = viewModel::setPreferredLosslessCodec,
                                onEmbedMetadataChange = viewModel::setEmbedMetadataAndCover,
                                onMaxConcurrentChange = viewModel::setMaxConcurrentDownloads,
                                onAutoRetryChange = viewModel::setAutoRetryCount,
                                onSaveTemplate = viewModel::setFolderTemplate,
                                onSaveCustomServer = viewModel::saveCustomServer,
                                onSaveJamendoClientId = viewModel::saveJamendoClientId,
                                onAcknowledgeResponsibleUse = viewModel::acknowledgeResponsibleUse
                            )
                        }
                    }
                }
            }
        }
    }

    val currentInspected = inspectedTrack
    if (currentInspected != null) {
        QualityInspectorSheet(
            track = currentInspected,
            settings = settings,
            onDismiss = viewModel::closeQualityInspector,
            onConfirmDownload = { editedMetadata, chosenFormat ->
                viewModel.downloadTrack(
                    track = currentInspected,
                    editedMetadata = editedMetadata,
                    manualQuality = chosenFormat
                )
            }
        )
    }
}

@Composable
private fun NavIconWithBadge(
    dest: SonoraDestination,
    selected: Boolean,
    activeQueueCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    val desc = stringResource(dest.labelRes)
    if (dest == SonoraDestination.QUEUE && activeQueueCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = ElectricCyan, contentColor = ObsidianBackground) {
                    Text(activeQueueCount.toString())
                }
            }
        ) {
            Icon(icon, contentDescription = desc)
        }
    } else {
        Icon(icon, contentDescription = desc)
    }
}
