package com.kadenzo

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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.kadenzo.ui.AppViewModel
import com.kadenzo.ui.ConnectScreen
import com.kadenzo.ui.Screen
import com.kadenzo.ui.SessionScreen
import com.kadenzo.ui.SummaryScreen
import com.kadenzo.ui.WsTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var scanRequested = false

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) {
            restoreDevices()
            if (scanRequested || !vm.ble.hasSaved()) vm.ble.startScan()
        } else {
            vm.ble.error.value = s(R.string.allow_bluetooth_nearby_devices_to)
        }
        scanRequested = false
    }

    private val healthLauncher = registerForActivityResult(
        androidx.health.connect.client.PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.isNotEmpty()) vm.syncWeightFromHealth()
        else vm.weightSource.value = s(R.string.health_connect_permission_denied)
    }

    /** Bouton « Lire mon poids dans Google Health » : demande l'accès si besoin, puis lit le poids. */
    private fun connectHealth() {
        lifecycleScope.launch {
            when {
                !Graph.health.available -> vm.weightSource.value = s(R.string.health_connect_is_not_available)
                Graph.health.hasAllPermissions() -> vm.syncWeightFromHealth()
                else -> healthLauncher.launch(Graph.health.permissions)
            }
        }
    }

    private fun restoreDevices() = vm.ble.restoreLast(
        withTreadmill = vm.sport.value == com.kadenzo.ui.Sport.Walk,
        withRower = vm.sport.value == com.kadenzo.ui.Sport.Row,
    )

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

    /** Bouton lecture/pause de la fenêtre flottante : même action que le bouton de l'écran de séance. */
    private val pipReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action == ACTION_RUN && vm.screen.value == Screen.Session) vm.toggleRun()
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(pipReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.content.ContextCompat.registerReceiver(
            this, pipReceiver, android.content.IntentFilter(ACTION_RUN), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        handleIntent(intent)
        // Poids automatique : on relit Health Connect à chaque ouverture si l'utilisateur l'a activé.
        if (vm.autoWeightEnabled()) {
            lifecycleScope.launch { if (Graph.health.hasWeightPermission()) vm.syncWeightFromHealth() }
        }
        // Demande les permissions Bluetooth dès l'ouverture (nécessaires aussi pour le service de séance).
        if (requiredPermissions().any { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            permissionLauncher.launch(requiredPermissions())
        } else {
            restoreDevices()   // reconnecte les derniers appareils utilisés
        }
        setContent {
            WsTheme {
                val screen by vm.screen.collectAsState()
                val inPip by vm.inPip.collectAsState()
                androidx.activity.compose.BackHandler(enabled = screen != Screen.Home) { vm.onBack() }
                // Pendant une séance, l'app passe toute seule en fenêtre flottante quand on la quitte (Android 12+).
                val live by vm.recorder.live.collectAsState()
                val tState by vm.ble.treadmillState.collectAsState()
                val belt by vm.ble.beltSpeed.collectAsState()
                val starting by vm.beltStarting.collectAsState()
                val runAction = if (screen == Screen.Session) vm.runAction(live, tState, belt, starting) else null
                androidx.compose.runtime.LaunchedEffect(screen, runAction) { updatePipParams(vm.sessionActive(), runAction) }
                if (inPip) com.kadenzo.ui.PipScreen(vm) else when (screen) {
                    Screen.Connect -> ConnectScreen(
                        vm,
                        onScan = { scanRequested = true; permissionLauncher.launch(requiredPermissions()) },
                        onHealth = { connectHealth() },
                    )
                    Screen.Home -> com.kadenzo.ui.HomeScreen(vm)
                    Screen.RowSetup -> com.kadenzo.ui.RowSetupScreen(vm, onScan = { scanRequested = true; permissionLauncher.launch(requiredPermissions()) })
                    Screen.Profile -> com.kadenzo.ui.ProfileScreen(vm, onHealth = { connectHealth() })
                    Screen.BikeSetup -> com.kadenzo.ui.BikeSetupScreen(vm, onScan = { scanRequested = true; permissionLauncher.launch(requiredPermissions()) })
                    Screen.BikeRide -> com.kadenzo.ui.BikeRideScreen(vm)
                    Screen.BikeSummary -> com.kadenzo.ui.BikeSummaryScreen(vm)
                    Screen.BikeDebug -> com.kadenzo.ui.BikeScreen(vm, onScan = { scanRequested = true; permissionLauncher.launch(requiredPermissions()) })
                    Screen.Session -> SessionScreen(vm)
                    Screen.Summary -> SummaryScreen(vm)
                }
            }
        }
    }

    // ───────── Fenêtre flottante (PiP) ─────────

    /** Bouton de la fenêtre flottante (séance tapis) : pause, reprise ou démarrage du tapis. */
    private fun pipActions(action: AppViewModel.RunAction?): List<android.app.RemoteAction> {
        if (action == null) return emptyList()
        val (icon, title) = when (action) {
            AppViewModel.RunAction.Pause -> R.drawable.ic_pip_pause to s(R.string.pause)
            AppViewModel.RunAction.Resume -> R.drawable.ic_pip_play to s(R.string.resume)
            AppViewModel.RunAction.Start -> R.drawable.ic_pip_play to s(R.string.start)
            AppViewModel.RunAction.Starting -> R.drawable.ic_pip_play to s(R.string.starting)
        }
        val pi = android.app.PendingIntent.getBroadcast(
            this, 0, Intent(ACTION_RUN).setPackage(packageName),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return listOf(android.app.RemoteAction(android.graphics.drawable.Icon.createWithResource(this, icon), title, title, pi))
    }

    private fun pipParams(autoEnter: Boolean, action: AppViewModel.RunAction? = null): android.app.PictureInPictureParams {
        val b = android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).setActions(pipActions(action))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(autoEnter).setSeamlessResizeEnabled(true)
        return b.build()
    }

    private fun updatePipParams(sessionActive: Boolean, action: AppViewModel.RunAction?) {
        if (Build.VERSION.SDK_INT < 26) return
        try { setPictureInPictureParams(pipParams(sessionActive, action)) } catch (_: Exception) { }
    }

    /** Android 8 à 11 : on passe en PiP quand l'utilisateur quitte l'app pendant une séance. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in 26..30 && vm.sessionActive()) {
            val a = if (vm.screen.value == Screen.Session) vm.runAction() else null
            try { enterPictureInPictureMode(pipParams(false, a)) } catch (_: Exception) { }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        vm.inPip.value = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "kadenzo" && data.path == "/callback") vm.onStravaRedirect(data)
    }

    private companion object {
        const val ACTION_RUN = "com.kadenzo.PIP_RUN"
    }
}
