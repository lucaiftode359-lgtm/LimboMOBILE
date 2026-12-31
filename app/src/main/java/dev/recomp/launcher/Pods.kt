package dev.recomp.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
fun Pod(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, color = Color.White)
        content()
    }
}

@Composable
fun DriverMenu(
    active: String, drivers: List<GpuDriver>, selected: String,
    onSelect: (String) -> Unit, onDelete: (String) -> Unit, onAdd: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassTile("Drivers ($active)") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (selected.isEmpty()) "✓ System" else "System") },
                onClick = { open = false; onSelect("") })
            drivers.forEach { d ->
                DropdownMenuItem(
                    text = { Text(if (d.id == selected) "✓ ${d.name}" else d.name) },
                    onClick = { open = false; onSelect(d.id) },
                    trailingIcon = {
                        TextButton(onClick = { open = false; onDelete(d.id) }) { Text("Elimina") }
                    })
            }
            DropdownMenuItem(
                text = { Text("+ Aggiungi driver (.zip)") },
                onClick = { open = false; onAdd() })
        }
    }
}

@Composable
fun GameFiles(hasMedia: Boolean, onEboot: () -> Unit, onMedia: () -> Unit) {
    TileRow {
        GlassTile("Seleziona eboot.bin (ELF)", onEboot)
        Text(
            "Nota: questo progetto non include né distribuisce file protetti da copyright o copie illegali. " +
                "È necessario fornire il proprio dump decriptato (ELF) estratto legalmente dalla propria copia del gioco.",
            color = Color.White, modifier = Modifier.width(280.dp))
        GlassTile(if (hasMedia) "Common/Media ✓" else "Seleziona Common/Media", onMedia)
    }
}
