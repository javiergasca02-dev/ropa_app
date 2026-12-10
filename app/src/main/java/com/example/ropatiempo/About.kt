package com.example.ropatiempo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ropatiempo.LText as Text

// Datos de cada servicio que usa la app: nombre, para qué y licencia o condiciones
private val CREDITS = listOf(
    Triple("Open-Meteo", tr("Previsión del tiempo y búsqueda de lugares", "Weather forecast and place search", "Wettervorhersage und Ortssuche"), "CC BY 4.0 · open-meteo.com"),
    Triple("OpenStreetMap / Nominatim", tr("Búsqueda de direcciones", "Address search", "Adresssuche"), "© OpenStreetMap contributors, ODbL · openstreetmap.org/copyright"),
    Triple("OSRM", tr("Rutas y tiempo en coche", "Car routes and times", "Autorouten und Zeiten"), "Datos © OpenStreetMap contributors (ODbL) · project-osrm.org"),
    Triple("Transitous", tr("Búsqueda de transporte público", "Public transport search", "Suche im öffentlichen Verkehr"), "transitous.org · datos abiertos GTFS"),
    Triple("DGT (NAP)", tr("Incidencias de carreteras", "Road incidents", "Straßenmeldungen"), tr("Datos abiertos de la DGT, nap.dgt.es", "DGT open data, nap.dgt.es", "Offene Daten der DGT")),
    Triple("Renfe", tr("Retrasos de Cercanías (tiempo real)", "Commuter rail delays (real time)", "S-Bahn-Verspätungen (Echtzeit)"), tr("Datos abiertos de Renfe", "Renfe open data", "Offene Daten von Renfe")),
    Triple("Consorcio Regional de Transportes de Madrid", tr("Avisos de metro y autobús", "Metro and bus notices", "Metro- und Busmeldungen"), "crtm.es"),
    Triple("Ayuntamiento de Madrid", tr("Cortes de tráfico y agenda de eventos", "Traffic closures and events", "Verkehrssperren und Veranstaltungen"), tr("Datos abiertos, datos.madrid.es", "Open data, datos.madrid.es", "Offene Daten, datos.madrid.es"))
)

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard(title = "🔒 " + tr("Privacidad", "Privacy", "Datenschutz")) {
            Text(tr(
                "Todo lo que configuras (horarios, destinos, ropa, rutas) se guarda solo en tu móvil. No hay cuentas, ni anuncios, ni analíticas, y no se envía nada a ningún servidor mío.",
                "Everything you set up (schedule, places, clothing, routes) is stored only on your phone. There are no accounts, ads or analytics, and nothing is sent to any server of mine.",
                "Alles, was du einstellst (Zeiten, Orte, Kleidung, Routen), bleibt nur auf deinem Handy. Es gibt keine Konten, Werbung oder Analysen."
            ), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text(tr(
                "Para funcionar, la app consulta servicios públicos de Internet (lista abajo) y les envía las coordenadas de tus destinos y, en rutas, de tu casa, para obtener el tiempo, las rutas y las incidencias. No usa tu ubicación GPS.",
                "To work, the app queries public internet services (listed below) and sends them the coordinates of your places and, for routes, your home, to get weather, routes and incidents. It does not use your GPS location.",
                "Die App fragt öffentliche Internetdienste ab (unten) und sendet ihnen die Koordinaten deiner Orte, um Wetter, Routen und Störungen zu erhalten. Dein GPS-Standort wird nicht verwendet."
            ), style = MaterialTheme.typography.bodyMedium)
        }
        SectionCard(title = "📡 " + tr("Fuentes de datos", "Data sources", "Datenquellen")) {
            CREDITS.forEach { (name, use, lic) ->
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(use, style = MaterialTheme.typography.bodyMedium)
                Hint(lic)
                Spacer(Modifier.height(8.dp))
            }
        }
        SectionCard(title = "📄 " + tr("Licencia", "Licence", "Lizenz")) {
            Text(tr(
                "RopaTiempo es software libre y gratuito (licencia MIT). Se ofrece tal cual, sin garantías: las recomendaciones de ropa y los tiempos de viaje son orientativos y pueden fallar. El código está en github.com/javiergasca02-dev/ropa_app",
                "RopaTiempo is free software (MIT licence). It is provided as is, without warranty: clothing advice and travel times are indicative and may be wrong. Source code: github.com/javiergasca02-dev/ropa_app",
                "RopaTiempo ist freie Software (MIT-Lizenz), ohne Gewähr: Empfehlungen und Reisezeiten sind unverbindlich. Quellcode: github.com/javiergasca02-dev/ropa_app"
            ), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}
