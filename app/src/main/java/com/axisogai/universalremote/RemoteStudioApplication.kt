package com.axisogai.universalremote

import android.app.Application
import android.os.Build
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

/**
 * Persists uncaught exceptions so startup crashes can be shared on the next launch,
 * without requiring ADB or a computer.
 */
class RemoteStudioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val stack = StringWriter().also { writer ->
                    PrintWriter(writer).use { error.printStackTrace(it) }
                }.toString()
                val report = buildString {
                    appendLine("Universal Remote Studio — crash report")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine("Android API: ${Build.VERSION.SDK_INT}")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    append(stack)
                }
                File(filesDir, CrashReportStore.FILE_NAME).writeText(report, Charsets.UTF_8)
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }
}

internal object CrashReportStore {
    const val FILE_NAME = "last_crash_report.txt"

    fun read(context: android.content.Context): String? =
        runCatching {
            File(context.filesDir, FILE_NAME)
                .takeIf { it.isFile && it.length() in 1L..1_000_000L }
                ?.readText(Charsets.UTF_8)
        }.getOrNull()

    fun clear(context: android.content.Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
