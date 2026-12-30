package dev.recomp.launcher

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

object Native {
    init { System.loadLibrary("mc_ps4_recomp") }
    external fun setRoot(path: String)
    external fun probeDriver(hookDir: String, driverDir: String, driverName: String): String
    external fun applySettings(scale: Float, fpsCap: Int, vsync: Int)
}

/** overlay: 0 = principale, 1 = secondario (auto), 2 = entrambi */
data class EngineSettings(
    val scale: Float = 1f, val fpsCap: Int = 60, val vsync: Int = 0,
    val overlay: Int = 1, val customDriver: Boolean = false
)

fun loadSettings(dir: File) = runCatching {
    val j = JSONObject(File(dir, "settings.json").readText())
    EngineSettings(j.getDouble("scale").toFloat(), j.getInt("fpsCap"), j.getInt("vsync"),
        j.getInt("overlay"), j.getBoolean("customDriver"))
}.getOrDefault(EngineSettings())

fun saveSettings(dir: File, s: EngineSettings) {
    val j = JSONObject().put("scale", s.scale.toDouble()).put("fpsCap", s.fpsCap)
        .put("vsync", s.vsync).put("overlay", s.overlay).put("customDriver", s.customDriver)
    File(dir, "settings.json").writeText(j.toString())
    Native.applySettings(s.scale, s.fpsCap, s.vsync)
}

fun Context.importEboot(uri: Uri) {
    contentResolver.openInputStream(uri)?.use { input ->
        File(filesDir, "eboot.bin").outputStream().use { input.copyTo(it) }
    }
}

fun Context.importDriver(uri: Uri) {
    val dir = File(filesDir, "driver").apply { deleteRecursively(); mkdirs() }
    ZipInputStream(contentResolver.openInputStream(uri)!!).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            // solo il nome file: blocca i percorsi "../"
            File(dir, File(entry.name).name).outputStream().use { zip.copyTo(it) }
        }
    }
    File(filesDir, "driver_probe").delete()
}

fun Context.driverInfo(custom: Boolean): String {
    val dir = File(filesDir, "driver")
    val mark = File(filesDir, "driver_probe")
    // se il segnaposto esiste, l'ultima prova e' andata in crash: usa il driver di sistema
    val useCustom = custom && !mark.exists()
    val lib = if (useCustom) runCatching {
        JSONObject(File(dir, "meta.json").readText()).getString("libraryName")
    }.getOrDefault("") else ""
    if (useCustom) mark.createNewFile()
    val info = Native.probeDriver(applicationInfo.nativeLibraryDir + "/", dir.path + "/", lib)
    if (useCustom) mark.delete()
    return info
}
