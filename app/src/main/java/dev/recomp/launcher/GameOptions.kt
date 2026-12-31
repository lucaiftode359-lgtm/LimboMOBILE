package dev.recomp.launcher

import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

data class Opt(
    val key: String, val label: String, val def: Float, val max: Float = 1f,
    val min: Float = 0f, val choices: List<String> = emptyList(), val section: String = ""
)

private val onOff = listOf("Off", "On")
private val hold = listOf("Tieni premuto", "Attiva/Disattiva")

val GAME_OPTIONS = listOf(
    Opt("renderDistance", "Distanza di rendering", 8f, 32f, 2f, section = "Video e grafica"),
    Opt("simulationDistance", "Distanza di simulazione", 6f, 16f, 4f),
    Opt("graphics", "Grafica", 1f, choices = listOf("Veloce", "Sofisticata", "Favolosa")),
    Opt("smoothLighting", "Illuminazione morbida", 2f, choices = listOf("Off", "Minima", "Massima")),
    Opt("fov", "Campo visivo", 70f, 110f, 30f),
    Opt("dynamicFov", "FOV dinamico", 1f, choices = onOff),
    Opt("viewBobbing", "Oscillazione visuale", 1f, choices = onOff),
    Opt("particles", "Particelle", 0f, choices = listOf("Tutte", "Ridotte", "Minime")),
    Opt("clouds", "Nuvole", 2f, choices = listOf("Off", "Veloci", "Sofisticate")),
    Opt("gamma", "Luminosità %", 50f, 101f),
    Opt("entityShadows", "Ombre entità", 1f, choices = onOff),
    Opt("entityDistance", "Distanza entità %", 100f, 200f, 50f),
    Opt("attackIndicator", "Indicatore attacco", 1f, choices = listOf("Off", "Mirino", "Barra rapida")),
    Opt("guiScale", "Scala interfaccia", 0f, choices = listOf("Auto", "1x", "2x", "3x", "4x"),
        section = "HUD e accessibilità"),
    Opt("showCoordinates", "Coordinate", 0f, choices = onOff),
    Opt("subtitles", "Sottotitoli", 0f, choices = onOff),
    Opt("distortion", "Effetti nausea/portale %", 100f, 100f),
    Opt("sensitivity", "Sensibilità %", 100f, 200f, 1f, section = "Comandi"),
    Opt("autoJump", "Salto automatico", 0f, choices = onOff),
    Opt("toggleSprint", "Scatto", 0f, choices = hold),
    Opt("toggleSneak", "Furtività", 0f, choices = hold),
    Opt("mainHand", "Mano principale", 1f, choices = listOf("Sinistra", "Destra"))
)

@Composable
fun GameSettings(tick: Int) {
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            running = NativeBridge.isGameRunning()
            delay(500)
        }
    }
    val id = remember(tick) { context.activeProfile() }
    val values = remember(tick) {
        val saved = context.readProfile(id).optJSONObject("options")
        mutableStateMapOf<String, Float>().apply {
            GAME_OPTIONS.forEach {
                put(it.key, saved?.optDouble(it.key, it.def.toDouble())?.toFloat() ?: it.def)
            }
        }
    }
    fun push() {
        NativeBridge.syncJavaOptions(FloatArray(GAME_OPTIONS.size) {
            val key = GAME_OPTIONS[it].key
            val v = values.getValue(key)
            if (key == "gamma" && v > 100f) 1000f else v
        })
        if (id.isNotEmpty()) {
            val saved = JSONObject()
            values.forEach { (k, v) -> saved.put(k, v.toDouble()) }
            context.writeProfile(id, context.readProfile(id).put("options", saved))
        }
    }
    if (!running) GlassTile("Anteprima impostazioni gioco") { preview = !preview }
    if (running || preview) Pod("Impostazioni Gioco (Java Style)") {
        if (!running) Text("Anteprima: nessun gioco in esecuzione", color = Color.Yellow)
        GAME_OPTIONS.forEach { o ->
            if (o.section.isNotEmpty()) Text(o.section, color = Color.Cyan)
            val v = values.getValue(o.key)
            if (o.choices.isEmpty()) {
                val shown = if (o.key == "gamma" && v > 100f) "Fullbright (1000%)" else "${v.roundToInt()}"
                Text("${o.label}: $shown", color = Color.White)
                Slider(v, { values[o.key] = it.roundToInt().toFloat() },
                    valueRange = o.min..o.max, onValueChangeFinished = { push() })
            } else {
                TextButton(onClick = {
                    values[o.key] = ((v.toInt() + 1) % o.choices.size).toFloat()
                    push()
                }) {
                    Text("${o.label}: ${o.choices[v.toInt().coerceIn(o.choices.indices)]}", color = Color.White)
                }
            }
        }
    }
}
