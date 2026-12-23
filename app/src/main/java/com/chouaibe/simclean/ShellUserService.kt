package com.chouaibe.simclean

import android.os.IBinder
import kotlin.system.exitProcess

class ShellUserService : IShellService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun runCommand(command: String): Int {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            process.waitFor()
        } catch (e: Exception) {
            -1
        }
    }

    override fun runCommandWithOutput(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            "$code|$out"
        } catch (e: Exception) {
            "-1|${e.message}"
        }
    }

    override fun setSimEnabled(subId: Int, enabled: Boolean): String {
        return try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, "isub") as? IBinder
                ?: return "ERR|isub service unavailable"

            val stubClass = Class.forName("com.android.internal.telephony.ISub\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val iSub = asInterface.invoke(null, binder)
                ?: return "ERR|Failed to bind ISub"

            val method = iSub.javaClass.methods.firstOrNull {
                it.name == "setUiccApplicationsEnabled"
            } ?: return "ERR|setUiccApplicationsEnabled not found"

            val params = method.parameterTypes
            when (params.size) {
                2 -> method.invoke(iSub, enabled, subId)
                3 -> method.invoke(iSub, enabled, subId, "com.android.shell")
                else -> return "ERR|Unsupported signature (${params.size} args)"
            }
            "OK|"
        } catch (e: Throwable) {
            val cause = e.cause ?: e
            "ERR|${cause.javaClass.simpleName}: ${cause.message}"
        }
    }
}
