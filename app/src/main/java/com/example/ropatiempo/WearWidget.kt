package com.example.ropatiempo

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.update
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalDateTime
import kotlinx.coroutines.withTimeoutOrNull

private val GarmentKey = ActionParameters.Key<String>("garment")

private class WidgetState(
    val data: AppData,
    val worn: Set<String>,
    val hours: List<HourForecast>?
)

private suspend fun loadState(context: Context): WidgetState {
    val data = AppStorage(context).load()
    val worn = WearState(context).wearing
    val now = LocalDateTime.now()
    val place = placeAt(data, now.toLocalDate(), now.hour)
    val hours = withTimeoutOrNull(10_000) {
        runCatching { weatherFor(place).next24h }.getOrNull()
    }?.filter { !it.dateTime.isBefore(now.withMinute(0)) && it.dateTime.isBefore(now.plusHours(12)) }
    return WidgetState(data, worn, hours)
}

class WearWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val st = loadState(context)
        provideContent { WidgetContent(st) }
    }
}

class WearWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WearWidget()
}

class ToggleWearCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val gid = parameters[GarmentKey] ?: return
        WearState(context).toggle(gid)
        WearWidget().update(context, glanceId)
    }
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WearWidget().update(context, glanceId)
    }
}

private val WHITE = ColorProvider(Color.White)
private val SOFT = ColorProvider(Color(0xFFB0BEC5))
private fun text(size: Int, bold: Boolean = false, c: ColorProvider = WHITE) =
    TextStyle(color = c, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@androidx.compose.runtime.Composable
private fun Icon(g: Garment, size: Int) {
    Image(
        provider = ImageProvider(g.category.iconRes),
        contentDescription = g.name,
        colorFilter = ColorFilter.tint(ColorProvider(Color(g.color))),
        modifier = GlanceModifier.size(size.dp)
    )
}

@androidx.compose.runtime.Composable
private fun WidgetContent(st: WidgetState) {
    val c = st.data.clothing
    val h = st.hours
    val wardrobe = st.data.wardrobe
    Column(
        GlanceModifier.fillMaxSize().background(Color(0xE61E2A32)).cornerRadius(20.dp).padding(10.dp)
    ) {
        // Cabecera: tiempo de las próximas horas (pulsar = actualizar)
        val header = if (h.isNullOrEmpty()) "Sin datos del tiempo · toca para actualizar" else {
            val minF = h.minOf { it.feelsLike }.toInt()
            val maxF = h.maxOf { it.feelsLike }.toInt()
            val rain = h.maxOf { it.rainProbability }
            "🌡 $minF° a $maxF°   ☂ $rain%"
        }
        Text(header, GlanceModifier.fillMaxWidth().clickable(actionRunCallback<RefreshCallback>()), style = text(14, true))
        Spacer(GlanceModifier.height(6.dp))

        if (wardrobe.isEmpty()) {
            Text("Abre RopaTiempo > Configuración > Mi armario y añade tus prendas.", style = text(12, c = SOFT))
            return@Column
        }

        // Lo que llevas puesto: toca para marcar o quitar
        Text("Llevo puesto (toca para cambiar)", style = text(11, c = SOFT))
        val base = wardrobe.filter { !it.category.outer && it.category != GarmentCategory.PARAGUAS }
        base.chunked(5).take(2).forEach { row ->
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                row.forEach { g ->
                    val on = g.id in st.worn
                    Column(
                        GlanceModifier.padding(3.dp).cornerRadius(10.dp)
                            .background(if (on) Color(0x66FFFFFF) else Color(0x1AFFFFFF))
                            .clickable(actionRunCallback<ToggleWearCallback>(actionParametersOf(GarmentKey to g.id))),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(g, 34)
                        Text(g.name.take(9), style = text(9))
                    }
                    Spacer(GlanceModifier.width(4.dp))
                }
            }
        }
        Spacer(GlanceModifier.height(6.dp))

        // Abrigos recomendados
        if (!h.isNullOrEmpty()) {
            val rain = h.maxOf { it.rainProbability }
            val adv = wearAdvice(wardrobe, st.worn, h.minOf { it.feelsLike }, h.maxOf { it.feelsLike }, rain >= c.rainAbove)
            Text("Abrigo recomendado", style = text(11, c = SOFT))
            if (adv.noCoatNeeded) Text("Sin abrigo: con lo puesto vale", style = text(12, true))
            adv.coats.take(3).forEach { ca ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ca.garment, 26)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        "${ca.garment.name} ${ca.fit.text()}" + if (ca.garment.waterproof) " ☔" else "",
                        style = text(12, ca.fit == Fit.IDEAL)
                    )
                }
            }
            if (adv.umbrella) Text("☂️ Lleva paraguas o chubasquero", style = text(12, true))
            adv.rainShoes.firstOrNull()?.let { Text("👟 ${it.name}", style = text(12)) }
        }
    }
}
