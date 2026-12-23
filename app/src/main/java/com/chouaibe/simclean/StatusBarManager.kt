package com.chouaibe.simclean

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

data class StatusBarSlot(
    val key: String,
    val title: String,
    val description: String,
    val isPrimary: Boolean = false
)

object StatusBarManager {

    const val ICON_BLACKLIST_KEY = "icon_blacklist"
    const val SLOT_MOBILE = "mobile"

    private val mainHandler = Handler(Looper.getMainLooper())

    val knownSlots = listOf(
        StatusBarSlot(
            key = "mobile",
            title = "Dual SIM Signal Bars",
            description = "Hides both SIM 1 & SIM 2 signal icons while keeping both SIMs active",
            isPrimary = true
        ),
        StatusBarSlot(
            key = "volte",
            title = "VoLTE / HD Icon",
            description = "Hides VoLTE or HD calling badge on Motorola Hello UI"
        ),
        StatusBarSlot(
            key = "vowifi",
            title = "Wi-Fi Calling Icon",
            description = "Hides VoWiFi indicator when Wi-Fi calling is active"
        ),
        StatusBarSlot(
            key = "ims",
            title = "IMS / Carrier Badge",
            description = "Hides IMS registration icon on some carriers"
        ),
        StatusBarSlot(
            key = "data_saver",
            title = "Data Saver Icon",
            description = "Hides the Data Saver plus icon"
        ),
        StatusBarSlot(
            key = "hotspot",
            title = "Hotspot Icon",
            description = "Hides the Mobile Hotspot icon"
        ),
        StatusBarSlot(
            key = "vpn",
            title = "VPN Icon",
            description = "Hides the VPN key icon"
        ),
        StatusBarSlot(
            key = "nfc",
            title = "NFC Icon",
            description = "Hides the NFC icon"
        ),
        StatusBarSlot(
            key = "bluetooth",
            title = "Bluetooth Icon",
            description = "Hides the Bluetooth status icon"
        ),
        StatusBarSlot(
            key = "wifi",
            title = "Wi-Fi Icon",
            description = "Hides the Wi-Fi signal icon"
        )
    )

data class SimSubscription(
    val subId: Int,
    val slotIndex: Int,
    val displayName: String,
    val isEmbedded: Boolean,
    val isEnabled: Boolean
)

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canControlStatusBar(context: Context): Boolean {
        return hasWriteSecureSettings(context) || (isShizukuRunning() && hasShizukuPermission())
    }

    fun getRawBlacklist(context: Context): String {
        return Settings.Secure.getString(context.contentResolver, ICON_BLACKLIST_KEY).orEmpty()
    }

    fun getBlacklistedSlots(context: Context): Set<String> {
        val raw = getRawBlacklist(context)
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun isSlotHidden(context: Context, slot: String): Boolean {
        return slot in getBlacklistedSlots(context)
    }

    fun isMobileHidden(context: Context): Boolean {
        return isSlotHidden(context, SLOT_MOBILE)
    }

    fun setSlotHidden(
        context: Context,
        slot: String,
        hidden: Boolean,
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        val current = getBlacklistedSlots(context).toMutableSet()
        if (hidden) {
            current.add(slot.trim())
        } else {
            current.remove(slot.trim())
        }
        val newValue = current.joinToString(",")
        return writeBlacklist(context, newValue, onDone)
    }

    fun setMobileHidden(
        context: Context,
        hidden: Boolean,
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        return setSlotHidden(context, SLOT_MOBILE, hidden, onDone)
    }

    fun resetAll(
        context: Context,
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        return writeBlacklist(context, "", onDone)
    }

    private fun writeBlacklist(
        context: Context,
        newValue: String,
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (hasWriteSecureSettings(context)) {
            val ok = try {
                Settings.Secure.putString(context.contentResolver, ICON_BLACKLIST_KEY, newValue)
            } catch (_: SecurityException) {
                false
            }
            onDone?.invoke(ok)
            return ok
        }

        if (isShizukuRunning() && hasShizukuPermission()) {
            val cmd = if (newValue.isEmpty()) {
                "settings delete secure $ICON_BLACKLIST_KEY"
            } else {
                "settings put secure $ICON_BLACKLIST_KEY '$newValue'"
            }
            runShizukuCommand(context, cmd) { code, _ ->
                onDone?.invoke(code == 0)
            }
            return true
        }

        onDone?.invoke(false)
        return false
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun isShizukuRunning(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasShizukuPermission(): Boolean {
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun grantWriteSecureSettingsViaShizuku(
        context: Context,
        onResult: (Boolean, String) -> Unit
    ) {
        if (!isShizukuRunning()) {
            onResult(false, "Shizuku is not running. Open Shizuku and start it first.")
            return
        }
        val cmd =
            "pm grant --user 0 ${context.packageName} android.permission.WRITE_SECURE_SETTINGS || " +
                "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

        runShizukuCommand(context, cmd) { exitCode, output ->
            if (hasWriteSecureSettings(context)) {
                onResult(true, "Permission granted via Shizuku!")
            } else if (isShizukuRunning() && hasShizukuPermission()) {
                onResult(
                    true,
                    "Connected via Shizuku direct mode (pm grant returned $exitCode: $output)."
                )
            } else {
                onResult(false, "Shizuku command failed ($exitCode): $output")
            }
        }
    }

    private fun runShizukuCommand(
        context: Context,
        command: String,
        onComplete: (Int, String) -> Unit
    ) {
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                var code = -1
                var out = ""
                try {
                    val shell = IShellService.Stub.asInterface(service)
                    val raw = shell.runCommandWithOutput(command).orEmpty()
                    val sep = raw.indexOf('|')
                    if (sep > 0) {
                        code = raw.substring(0, sep).toIntOrNull() ?: -1
                        out = raw.substring(sep + 1).trim()
                    } else {
                        out = raw
                    }
                } catch (e: Exception) {
                    out = e.message ?: "Binder error"
                } finally {
                    try {
                        Shizuku.unbindUserService(args, this, true)
                    } catch (_: Throwable) {
                    }
                }
                mainHandler.post { onComplete(code, out) }
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }

        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            mainHandler.post {
                onComplete(-1, e.message ?: "Failed to bind Shizuku service.")
            }
        }
    }

    fun loadSimsViaShizuku(
        context: Context,
        onResult: (List<SimSubscription>) -> Unit
    ) {
        if (!isShizukuRunning() || !hasShizukuPermission()) {
            mainHandler.post { onResult(emptyList()) }
            return
        }
        runShizukuCommand(context, "dumpsys isub") { code, output ->
            if (code != 0 || output.isBlank()) {
                onResult(emptyList())
                return@runShizukuCommand
            }
            val sims = parseDumpsysIsub(output)
            onResult(sims)
        }
    }

    private fun parseDumpsysIsub(output: String): List<SimSubscription> {
        val byId = linkedMapOf<Int, SimSubscription>()
        val idRegex = Regex("""\bid=(\d+)""")
        val slotRegex = Regex("""\bsimSlotIndex=(-?\d+)""")
        val nameRegex = Regex("""\bdisplayName=([^,\}\]]+)""")
        val carrierRegex = Regex("""\bcarrierName=([^,\}\]]+)""")
        val embeddedRegex = Regex("""\bisEmbedded=(true|false)""")
        val uiccRegex = Regex("""\bareUiccApplicationsEnabled=(true|false)""")

        for (line in output.lines()) {
            if (!line.contains("simSlotIndex=")) continue
            val id = idRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val slot = slotRegex.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            val rawName = nameRegex.find(line)?.groupValues?.get(1)?.trim()
                ?.takeIf { it.isNotEmpty() && it != "null" }
                ?: carrierRegex.find(line)?.groupValues?.get(1)?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "null" }
                ?: "SIM ${if (slot >= 0) slot + 1 else id}"
            val embedded = embeddedRegex.find(line)?.groupValues?.get(1) == "true"
            val enabled = uiccRegex.find(line)?.groupValues?.get(1)?.let { it == "true" }
                ?: (slot >= 0)

            // Prefer lines from "All subscription info" / SubscriptionInfoEntity that have full fields
            byId[id] = SimSubscription(
                subId = id,
                slotIndex = slot,
                displayName = rawName,
                isEmbedded = embedded,
                isEnabled = enabled
            )
        }

        return byId.values.sortedWith(
            compareBy<SimSubscription> { if (it.slotIndex >= 0) it.slotIndex else 999 }
                .thenBy { it.subId }
        )
    }

    fun setSimEnabledViaShizuku(
        context: Context,
        subId: Int,
        enabled: Boolean,
        onResult: (Boolean, String) -> Unit
    ) {
        if (!isShizukuRunning() || !hasShizukuPermission()) {
            mainHandler.post { onResult(false, "Shizuku is not running or not authorized.") }
            return
        }
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("sim_toggle")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                var ok = false
                var msg = ""
                try {
                    val shell = IShellService.Stub.asInterface(service)
                    val res = shell.setSimEnabled(subId, enabled).orEmpty()
                    if (res.startsWith("OK")) {
                        ok = true
                        msg = if (enabled) "SIM enabled" else "SIM hidden & disabled"
                    } else {
                        msg = res.removePrefix("ERR|")
                    }
                } catch (e: Exception) {
                    msg = e.message ?: "Binder error"
                } finally {
                    try {
                        Shizuku.unbindUserService(args, this, true)
                    } catch (_: Throwable) {
                    }
                }
                mainHandler.post { onResult(ok, msg) }
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }

        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            mainHandler.post {
                onResult(false, e.message ?: "Failed to bind Shizuku service.")
            }
        }
    }
}
