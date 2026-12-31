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

/** overlay: 0 = principale, 1 = secondario, 2 = entrambi. driverId vuoto = System */
data class EngineSettings(
    val scale: Float = 1f, val fpsCap: Int = 60, val vsync: Int = 0, val overlay: Int = 1,
    val driverId: String = "", val mediaUri: String = ""
)

fun loadSettings(dir: File) = runCatching {
    val j = JSONObject(File(dir, "settings.json").readText())
    EngineSettings(j.optDouble("scale", 1.0).toFloat(), j.optInt("fpsCap", 60), j.optInt("vsync"),
        j.optInt("overlay", 1), j.optString("driverId"), j.optString("mediaUri"))
}.getOrDefault(EngineSettings())

fun saveSettings(dir: File, s: EngineSettings) {
    val j = JSONObject().put("scale", s.scale.toDouble()).put("fpsCap", s.fpsCap)
        .put("vsync", s.vsync).put("overlay", s.overlay)
        .put("driverId", s.driverId).put("mediaUri", s.mediaUri)
    File(dir, "settings.json").writeText(j.toString())
    Native.applySettings(s.scale, s.fpsCap, s.vsync)
}

data class GpuDriver(val id: String, val name: String, val library: String)

private fun Context.driversDir() = File(filesDir, "gpu_drivers")

private fun readDriver(dir: File): GpuDriver? = runCatching {
    val j = JSONObject(File(dir, "meta.json").readText())
    val library = File(j.getString("libraryName")).name
    require(File(dir, library).isFile)
    GpuDriver(dir.name, j.optString("name", dir.name) + " " + j.optString("driverVersion"), library)
}.getOrNull()

fun Context.listDrivers(): List<GpuDriver> =
    driversDir().listFiles()?.mapNotNull { readDriver(it) }?.sortedBy { it.name } ?: emptyList()

fun Context.resetDriverGuard() { File(filesDir, "driver_probe").delete() }

fun Context.importDriver(uri: Uri): GpuDriver {
    val dir = File(driversDir(), "drv_${System.currentTimeMillis()}").apply { mkdirs() }
    try {
        val input = contentResolver.openInputStream(uri) ?: error("file non leggibile")
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                // solo il nome file: blocca i percorsi "../"
                File(dir, File(entry.name).name).outputStream().use { zip.copyTo(it) }
            }
        }
        return readDriver(dir) ?: error("meta.json o libreria .so mancante")
    } catch (e: Exception) {
        dir.deleteRecursively()
        throw e
    }
}

fun Context.deleteDriver(id: String) {
    if (id.isNotEmpty()) File(driversDir(), id).deleteRecursively()
}

fun Context.driverInfo(id: String): String {
    val mark = File(filesDir, "driver_probe")
    // se il segnaposto esiste, l'ultima prova e' andata in crash: usa System
    val driver = listDrivers().firstOrNull { it.id == id }?.takeUnless { mark.exists() }
    if (driver != null) mark.createNewFile()
    val dir = driver?.let { File(driversDir(), it.id).path + "/" } ?: ""
    val info = Native.probeDriver(applicationInfo.nativeLibraryDir + "/", dir, driver?.library ?: "")
    if (driver != null) mark.delete()
    return info
}

fun Context.importEboot(uri: Uri): String {
    val input = contentResolver.openInputStream(uri) ?: return "File non leggibile"
    input.use {
        val magic = ByteArray(4)
        var count = 0
        while (count < 4) {
            val n = it.read(magic, count, 4 - count)
            if (n < 0) break
            count += n
        }
        if (!magic.contentEquals(byteArrayOf(0x7F, 0x45, 0x4C, 0x46)))
            return "File non valido: fornisci un eboot.bin in formato ELF, già estratto"
        val out = File(filesDir, "game/eboot.bin").apply { parentFile?.mkdirs() }
        val temp = File(out.path + ".tmp")
        temp.outputStream().use { o -> o.write(magic); it.copyTo(o) }
        check(temp.renameTo(out)) { "salvataggio fallito" }
    }
    return "eboot.bin importato"
}
