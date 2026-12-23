package com.chouaibe.simclean

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SimCleanTheme {
                SimCleanScreen()
            }
        }
    }
}

@Composable
fun SimCleanTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimCleanScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember { mutableStateOf(StatusBarManager.canControlStatusBar(context)) }
    var hasSecureSettings by remember { mutableStateOf(StatusBarManager.hasWriteSecureSettings(context)) }
    var blacklistedSlots by remember { mutableStateOf(StatusBarManager.getBlacklistedSlots(context)) }
    var rawBlacklist by remember { mutableStateOf(StatusBarManager.getRawBlacklist(context)) }
    var shizukuInstalled by remember { mutableStateOf(StatusBarManager.isShizukuInstalled(context)) }
    var shizukuRunning by remember { mutableStateOf(StatusBarManager.isShizukuRunning()) }

    var customSlot by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var simList by remember { mutableStateOf<List<StatusBarManager.SimSubscription>>(emptyList()) }
    var simTogglingId by remember { mutableStateOf<Int?>(null) }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    fun refreshState() {
        hasSecureSettings = StatusBarManager.hasWriteSecureSettings(context)
        hasPermission = StatusBarManager.canControlStatusBar(context)
        blacklistedSlots = StatusBarManager.getBlacklistedSlots(context)
        rawBlacklist = StatusBarManager.getRawBlacklist(context)
        shizukuInstalled = StatusBarManager.isShizukuInstalled(context)
        shizukuRunning = StatusBarManager.isShizukuRunning()
        if (shizukuRunning && StatusBarManager.hasShizukuPermission()) {
            StatusBarManager.loadSimsViaShizuku(context) { sims ->
                simList = sims
            }
        }
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, SimCleanTileService::class.java)
            )
        } catch (_: Throwable) {
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val binderListener = Shizuku.OnBinderReceivedListener {
            refreshState()
        }
        val binderDeadListener = Shizuku.OnBinderDeadListener {
            refreshState()
        }
        val shizukuPermListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                statusMessage = "Connecting to Shizuku..."
                StatusBarManager.grantWriteSecureSettingsViaShizuku(context) { _, msg ->
                    statusMessage = msg
                    refreshState()
                }
            } else {
                statusMessage = "Shizuku permission denied."
            }
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(shizukuPermListener)
        } catch (_: Throwable) {
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                Shizuku.removeBinderReceivedListener(binderListener)
                Shizuku.removeBinderDeadListener(binderDeadListener)
                Shizuku.removeRequestPermissionResultListener(shizukuPermListener)
            } catch (_: Throwable) {
            }
        }
    }

    LaunchedEffect(Unit) {
        val info = AppUpdater.checkForUpdate()
        updateInfo = info
        if (info != null &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls())
        ) {
            isDownloadingUpdate = true
            AppUpdater.downloadAndInstall(context, info) { progress ->
                downloadProgress = progress
            }
            isDownloadingUpdate = false
        }
    }

    val adbCommand = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
    val isMobileHidden = StatusBarManager.SLOT_MOBILE in blacklistedSlots

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "SimClean",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Motorola Edge 50 Fusion · v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        refreshState()
                        scope.launch {
                            val info = AppUpdater.checkForUpdate()
                            updateInfo = info
                            Toast.makeText(
                                context,
                                if (info != null) "Update v${info.versionName} available!" else "You're on the latest version",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Update Banner
            AnimatedVisibility(visible = updateInfo != null) {
                updateInfo?.let { update ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Update Available: v${update.versionName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (update.releaseNotes.isNotBlank()) {
                                Text(
                                    text = update.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (isDownloadingUpdate) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Button(
                                    onClick = {
                                        isDownloadingUpdate = true
                                        scope.launch {
                                            val result = AppUpdater.downloadAndInstall(context, update) {
                                                downloadProgress = it
                                            }
                                            isDownloadingUpdate = false
                                            result.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "Update failed",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }
                                ) {
                                    Text("Download & Install")
                                }
                            }
                        }
                    }
                }
            }

            // Permission Setup Card (shown if WRITE_SECURE_SETTINGS not yet granted)
            if (!hasPermission) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "One-Time Permission Setup",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = "Android requires WRITE_SECURE_SETTINGS once so SimClean can hide system status bar icons without root.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )

                        // Option A: Shizuku
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Option 1: Grant via Shizuku (No PC needed)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        !shizukuInstalled -> "Shizuku app not detected. Install Shizuku from Play Store / GitHub, start it with Wireless Debugging, then tap below."
                                        !shizukuRunning -> "Shizuku is installed, but not running yet. Open Shizuku and tap Start via Wireless Debugging."
                                        else -> "Shizuku is running! Tap below to grant permission automatically."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            refreshState()
                                            if (!shizukuRunning) {
                                                val launch = context.packageManager
                                                    .getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                                if (launch != null) {
                                                    context.startActivity(launch)
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "Install Shizuku first or use ADB below",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            } else if (!StatusBarManager.hasShizukuPermission()) {
                                                statusMessage = "Requesting Shizuku permission..."
                                                Shizuku.requestPermission(1001)
                                            } else {
                                                statusMessage = "Connecting to Shizuku..."
                                                StatusBarManager.grantWriteSecureSettingsViaShizuku(
                                                    context
                                                ) { _, msg ->
                                                    statusMessage = msg
                                                    refreshState()
                                                }
                                            }
                                        }
                                    ) {
                                        Text(
                                            when {
                                                !shizukuInstalled -> "Use ADB Below"
                                                !shizukuRunning -> "Open Shizuku"
                                                else -> "Grant via Shizuku"
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Option B: ADB
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Option 2: One-Time ADB Command (PC)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = adbCommand,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(10.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("ADB Command", adbCommand))
                                            Toast.makeText(context, "ADB command copied", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy Command")
                                    }
                                    OutlinedButton(onClick = { refreshState() }) {
                                        Text("Check Again")
                                    }
                                }
                            }
                        }

                        statusMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            } else {
                // Permission Granted Pill
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF1B8A5A),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (hasSecureSettings) {
                                "System status bar control active (both SIMs stay online)"
                            } else {
                                "Active via Shizuku (both SIMs stay online)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Hero Toggle Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isMobileHidden) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMobileHidden) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMobileHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.SimCard,
                                    contentDescription = null,
                                    tint = if (isMobileHidden) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "Hide Dual SIM Icons",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isMobileHidden) "Status bar is clean" else "Dual SIM icons visible",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isMobileHidden,
                            enabled = hasPermission,
                            onCheckedChange = { checked ->
                                StatusBarManager.setMobileHidden(context, checked) {
                                    refreshState()
                                }
                            }
                        )
                    }

                    Text(
                        text = "Hides both SIM 1 & SIM 2 signal icons from the top status bar while keeping both SIMs 100% active for calls, SMS, and 5G/4G data. Swipe down the notification shade anytime to view signal strength.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Individual SIM Control (Choose which SIM to hide/disable)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Individual SIM Control (SIM 1 / SIM 2)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Turn a specific SIM off to hide only its icon while keeping the other SIM visible. Calls/texts on a turned-off SIM are paused until you turn it back on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!shizukuRunning || !StatusBarManager.hasShizukuPermission()) {
                        Text(
                            text = "Start & authorize Shizuku to control individual SIMs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (simList.isEmpty()) {
                        Text(
                            text = "Loading SIMs from system...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        simList.forEachIndexed { index, sim ->
                            val slotLabel = if (sim.slotIndex >= 0) "SIM ${sim.slotIndex + 1}" else "eSIM"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "$slotLabel · ${sim.displayName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (sim.isEnabled) "Active & visible" else "Off & hidden",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = sim.isEnabled,
                                    enabled = simTogglingId == null,
                                    onCheckedChange = { enable ->
                                        simTogglingId = sim.subId
                                        StatusBarManager.setSimEnabledViaShizuku(
                                            context,
                                            sim.subId,
                                            enable
                                        ) { ok, msg ->
                                            simTogglingId = null
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            if (ok) refreshState()
                                        }
                                    }
                                )
                            }
                            if (index < simList.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Settings Tile Tip
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Quick Settings Tile Included",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Swipe down twice -> tap Edit (pencil) -> add \"Hide Dual SIM\" to toggle from anywhere in 1 swipe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Additional Status Bar Icons
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SignalCellularAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Extra Status Bar Icons",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Optionally hide carrier badges like VoLTE or other clutter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val extraSlots = StatusBarManager.knownSlots.filter { !it.isPrimary }
                    extraSlots.forEachIndexed { index, slot ->
                        val checked = slot.key in blacklistedSlots
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = slot.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = slot.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = checked,
                                enabled = hasPermission,
                                onCheckedChange = { hide ->
                                    StatusBarManager.setSlotHidden(context, slot.key, hide) {
                                        refreshState()
                                    }
                                }
                            )
                        }
                        if (index < extraSlots.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }

            // Custom Slot & Reset
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Custom Slot & Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Current icon_blacklist: ${if (rawBlacklist.isBlank()) "(empty — all visible)" else rawBlacklist}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customSlot,
                            onValueChange = { customSlot = it },
                            label = { Text("Custom slot (e.g. volte)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            enabled = hasPermission
                        )
                        Button(
                            onClick = {
                                val trimmed = customSlot.trim()
                                if (trimmed.isNotEmpty()) {
                                    StatusBarManager.setSlotHidden(context, trimmed, true) {
                                        refreshState()
                                    }
                                    customSlot = ""
                                }
                            },
                            enabled = hasPermission && customSlot.isNotBlank()
                        ) {
                            Text("Hide")
                        }
                    }
                    TextButton(
                        onClick = {
                            StatusBarManager.resetAll(context) {
                                refreshState()
                            }
                            Toast.makeText(context, "All status bar icons restored", Toast.LENGTH_SHORT).show()
                        },
                        enabled = hasPermission && blacklistedSlots.isNotEmpty(),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Restore All Status Bar Icons")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
