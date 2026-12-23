package com.chouaibe.simclean

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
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

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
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

    fun setSlotHidden(context: Context, slot: String, hidden: Boolean): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        val current = getBlacklistedSlots(context).toMutableSet()
        if (hidden) {
            current.add(slot.trim())
        } else {
            current.remove(slot.trim())
        }
        val newValue = current.joinToString(",")
        return try {
            Settings.Secure.putString(context.contentResolver, ICON_BLACKLIST_KEY, newValue)
        } catch (_: SecurityException) {
            false
        }
    }

    fun setMobileHidden(context: Context, hidden: Boolean): Boolean {
        return setSlotHidden(context, SLOT_MOBILE, hidden)
    }

    fun resetAll(context: Context): Boolean {
        if (!hasWriteSecureSettings(context)) return false
        return try {
            Settings.Secure.putString(context.contentResolver, ICON_BLACKLIST_KEY, "")
        } catch (_: SecurityException) {
            false
        }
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
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell_grant")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val shell = IShellService.Stub.asInterface(service)
                val exitCode = try {
                    shell.runCommand(
                        "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
                    )
                } catch (e: Exception) {
                    -1
                } finally {
                    try {
                        Shizuku.unbindUserService(args, this, true)
                    } catch (_: Throwable) {
                    }
                }
                if (exitCode == 0 && hasWriteSecureSettings(context)) {
                    onResult(true, "Permission granted via Shizuku!")
                } else {
                    onResult(false, "Shizuku command returned code $exitCode.")
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }

        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            onResult(false, e.message ?: "Failed to bind Shizuku service.")
        }
    }
}
