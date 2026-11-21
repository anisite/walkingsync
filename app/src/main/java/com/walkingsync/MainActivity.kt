package com.walkingsync

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.walkingsync.ui.AppViewModel
import com.walkingsync.ui.ConnectScreen
import com.walkingsync.ui.Screen
import com.walkingsync.ui.SessionScreen
import com.walkingsync.ui.SummaryScreen
import com.walkingsync.ui.WsTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) vm.ble.startScan()
        else vm.ble.error.value = "Autorise le Bluetooth (appareils à proximité) pour trouver le tapis et la montre."
    }

    private fun requiredPermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            list += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
        return list.toTypedArray()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            WsTheme {
                val screen by vm.screen.collectAsState()
                when (screen) {
                    Screen.Connect -> ConnectScreen(vm, onScan = { permissionLauncher.launch(requiredPermissions()) })
                    Screen.Session -> SessionScreen(vm)
                    Screen.Summary -> SummaryScreen(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "walkingsync" && data.path == "/callback") vm.onStravaRedirect(data)
    }
}
