package dev.pranav.applock.core.utils

import android.content.pm.PackageManager
import android.os.Process
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

val pm = SystemServiceHelper.getSystemService("package")
    .let(::ShizukuBinderWrapper)
    .let(android.content.pm.IPackageManager.Stub::asInterface)

fun blockUninstallForUser(packageName: String) {
    pm.setBlockUninstallForUser(packageName, true, Process.myUserHandle().describeContents())
}

fun unblockUninstallForUser(packageName: String) {
    pm.setBlockUninstallForUser(packageName, false, Process.myUserHandle().describeContents())
}

/**
 * True when Shizuku's binder is alive and this app holds its permission,
 * i.e. package-manager calls through Shizuku will succeed.
 */
fun isShizukuReady(): Boolean {
    return try {
        Shizuku.pingBinder() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Exception) {
        false
    }
}

/**
 * Best-effort removal of Shizuku-based uninstall blocks. Returns the
 * package names that could NOT be unblocked (Shizuku not running,
 * permission denied, or a per-call failure).
 */
fun unblockUninstallQuietly(packageNames: Collection<String>): List<String> {
    if (!isShizukuReady()) return packageNames.toList()
    val failed = mutableListOf<String>()
    for (name in packageNames) {
        try {
            unblockUninstallForUser(name)
        } catch (_: Exception) {
            failed.add(name)
        }
    }
    return failed
}

/**
 * Runs a shell command through Shizuku with adb-level privileges and
 * returns (exitCode, combined output), or null when Shizuku is not ready
 * or the call failed. Blocking: call from a background dispatcher.
 */
fun runShizukuShellCommand(command: Array<String>): Pair<Int, String>? {
    return try {
        if (!isShizukuReady()) return null
        val process = Shizuku.newProcess(command, null, null)
        val stdout = process.inputStream.bufferedReader().use { it.readText() }
        val stderr = process.errorStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()
        exitCode to (stdout + stderr)
    } catch (_: Exception) {
        null
    }
}
