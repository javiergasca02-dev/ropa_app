package com.example.ropatiempo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.UUID

// Lista de transportes habituales: casilla por tipo y, si procede, las líneas separadas por comas
@Composable
fun FavoriteTransportsEditor(favorites: List<Transport>, onChange: (List<Transport>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TransportType.values().forEach { type ->
            val mine = favorites.filter { it.type == type }
            val lines = mine.map { it.line }.filter { it.isNotBlank() }.joinToString(", ")
            var text by remember(type, lines) { mutableStateOf(lines) }

            fun rebuild(checked: Boolean, linesText: String) {
                val others = favorites.filter { it.type != type }
                if (!checked) { onChange(others); return }
                val parsed = linesText.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                val items = if (parsed.isEmpty()) {
                    listOf(mine.firstOrNull() ?: Transport(UUID.randomUUID().toString(), type, ""))
                } else parsed.map { l ->
                    mine.firstOrNull { it.line == l } ?: Transport(UUID.randomUUID().toString(), type, l)
                }
                onChange(others + items)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = mine.isNotEmpty(), onCheckedChange = { rebuild(it, text) })
                Text("${type.emoji} ${type.label}")
            }
            if (mine.isNotEmpty() && type.hasLine) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; rebuild(true, it) },
                    label = { Text(type.lineHint()) },
                    modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                    singleLine = true
                )
            }
        }
    }
}

@Composable
fun FavoritesScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Marca los transportes que sueles usar y tus líneas. Se ofrecen al crear rutas.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        FavoriteTransportsEditor(data.favorites) { update(data.copy(favorites = it)) }
    }
}
