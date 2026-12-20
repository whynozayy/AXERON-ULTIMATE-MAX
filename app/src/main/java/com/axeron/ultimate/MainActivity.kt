package com.axeron.ultimate

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.axeron.ultimate.ui.AxeronTheme
import com.axeron.ultimate.data.DeviceDetector
import com.axeron.ultimate.data.DeviceProfile
import com.axeron.ultimate.data.GameCatalog
import com.axeron.ultimate.data.GameSession
import com.axeron.ultimate.data.TelemetryRepository
import com.axeron.ultimate.data.TelemetrySnapshot
import com.axeron.ultimate.tracking.TrackingConfig
import com.axeron.ultimate.tracking.GameTrackingService
import com.axeron.ultimate.tracking.SessionStore
import com.axeron.ultimate.tracking.UsageAccess
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AxeronTheme { AxeronRoot() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AxeronRoot() {
    val context = LocalContext.current
    val store = remember { SessionStore(context.applicationContext) }
    val telemetryRepository = remember { TelemetryRepository(context.applicationContext) }
    var profile by remember { mutableStateOf(DeviceDetector.detect(context)) }
    var telemetry by remember { mutableStateOf<TelemetrySnapshot?>(null) }
    var sessions by remember { mutableStateOf(store.recent(80)) }
    var usageAccess by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    var trackerRunning by remember { mutableStateOf(isTrackerFresh(context)) }
    var page by remember { mutableStateOf(0) }
    var statusText by remember { mutableStateOf("Local-only mode. No account or cloud connection.") }
    var importedAxManager by remember { mutableStateOf(context.getSharedPreferences("axeron", Context.MODE_PRIVATE).getString("axmanager_import", null)) }
    var customTargets by remember { mutableStateOf(TrackingConfig.targets(context).drop(GameCatalog.targets.size)) }

    val usageSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        usageAccess = UsageAccess.isGranted(context)
        statusText = if (usageAccess) "Usage Access enabled." else "Usage Access is not enabled."
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        statusText = if (granted) "Notification permission granted." else "Notification permission denied; tracking notification visibility may be limited."
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected JSON file")
                JSONObject(raw)
                context.getSharedPreferences("axeron", Context.MODE_PRIVATE).edit().putString("axmanager_import", raw).apply()
                importedAxManager = raw
                statusText = "AxManager JSON imported locally."
            }.onFailure { statusText = "Import failed: ${it.message ?: "invalid JSON"}" }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val report = buildReportJson(profile, telemetry, sessions, importedAxManager)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(report.toString(2)) }
                ?: error("Unable to write document")
            statusText = "JSON report exported."
        }.onFailure { statusText = "Export failed: ${it.message}" }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) runCatching {
            val csv = buildSessionsCsv(sessions)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                ?: error("Unable to write document")
            statusText = "Session CSV exported."
        }.onFailure { statusText = "CSV export failed: ${it.message}" }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                usageAccess = UsageAccess.isGranted(context)
                trackerRunning = isTrackerFresh(context)
                sessions = store.recent(80)
                profile = DeviceDetector.detect(context)
                customTargets = TrackingConfig.targets(context).drop(GameCatalog.targets.size)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { telemetry = telemetryRepository.capture() }
                .onFailure { statusText = "Telemetry read warning: ${it.message ?: "unavailable"}" }
            trackerRunning = isTrackerFresh(context)
            if (!trackerRunning) {
                val heartbeat = context.getSharedPreferences(GameTrackingService.PREFS, Context.MODE_PRIVATE)
                    .getLong(GameTrackingService.KEY_HEARTBEAT, 0L)
                if (heartbeat > 0L && System.currentTimeMillis() - heartbeat > 20_000L) store.closeDangling(heartbeat)
            }
            sessions = store.recent(80)
            delay(5_000L)
        }
    }

    fun startTracking() {
        if (!usageAccess) {
            usageSettingsLauncher.launch(UsageAccess.settingsIntent())
            statusText = "Enable Usage Access for AXERON, then return to the app."
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching {
            val intent = Intent(context, GameTrackingService::class.java).setAction(GameTrackingService.ACTION_START)
            ContextCompat.startForegroundService(context, intent)
            statusText = "Game tracking started. Keep the persistent notification visible."
        }.onFailure { statusText = "Unable to start tracker: ${it.message}" }
    }

    fun stopTracking() {
        context.startService(Intent(context, GameTrackingService::class.java).setAction(GameTrackingService.ACTION_STOP))
        trackerRunning = false
        statusText = "Tracking stop requested."
    }

    Scaffold(
        containerColor = Color(0xFF08080B),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("AXERON", fontWeight = FontWeight.Black, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.primary)
                        Text("ULTIMATE 5.0.0", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF08080B))
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF121218)) {
                val labels = listOf("Home", "Games", "Device", "Settings")
                val icons = listOf(Icons.Default.Home, Icons.Default.SportsEsports, Icons.Default.Devices, Icons.Default.Settings)
                labels.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = page == index,
                        onClick = { page = index },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        when (page) {
            0 -> DashboardScreen(
                Modifier.padding(padding), profile, telemetry, sessions, trackerRunning, usageAccess,
                statusText,
                onRefresh = { profile = DeviceDetector.detect(context); statusText = "Device profile refreshed." },
                onStart = ::startTracking,
                onStop = ::stopTracking,
                onOpenUsage = { usageSettingsLauncher.launch(UsageAccess.settingsIntent()) }
            )
            1 -> GamesScreen(
                Modifier.padding(padding), context, sessions, usageAccess, trackerRunning,
                onStart = ::startTracking, onStop = ::stopTracking,
                onOpenUsage = { usageSettingsLauncher.launch(UsageAccess.settingsIntent()) },
                onRefresh = { sessions = store.recent(100) },
                onExport = { csvLauncher.launch("axeron-game-sessions.csv") },
                onClear = { store.clearClosed(); sessions = store.recent(80); statusText = "Saved session history cleared; any active session was retained." }
            )
            2 -> DeviceScreen(Modifier.padding(padding), profile, telemetry)
            else -> SettingsScreen(
                Modifier.padding(padding), context, usageAccess, trackerRunning, importedAxManager,
                statusText, customTargets,
                onAddCustomPackage = { packageName ->
                    TrackingConfig.addPackage(context, packageName).fold(
                        onSuccess = { customTargets = TrackingConfig.targets(context).drop(GameCatalog.targets.size); statusText = "Custom package added: $it" },
                        onFailure = { statusText = it.message ?: "Unable to add custom package." }
                    )
                },
                onRemoveCustomPackage = { packageName -> TrackingConfig.removePackage(context, packageName); customTargets = TrackingConfig.targets(context).drop(GameCatalog.targets.size); statusText = "Custom package removed." },
                onImport = { importLauncher.launch(arrayOf("application/json", "text/json", "text/plain")) },
                onExport = { exportLauncher.launch("axeron-device-report.json") },
                onOpenUsage = { usageSettingsLauncher.launch(UsageAccess.settingsIntent()) },
                onStart = ::startTracking, onStop = ::stopTracking
            )
        }
    }
}

@Composable
private fun DashboardScreen(
    modifier: Modifier,
    profile: DeviceProfile,
    telemetry: TelemetrySnapshot?,
    sessions: List<GameSession>,
    trackerRunning: Boolean,
    usageAccess: Boolean,
    statusText: String,
    onRefresh: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenUsage: () -> Unit
) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardBlock {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Gaming Optimizer", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("${profile.manufacturer} ${profile.model} · Android ${profile.androidRelease}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Text(profile.compatibility, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text("SAFE MONITORING", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text("Read-only telemetry. No root required, no game-file changes, no forced CPU/GPU clocks. Game tracking uses Android Usage Access only after you enable it.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        SectionTitle("DEVICE TELEMETRY")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("CPU LOAD", telemetry?.cpuPercent?.let { "${it.toInt()}%" } ?: "—", Modifier.weight(1f))
            MetricCard("RAM AVAILABLE", telemetry?.let { "${it.ramAvailableMb} MB" } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("BATTERY", telemetry?.batteryPercent?.let { "$it%" } ?: "—", Modifier.weight(1f), telemetry?.batteryTemperatureC?.let { "${it}°C" } ?: "Temperature unavailable")
            MetricCard("STORAGE FREE", telemetry?.let { "${it.storageAvailableMb} MB" } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("CPU CORES", profile.cpuCores.toString(), Modifier.weight(1f), profile.primaryAbi)
            MetricCard("THERMAL", telemetry?.thermalStatus ?: "—", Modifier.weight(1f), "Read-only Android thermal API")
        }
        SectionTitle("GAME SESSION TRACKER")
        CardBlock {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(if (trackerRunning) "Tracking service active" else "Tracker stopped", fontWeight = FontWeight.Bold)
                    Text(if (usageAccess) "Usage Access granted" else "Usage Access required", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Text(if (trackerRunning) "ACTIVE" else "IDLE", color = if (trackerRunning) Color(0xFF73D69B) else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trackerRunning) ActionButton("Stop tracking", onStop, Modifier.weight(1f))
                else ActionButton("Start tracking", onStart, Modifier.weight(1f))
                OutlinedButton(onClick = onOpenUsage, modifier = Modifier.weight(1f)) { Text("Usage Access") }
            }
            Text("A persistent notification stays visible while tracking. Time is recorded only while Android reports a selected game in the foreground and the service is running.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        TrackingConfig.targets(LocalContext.current).forEach { target ->
            val recent = sessions.filter { it.packageName in target.packageNames }
            val todayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val total = recent.filter { it.startMs >= todayStart }.sumOf { it.durationMs }
            CardBlock {
                Text(target.label, fontWeight = FontWeight.Bold)
                Text(formatDuration(total), fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("Tracked today · ${recent.size} saved sessions", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text("${installedPackageName(context, target.packageNames) ?: "Not installed or not visible to AXERON"}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                val launchPackage = installedPackageName(context, target.packageNames)
                if (launchPackage != null) {
                    OutlinedButton(onClick = {
                        context.packageManager.getLaunchIntentForPackage(launchPackage)?.let { launchIntent -> context.startActivity(launchIntent) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Launch ${target.label}") }
                }
            }
        }
        ActionButton("Refresh device telemetry", onRefresh)
        Text(statusText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        Text("Local-first · No analytics upload · No account required", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
    }
}

@Composable
private fun GamesScreen(
    modifier: Modifier,
    context: Context,
    sessions: List<GameSession>,
    usageAccess: Boolean,
    trackerRunning: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenUsage: () -> Unit,
    onRefresh: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit
) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("GAMES & SESSION HISTORY")
        CardBlock {
            Text("Monitoring status: ${if (trackerRunning) "Active" else "Stopped"}", fontWeight = FontWeight.Bold)
            Text("Usage Access: ${if (usageAccess) "Granted" else "Not granted"}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trackerRunning) ActionButton("Stop", onStop, Modifier.weight(1f)) else ActionButton("Start", onStart, Modifier.weight(1f))
                OutlinedButton(onClick = onOpenUsage, modifier = Modifier.weight(1f)) { Text("Grant access") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f)) { Text("Refresh") }
            OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.ImportExport, null); Text("Export CSV") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Clear history") }
        }
        if (sessions.isEmpty()) {
            CardBlock { Text("No game sessions recorded yet."); Text("Enable Usage Access, start tracking, then open Roblox or Mobile Legends.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    CardBlock {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(session.gameName, fontWeight = FontWeight.Bold)
                            Text(if (session.endMs == null) "ACTIVE" else if (session.interrupted) "INTERRUPTED" else "SAVED", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                        }
                        Text(formatDuration(session.durationMs), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("${formatDate(session.startMs)} · ${session.packageName}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceScreen(modifier: Modifier, profile: DeviceProfile, telemetry: TelemetrySnapshot?) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("DEVICE IDENTITY")
        CardBlock {
            DeviceRow("Manufacturer", profile.manufacturer)
            DeviceRow("Brand", profile.brand)
            DeviceRow("Model", profile.model)
            DeviceRow("Codename", profile.device)
            DeviceRow("Android", "${profile.androidRelease} (API ${profile.sdkInt})")
            DeviceRow("Security patch", profile.securityPatch)
            DeviceRow("SoC", "${profile.socManufacturer} ${profile.socModel}")
            DeviceRow("Board", profile.board)
            DeviceRow("ABI", profile.supportedAbis.joinToString().ifBlank { "Unknown" })
            DeviceRow("Kernel", profile.kernel)
            DeviceRow("CPU cores", profile.cpuCores.toString())
            DeviceRow("Total RAM", "${profile.totalRamMb} MB")
            DeviceRow("Compatibility", profile.compatibility)
            DeviceRow("Root binary detected", if (profile.rootAvailable) "Present (not used)" else "Not detected")
        }
        SectionTitle("AVAILABLE CAPABILITIES")
        CardBlock {
            if (profile.capabilities.isEmpty()) Text("No optional capabilities detected.")
            profile.capabilities.forEach { Text("• $it", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        }
        SectionTitle("LIVE TELEMETRY")
        CardBlock {
            DeviceRow("CPU", telemetry?.cpuPercent?.let { "${it.toInt()}%" } ?: "Not exposed")
            DeviceRow("RAM available", telemetry?.let { "${it.ramAvailableMb} / ${it.ramTotalMb} MB" } ?: "Not exposed")
            DeviceRow("Battery health", telemetry?.batteryHealth ?: "Not exposed")
            DeviceRow("Battery voltage", telemetry?.batteryVoltageV?.let { "${it} V" } ?: "Not exposed")
            DeviceRow("Charging", telemetry?.let { if (it.charging) "Yes" else "No" } ?: "Not exposed")
            DeviceRow("Thermal status", telemetry?.thermalStatus ?: "Not exposed")
            DeviceRow("RX / TX", telemetry?.let { "${formatBytes(it.rxBytes)} / ${formatBytes(it.txBytes)}" } ?: "Not exposed")
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    context: Context,
    usageAccess: Boolean,
    trackerRunning: Boolean,
    importedAxManager: String?,
    statusText: String,
    customTargets: List<com.axeron.ultimate.data.GameTarget>,
    onAddCustomPackage: (String) -> Unit,
    onRemoveCustomPackage: (String) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onOpenUsage: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    var customPackageInput by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("PERMISSIONS & TRACKING")
        CardBlock {
            DeviceRow("Usage Access", if (usageAccess) "Granted" else "Not granted")
            DeviceRow("Tracking service", if (trackerRunning) "Running" else "Stopped")
            Text("Usage Access lets AXERON detect when selected game apps enter or leave the foreground. Android keeps this permission under Special App Access.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            ActionButton("Open Usage Access settings", onOpenUsage)
            if (trackerRunning) OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("Stop game tracking") }
            else ActionButton("Start game tracking", onStart)
        }
        SectionTitle("CUSTOM APP TRACKING")
        CardBlock {
            Text("Add another app by package name", fontWeight = FontWeight.Bold)
            Text("Custom package tracking uses the same Usage Access events. It does not read private app data. Enter the package ID exactly as provided by the app developer or Android app details.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            OutlinedTextField(
                value = customPackageInput,
                onValueChange = { customPackageInput = it },
                label = { Text("Package name") },
                placeholder = { Text("com.example.game") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            ActionButton("Add package", { onAddCustomPackage(customPackageInput); customPackageInput = "" })
            if (customTargets.isEmpty()) Text("No custom packages added.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            customTargets.forEach { target ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(target.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text(target.packageNames.first(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onRemoveCustomPackage(target.packageNames.first()) }) { Text("Remove") }
                }
            }
        }
        SectionTitle("AXMANAGER OPTIONAL INTEGRATION")
        CardBlock {
            Text("File-based JSON bridge", fontWeight = FontWeight.Bold)
            Text("Import a JSON snapshot exported by an AXERON AxManager plugin, or export this APK's device report for manual transfer. This is an offline file exchange, not a live AxManager IPC connection.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            DeviceRow("Imported snapshot", if (importedAxManager.isNullOrBlank()) "None" else "Available locally")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Text("Import JSON") }
                ActionButton("Export report", onExport, Modifier.weight(1f))
            }
        }
        SectionTitle("PRIVACY & LIMITATIONS")
        CardBlock {
            Text("• No Internet permission is declared.\n• Telemetry and session records stay in app-private storage.\n• No root access is used.\n• Tracking runs only after the user starts it and shows a persistent notification.\n• Vendor battery managers may still stop background work.\n• Some sensor values are not exposed to ordinary apps.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("AXERON ULTIMATE 5.0.0 · min Android 12 (API 31)", fontSize = 11.sp)
            Text(statusText, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CardBlock(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF17171D))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, fontSize = 11.sp)
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier, subtitle: String = "Live sample") {
    Card(modifier, shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF17171D))) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

@Composable
private fun DeviceRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.2f))
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD92E52), contentColor = Color.White)
    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
}

private fun installedPackageName(context: Context, packages: List<String>): String? = packages.firstOrNull { packageName ->
    runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.isSuccess
}

private fun isTrackerFresh(context: Context): Boolean {
    val prefs = context.getSharedPreferences(GameTrackingService.PREFS, Context.MODE_PRIVATE)
    val heartbeat = prefs.getLong(GameTrackingService.KEY_HEARTBEAT, 0L)
    return heartbeat > 0L && System.currentTimeMillis() - heartbeat < 20_000L
}

private fun formatDuration(milliseconds: Long): String {
    val seconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remain = seconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, remain)
}

private fun formatDate(timeMs: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timeMs))
private fun formatBytes(bytes: Long?): String = bytes?.let { String.format(Locale.getDefault(), "%.1f MB", it / 1024.0 / 1024.0) } ?: "Not exposed"

private fun buildReportJson(profile: DeviceProfile, telemetry: TelemetrySnapshot?, sessions: List<GameSession>, imported: String?): JSONObject {
    val device = JSONObject().apply {
        put("manufacturer", profile.manufacturer); put("brand", profile.brand); put("model", profile.model)
        put("device", profile.device); put("androidRelease", profile.androidRelease); put("sdkInt", profile.sdkInt)
        put("securityPatch", profile.securityPatch); put("socManufacturer", profile.socManufacturer); put("socModel", profile.socModel)
        put("abi", JSONArray(profile.supportedAbis)); put("kernel", profile.kernel); put("cpuCores", profile.cpuCores)
        put("ramTotalMb", profile.totalRamMb); put("compatibility", profile.compatibility)
    }
    val metrics = telemetry?.let {
        JSONObject().apply {
            put("capturedAt", it.capturedAt); put("cpuPercent", it.cpuPercent ?: JSONObject.NULL)
            put("ramAvailableMb", it.ramAvailableMb); put("ramTotalMb", it.ramTotalMb)
            put("storageAvailableMb", it.storageAvailableMb); put("storageTotalMb", it.storageTotalMb)
            put("batteryPercent", it.batteryPercent ?: JSONObject.NULL); put("batteryTemperatureC", it.batteryTemperatureC ?: JSONObject.NULL)
            put("batteryVoltageV", it.batteryVoltageV ?: JSONObject.NULL); put("batteryCurrentMa", it.batteryCurrentMa ?: JSONObject.NULL)
            put("batteryHealth", it.batteryHealth); put("charging", it.charging); put("thermalStatus", it.thermalStatus)
            put("rxBytes", it.rxBytes ?: JSONObject.NULL); put("txBytes", it.txBytes ?: JSONObject.NULL)
        }
    } ?: JSONObject()
    val history = JSONArray().apply {
        sessions.forEach { put(JSONObject().apply {
            put("game", it.gameName); put("package", it.packageName); put("startMs", it.startMs)
            put("endMs", it.endMs ?: JSONObject.NULL); put("durationMs", it.durationMs); put("interrupted", it.interrupted)
        }) }
    }
    return JSONObject().apply {
        put("schema", "axeron.snapshot.v1"); put("appVersion", "5.0.0"); put("capturedAt", System.currentTimeMillis())
        put("device", device); put("telemetry", metrics); put("sessions", history)
        if (!imported.isNullOrBlank()) put("axmanagerImportedSnapshot", JSONObject(imported))
    }
}

private fun buildSessionsCsv(sessions: List<GameSession>): String = buildString {
    appendLine("game,package,start_iso,end_iso,duration_seconds,interrupted")
    sessions.asReversed().forEach { session ->
        val start = formatDate(session.startMs)
        val end = session.endMs?.let(::formatDate) ?: "active"
        appendLine("\"${session.gameName}\",\"${session.packageName}\",\"$start\",\"$end\",${session.durationMs / 1000},${session.interrupted}")
    }
}
