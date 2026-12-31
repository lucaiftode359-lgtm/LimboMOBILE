package dev.recomp.launcher

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

object CrashNative {
    external fun configure(header: String, publicDir: String, privateDir: String)
}

object CrashHandler {
    private fun header() = "Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
        "Android: ${Build.VERSION.RELEASE}\nABI: ${Build.SUPPORTED_ABIS.joinToString()}\n"

    private fun publicDir() = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "LogsPS4")

    private fun privateDir(c: Context) = File(c.getExternalFilesDir(null) ?: c.filesDir, "LogsPS4")

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                write(context, "Crash Kotlin/JVM, thread ${thread.name}\n" +
                    "${header()}\n${error.stackTraceToString()}")
            }
            if (previous != null) previous.uncaughtException(thread, error) else exitProcess(1)
        }
    }

    fun startNative(context: Context) {
        System.loadLibrary("mc_ps4_recomp")
        CrashNative.configure(header(), publicDir().path, privateDir(context).path)
    }

    private fun write(context: Context, report: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val text = "Data: $stamp\n$report\n"
        for (dir in listOf(publicDir(), privateDir(context))) {
            val saved = runCatching {
                dir.mkdirs()
                File(dir, "log_$stamp.txt").writeText(text)
            }.isSuccess
            if (!saved) continue
            runCatching { File(dir, "log.txt").writeText(text) }
            break
        }
    }
}

class App : Application() {
    override fun onCreate() {
        CrashHandler.install(this) // prima di tutto il resto
        super.onCreate()
        CrashHandler.startNative(this)
    }
}
