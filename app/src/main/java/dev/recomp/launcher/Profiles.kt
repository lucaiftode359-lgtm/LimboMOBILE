package dev.recomp.launcher

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

object NativeBridge {
    init { System.loadLibrary("mc_ps4_recomp") }
    external fun syncJavaOptions(values: FloatArray)
    external fun setActiveGameProfile(ebootPath: String, signature: String, offsets: IntArray): Long
    external fun isGameRunning(): Boolean
}

private val NAMES = listOf("Senza nome", "1.00 Base", "TU19", "TU46", "Aquatic", "1.95", "Custom")

private fun Context.profilesDir() = File(filesDir, "profiles").apply { mkdirs() }

fun Context.listProfiles(): List<String> =
    profilesDir().listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()

fun Context.activeProfile(): String =
    runCatching { File(profilesDir(), "active").readText() }.getOrDefault("")
        .takeIf { it in listProfiles() } ?: listProfiles().firstOrNull() ?: ""

fun Context.selectProfile(id: String) = File(profilesDir(), "active").writeText(id)

fun Context.readProfile(id: String): JSONObject = runCatching {
    JSONObject(File(profilesDir(), "$id/profile.json").readText())
}.getOrDefault(JSONObject())

fun Context.writeProfile(id: String, json: JSONObject) =
    File(profilesDir(), "$id/profile.json").writeText(json.toString(2))

fun Context.importProfile(uri: Uri): String {
    val result = importEboot(uri)
    if (result != "eboot.bin importato") return result
    val source = File(filesDir, "game/eboot.bin")
    val digest = MessageDigest.getInstance("SHA-256")
    source.inputStream().use { input ->
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    val id = digest.digest().joinToString("") { "%02x".format(it) }.take(16)
    val target = File(profilesDir(), "$id/eboot.bin").apply { parentFile?.mkdirs() }
    check(source.renameTo(target)) { "salvataggio fallito" }
    selectProfile(id)
    return "Profilo $id pronto"
}

private fun Context.loadNative(id: String): Long {
    val json = readProfile(id)
    val offsets = json.optJSONObject("offsets")
    val table = IntArray(GAME_OPTIONS.size) { offsets?.optInt(GAME_OPTIONS[it].key, -1) ?: -1 }
    return NativeBridge.setActiveGameProfile(
        File(profilesDir(), "$id/eboot.bin").path, json.optString("signature"), table)
}

@Composable
fun ProfileSwitcher(tick: Int, onChange: () -> Unit) {
    val context = LocalContext.current
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val id = context.activeProfile()
                val input = context.contentResolver.openInputStream(uri) ?: error("illeggibile")
                val extra = JSONObject(input.bufferedReader().use { it.readText() })
                val json = context.readProfile(id)
                json.put("signature", extra.optString("signature"))
                json.put("offsets", extra.optJSONObject("offsets") ?: JSONObject())
                context.writeProfile(id, json)
            }
            onChange()
        }
    }
    val profiles = remember(tick) { context.listProfiles() }
    val active = remember(tick) { context.activeProfile() }
    if (active.isEmpty()) return
    val name = remember(tick) { context.readProfile(active).optString("name", NAMES[0]) }
    val match = remember(tick) { context.loadNative(active) }
    var confirm by remember(active) { mutableStateOf(false) }
    TileRow {
        GlassTile("Update: $name\n${active.take(8)}") {
            context.selectProfile(profiles[(profiles.indexOf(active) + 1) % profiles.size])
            onChange()
        }
        GlassTile("Cambia nome") {
            val next = NAMES[(NAMES.indexOf(name) + 1) % NAMES.size]
            context.writeProfile(active, context.readProfile(active).put("name", next))
            onChange()
        }
        GlassTile("Importa offset (.json)") { importer.launch(arrayOf("*/*")) }
        GlassTile(if (confirm) "Tocca ancora per eliminare" else "Elimina profilo") {
            if (confirm) {
                File(context.filesDir, "profiles/$active").deleteRecursively()
                onChange()
            }
            confirm = !confirm
        }
    }
    Text("Firma AOB: " + when (match) {
        -1L -> "assente o non trovata"
        -2L -> "ambigua"
        else -> "trovata a 0x${match.toString(16)}"
    }, color = Color.White)
}
