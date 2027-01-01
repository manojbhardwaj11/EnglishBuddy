package com.englishbuddy.app.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Debug
import java.io.File

data class IntegrityReport(
    val isRooted: Boolean,
    val isDebuggable: Boolean,
    val isDebuggerAttached: Boolean,
    val isEmulator: Boolean
) {
    val hasRiskFlag: Boolean
        get() = isRooted || isDebuggerAttached
}

object RuntimeIntegrityChecker {
    private val knownRootPaths = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su",
        "/system/app/Superuser.apk", "/data/local/xbin/su",
        "/data/local/bin/su", "/system/sd/xbin/su"
    )

    fun evaluate(context: Context): IntegrityReport {
        val isRooted = knownRootPaths.any { File(it).exists() } ||
            (Build.TAGS?.contains("test-keys") == true)

        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val isDebuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val isEmulator = Build.FINGERPRINT.startsWith("generic") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for x86")

        return IntegrityReport(
            isRooted = isRooted,
            isDebuggable = isDebuggable,
            isDebuggerAttached = isDebuggerAttached,
            isEmulator = isEmulator
        )
    }
}
