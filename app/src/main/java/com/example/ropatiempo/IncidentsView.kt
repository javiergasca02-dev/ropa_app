package com.example.ropatiempo

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        // sin navegador disponible: no se hace nada
    }
}

@Composable
fun TransportStatusSection(data: AppData, start: LocalDateTime) {
    val context = LocalContext.current
    val transports = remember(data) {
        relevantTransports(data, start, start.plusHours(24))
            .filter { it.type.serviceModes().isNotEmpty() }
    }
    var snapshot by remember { mutableStateOf<Result<CrtmSnapshot>?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(transports.isNotEmpty()) {
        if (transports.isNotEmpty()) snapshot = runCatching { crtmSnapshot() }
    }

    if (transports.isNotEmpty()) {
        val result = snapshot
        val snap = result?.getOrNull()

        Column {
            Spacer(Modifier.height(24.dp))
            Text("Incidencias de transporte", style = MaterialTheme.typography.titleLarge)
            if (snap != null) {
                val time = Instant.ofEpochMilli(snap.fetchedAt).atZone(ZoneId.systemDefault()).toLocalTime()
                Text(
                    "Fuente: Consorcio de Transportes de Madrid, comprobado a las " +
                            "${time.hour}:${time.minute.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (result != null && result.isFailure) {
                Text(
                    "No se pudo consultar el Consorcio: ${result.exceptionOrNull()?.message}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(8.dp))

            transports.forEach { t ->
                val r = evaluateIncidents(t, snap) ?: return@forEach
                val hasLine = t.line.isNotBlank()
                val name = t.displayName()
                val risky = r.checked && r.relevant.isNotEmpty()
                val headline = when {
                    result == null -> "⏳ $name: comprobando…"
                    !r.checked -> "❔ $name: no se pudo comprobar ahora"
                    r.relevant.isNotEmpty() && hasLine ->
                        "⚠ $name: ${r.relevant.size} aviso${if (r.relevant.size > 1) "s" else ""} que mencionan tu línea"
                    r.relevant.isNotEmpty() ->
                        "⚠ $name: ${r.relevant.size} aviso${if (r.relevant.size > 1) "s" else ""} en el servicio (pon la línea para filtrar)"
                    r.clear -> "✅ $name: no hay incidencias"
                    r.others.isNotEmpty() ->
                        "✅ $name: ningún aviso menciona tu línea (hay ${r.others.size} más del servicio)"
                    else -> "✅ $name: ningún aviso menciona tu línea (la página tiene otros avisos en el texto)"
                }
                val expandable = r.checked && (r.relevant.isNotEmpty() || r.others.isNotEmpty() || !r.clear)

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = expandable) {
                            expandedId = if (expandedId == t.id) null else t.id
                        }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        headline,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (risky) MaterialTheme.colorScheme.error
                        else androidx.compose.ui.graphics.Color.Unspecified
                    )
                    if (expandedId == t.id) {
                        r.relevant.forEach { n ->
                            Text(
                                "• ${n.title}",
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable(enabled = n.url != null) { n.url?.let { openUrl(context, it) } }
                            )
                        }
                        r.others.forEach { n ->
                            Text(
                                "◦ ${n.title}",
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable(enabled = n.url != null) { n.url?.let { openUrl(context, it) } }
                            )
                        }
                        Text(
                            "Ver la página del Consorcio",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .clickable { openUrl(context, CRTM_PAGE) }
                        )
                    }
                }
            }
        }
    }
}

// Botón de diagnóstico: enseña qué lee la app de cada servicio
@Composable
fun CrtmCheck() {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }

    Column {
        Button(onClick = {
            scope.launch {
                text = "Consultando…"
                text = try {
                    val snapshot = crtmSnapshot(maxAgeMinutes = 0)
                    snapshot.modes.entries.joinToString("\n") { (mode, status) ->
                        "${mode.label}: " + when {
                            status.confirmedClear -> "no hay incidencias"
                            else -> "${status.links.size} aviso(s) enlazados, ${status.lines.size} líneas de texto"
                        }
                    }
                } catch (e: Exception) {
                    "No se pudo leer la página: ${e.message}"
                }
            }
        }) { Text("Comprobar la página del Consorcio") }
        text?.let { Text(it) }
    }
}