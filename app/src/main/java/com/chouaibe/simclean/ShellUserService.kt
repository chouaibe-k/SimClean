package com.chouaibe.simclean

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
}
