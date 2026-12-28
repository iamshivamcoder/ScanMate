package com.ias.omrscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.screens.AnalyticsScreen
import com.ias.omrscanner.ui.screens.ChangelogScreen
import com.ias.omrscanner.ui.screens.HistoryScreen
import com.ias.omrscanner.ui.screens.HomeScreen
import com.ias.omrscanner.ui.screens.KeysScreen
import com.ias.omrscanner.ui.screens.PdfReportsScreen
import com.ias.omrscanner.ui.screens.PreviewScreen
import com.ias.omrscanner.ui.screens.ResultScreen
import com.ias.omrscanner.ui.screens.ScanScreen
import com.ias.omrscanner.ui.screens.SettingsScreen
import com.ias.omrscanner.ui.theme.OmrScannerTheme

private object Routes {
    const val HOME = "home"
    const val SCAN = "scan"
    const val PREVIEW = "preview"
    const val KEYS = "keys"
    const val PDF_REPORTS = "pdf_reports"
    const val ANALYTICS = "analytics"
    const val HISTORY = "history"
    const val RESULT = "result"
    const val SETTINGS = "settings"
    const val CHANGELOG = "changelog"
}

class MainActivity : ComponentActivity() {
    private val viewModel: OmrViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsState()
            OmrScannerTheme(themeMode = settings.themeMode) {
                val navController = rememberNavController()
                val backStack by navController.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route ?: Routes.HOME
                val showBottomBar = currentRoute in setOf(
                    Routes.HOME, Routes.SCAN, Routes.KEYS, Routes.ANALYTICS, Routes.HISTORY
                )

                val snackbarHostState = remember { SnackbarHostState() }
                val message by viewModel.message.collectAsState()

                LaunchedEffect(message) {
                    val msg = message ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearMessage()
                }

                fun navigateTop(route: String) {
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                NavigationBarItem(
                                    selected = currentRoute == Routes.HOME,
                                    onClick = { navigateTop(Routes.HOME) },
                                    icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                                    label = { Text("Home") }
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.SCAN,
                                    onClick = { navigateTop(Routes.SCAN) },
                                    icon = { Icon(Icons.Rounded.DocumentScanner, contentDescription = "Scan") },
                                    label = { Text("Scan") }
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.KEYS,
                                    onClick = { navigateTop(Routes.KEYS) },
                                    icon = { Icon(Icons.Rounded.Key, contentDescription = "Keys") },
                                    label = { Text("Keys") }
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.ANALYTICS,
                                    onClick = { navigateTop(Routes.ANALYTICS) },
                                    icon = { Icon(Icons.Rounded.BarChart, contentDescription = "Analytics") },
                                    label = { Text("Stats") }
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.HISTORY,
                                    onClick = { navigateTop(Routes.HISTORY) },
                                    icon = { Icon(Icons.Rounded.History, contentDescription = "History") },
                                    label = { Text("History") }
                                )
                            }
                        }
                    }
                ) { padding ->
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.padding(padding)
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                viewModel = viewModel,
                                onStartScan = { navigateTop(Routes.SCAN) },
                                onOpenKeys = { navigateTop(Routes.KEYS) },
                                onOpenPdfReports = { navController.navigate(Routes.PDF_REPORTS) },
                                onOpenAnalytics = { navigateTop(Routes.ANALYTICS) },
                                onOpenHistory = { navigateTop(Routes.HISTORY) },
                                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                onOpenResult = {
                                    navController.navigate(Routes.PREVIEW) { launchSingleTop = true }
                                },
                                onOpenSavedScan = {
                                    navController.navigate(Routes.RESULT) { launchSingleTop = true }
                                }
                            )
                        }
                        composable(Routes.SCAN) {
                            ScanScreen(
                                viewModel = viewModel,
                                onResultReady = {
                                    navController.navigate(Routes.PREVIEW) { launchSingleTop = true }
                                }
                            )
                        }
                        composable(Routes.PREVIEW) {
                            PreviewScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onEvaluated = {
                                    navController.navigate(Routes.RESULT) {
                                        popUpTo(Routes.PREVIEW) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable(Routes.KEYS) {
                            KeysScreen(viewModel = viewModel)
                        }
                        composable(Routes.PDF_REPORTS) {
                            PdfReportsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.ANALYTICS) {
                            AnalyticsScreen(viewModel = viewModel)
                        }
                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                viewModel = viewModel,
                                onOpenScan = {
                                    navController.navigate(Routes.RESULT) { launchSingleTop = true }
                                },
                                onOpenPdfReports = { navController.navigate(Routes.PDF_REPORTS) }
                            )
                        }
                        composable(Routes.RESULT) {
                            ResultScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSavedNavigateHistory = { navigateTop(Routes.HISTORY) }
                            )
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenChangelog = { navController.navigate(Routes.CHANGELOG) },
                                onOpenPdfReports = { navController.navigate(Routes.PDF_REPORTS) }
                            )
                        }
                        composable(Routes.CHANGELOG) {
                            ChangelogScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
