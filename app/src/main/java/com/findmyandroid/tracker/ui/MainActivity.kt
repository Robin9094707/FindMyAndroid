package com.findmyandroid.tracker.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.findmyandroid.tracker.ui.screens.DiagnosticsScreen
import com.findmyandroid.tracker.ui.screens.HomeScreen
import com.findmyandroid.tracker.ui.screens.KeysScreen
import com.findmyandroid.tracker.ui.screens.SafetyScreen
import com.findmyandroid.tracker.ui.screens.SettingsScreen
import com.findmyandroid.tracker.ui.theme.FindMyTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNeededPermissions()
        setContent {
            FindMyTheme {
                AppRoot()
            }
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_ADVERTISE
            perms += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        perms += Manifest.permission.ACCESS_FINE_LOCATION
        permissionLauncher.launch(perms.toTypedArray())
    }
}

private sealed class Dest(val route: String, val label: String) {
    data object Home : Dest("home", "Status")
    data object Diagnostics : Dest("diag", "Diagnose")
    data object Settings : Dest("settings", "Einstellungen")
    data object Keys : Dest("keys", "Schlüssel")
    data object Safety : Dest("safety", "Sicherheit")
}

@Composable
private fun AppRoot(vm: TrackerViewModel = viewModel()) {
    val nav = rememberNavController()
    val items = listOf(Dest.Home, Dest.Diagnostics, Dest.Settings, Dest.Keys, Dest.Safety)
    Scaffold(
        bottomBar = {
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination?.route
            NavigationBar {
                items.forEach { dest ->
                    NavigationBarItem(
                        selected = current == dest.route,
                        onClick = {
                            nav.navigate(dest.route) {
                                popUpTo(Dest.Home.route)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                when (dest) {
                                    Dest.Home -> Icons.Filled.LocationOn
                                    Dest.Diagnostics -> Icons.Filled.Build
                                    Dest.Settings -> Icons.Filled.Settings
                                    Dest.Keys -> Icons.Filled.Key
                                    Dest.Safety -> Icons.Filled.Info
                                }, dest.label
                            )
                        },
                        label = { Text(dest.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Dest.Home.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Dest.Home.route) { HomeScreen(vm) }
            composable(Dest.Diagnostics.route) { DiagnosticsScreen(vm) }
            composable(Dest.Settings.route) { SettingsScreen(vm) }
            composable(Dest.Keys.route) { KeysScreen(vm) }
            composable(Dest.Safety.route) { SafetyScreen() }
        }
    }
}
