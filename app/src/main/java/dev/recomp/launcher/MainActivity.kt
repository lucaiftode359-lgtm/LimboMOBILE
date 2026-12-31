package dev.recomp.launcher

import android.app.ActivityManager
import android.app.Presentation
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Bundle
import android.view.Choreographer
import android.view.Display
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread

@Composable
fun GlassTile(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.size(190.dp, 120.dp).clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.24f else 0.10f))
            .border(if (focused) 3.dp else 1.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.1f))), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) { Text(label, color = Color.White) }
}

class MainActivity : ComponentActivity(), DisplayManager.DisplayListener, Choreographer.FrameCallback {
    private lateinit var displays: DisplayManager
    private var presentation: Presentation? = null
    private var panel: TextView? = null
    private var settings by mutableStateOf(EngineSettings())
    private var driver by mutableStateOf("")
    private var telemetry by mutableStateOf("")
    private val frames = ArrayDeque<Float>()
    private var last = 0L
    private var shown = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        displays = getSystemService(DisplayManager::class.java)
        Native.setRoot(filesDir.path)
        settings = loadSettings(filesDir)
        saveSettings(filesDir, settings)
        driver = driverInfo(settings.driverId)
        setContent { Home() }
    }

    override fun onStart() {
        super.onStart()
        displays.registerDisplayListener(this, null)
        routeOverlay()
        last = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onStop() {
        Choreographer.getInstance().removeFrameCallback(this)
        displays.unregisterDisplayListener(this)
        closePanel()
        super.onStop()
    }

    override fun onDisplayAdded(displayId: Int) = routeOverlay()
    override fun onDisplayRemoved(displayId: Int) = routeOverlay()
    override fun onDisplayChanged(displayId: Int) = routeOverlay()

    private fun closePanel() {
        presentation?.dismiss()
        presentation = null
        panel = null
    }

    private fun routeOverlay() {
        val second = displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        val target = second.takeIf { settings.overlay != 0 }
        if (presentation?.display?.displayId == target?.displayId) return
        closePanel()
        if (target == null) return
        val p = Presentation(this, target)
        val text = TextView(p.context).apply {
            textSize = 20f
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.BLACK)
            setPadding(32, 32, 32, 32)
        }
        p.setContentView(text)
        runCatching { p.show() }.onSuccess { presentation = p; panel = text }
    }

    override fun doFrame(now: Long) {
        if (last != 0L) frames.addLast((now - last) / 1e6f)
        if (frames.size > 300) frames.removeFirst()
        last = now
        if (now - shown > 500_000_000L && frames.isNotEmpty()) {
            shown = now
            val avg = frames.average()
            val worst = frames.sorted().takeLast(maxOf(1, frames.size / 100)).average()
            val mem = ActivityManager.MemoryInfo()
            getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
            val temp = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val s = presentation?.display
            val screen = s?.let { "\nSchermo 2: ${it.mode.physicalWidth}x${it.mode.physicalHeight} ${it.refreshRate.toInt()} Hz" } ?: ""
            telemetry = "UI: %.0f FPS, 1%% low %.0f, %.1f ms".format(1000 / avg, 1000 / worst, avg) +
                "\nRAM libera ${mem.availMem / 1048576} MB, batteria ${temp / 10f} °C\n$driver$screen"
            panel?.text = telemetry
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun update(s: EngineSettings) {
        settings = s
        saveSettings(filesDir, s)
        routeOverlay()
    }

    private fun <T> next(list: List<T>, current: T) = list[(list.indexOf(current) + 1) % list.size]

    @Composable
    private fun Home() {
        var drivers by remember { mutableStateOf(listDrivers()) }
        var message by remember { mutableStateOf("") }
        var pod by remember { mutableStateOf(false) }
        var tick by remember { mutableStateOf(0) }

        fun select(id: String) {
            resetDriverGuard()
            update(settings.copy(driverId = id))
            driver = driverInfo(id)
        }

        val zip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching { importDriver(uri) }
                    .onSuccess { drivers = listDrivers(); select(it.id) }
                    .onFailure { message = "Driver non importato: ${it.message}" }
            }
        }
        val eboot = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                message = "Importazione in corso..."
                thread {
                    val result = runCatching { importProfile(uri) }.getOrElse { "Errore: ${it.message}" }
                    runOnUiThread { message = result; tick++ }
                }
            }
        }
        val media = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                update(settings.copy(mediaUri = uri.toString()))
            }
        }

        val s = settings
        val active = drivers.firstOrNull { it.id == s.driverId && driver.startsWith("Custom:") }?.name ?: "System"
        val menu: @Composable () -> Unit = {
            DriverMenu(active, drivers, s.driverId,
                onSelect = { select(it) },
                onDelete = {
                    deleteDriver(it)
                    drivers = listDrivers()
                    if (s.driverId == it) select("")
                },
                onAdd = { zip.launch(arrayOf("application/zip")) })
        }

        MaterialTheme(colorScheme = darkColorScheme()) {
            Column(
                Modifier.fillMaxSize()
                    .background(Brush.linearGradient(listOf(Color(0xFF101B3A), Color(0xFF1F5A4A))))
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(driver, color = Color.White)
                if (s.overlay != 1 || presentation == null) Text(telemetry, color = Color.White)
                if (message.isNotEmpty()) Text(message, color = Color.Yellow)
                TileRow {
                    menu()
                    GlassTile(if (pod) "Chiudi impostazioni" else "Impostazioni") { pod = !pod }
                }
                ProfileSwitcher(tick) { tick++ }
                if (pod) {
                    GameSettings(tick)
                    Pod("Grafica / Driver") {
                        TileRow {
                            menu()
                            GlassTile("Limite FPS: ${if (s.fpsCap == 0) "nessuno" else s.fpsCap}") {
                                update(s.copy(fpsCap = next(listOf(30, 40, 60, 90, 120, 144, 0), s.fpsCap)))
                            }
                            GlassTile("Risoluzione: ${s.scale}x") {
                                update(s.copy(scale = next(listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f), s.scale)))
                            }
                            GlassTile("Overlay: ${listOf("principale", "secondario (auto)", "entrambi")[s.overlay]}") {
                                update(s.copy(overlay = (s.overlay + 1) % 3))
                            }
                        }
                    }
                    Pod("Gioco") {
                        GameFiles(s.mediaUri.isNotEmpty(),
                            onEboot = { eboot.launch(arrayOf("*/*")) },
                            onMedia = { media.launch(null) })
                    }
                }
            }
        }
    }
}
