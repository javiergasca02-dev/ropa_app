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

// Mini guía de uso, en los tres idiomas
@Composable
fun GuideScreen(modifier: Modifier = Modifier) {
    val items = listOf(
        "🧍" to tr(
            "El muñeco\nEs lo que te toca llevar en cada momento. Al salir lleva la ropa de ese sitio (trabajo, monte...) con el tiempo de las horas que vas a estar fuera y la vuelta; al volver, ropa cómoda de casa sin abrigo; y a la hora del pijama se pone el pijama, el gorrito y el osito. La carita cambia si hace mucho frío o mucho calor.",
            "The figure\nIt shows what you should wear right now. When you go out it wears the clothes for that place (work, hills...) using the weather for the hours you will be out plus the way back; back home it wears comfortable clothes without a coat; at pyjama time it puts on pyjamas, a nightcap and a teddy bear. The face changes when it is very cold or hot.",
            "Die Figur\nSie zeigt, was du gerade anziehen sollst. Beim Ausgehen trägt sie die Kleidung für den Ort (Arbeit, Berge...) mit dem Wetter für die Stunden draußen und den Rückweg; zu Hause bequeme Kleidung ohne Mantel; zur Schlafenszeit Schlafanzug, Schlafmütze und Teddybär. Das Gesicht ändert sich bei großer Kälte oder Hitze."
        ),
        "👕" to tr(
            "Cambiar la ropa\nA la derecha del muñeco ves la ropa de hoy en dibujo. Toca una prenda para pasar a la siguiente opción (ninguna, fina, gruesa...). En casa o de noche tienes dos botones grandes: «Pasé frío» y «Pasé calor». Corrigen la sensación térmica (el contador del widget lo muestra) y se restablecen en Configuración > Ropa.",
            "Changing clothes\nOn the right of the figure you see today's clothes as a drawing. Tap a garment to go to the next option (none, thin, thick...). At home or at night there are two big buttons: «I was cold» and «I was hot». They correct the feels-like temperature (the widget counter shows it) and are reset in Settings > Clothing.",
            "Kleidung ändern\nRechts neben der Figur siehst du die heutige Kleidung als Bild. Tippe ein Kleidungsstück an, um zur nächsten Option zu wechseln (keine, dünn, dick...). Zu Hause oder nachts gibt es zwei große Schaltflächen: «Mir war kalt» und «Mir war heiß». Sie korrigieren die gefühlte Temperatur (der Zähler im Widget zeigt es) und werden unter Einstellungen > Kleidung zurückgesetzt."
        ),
        "👔" to tr(
            "Mi armario\nEn Configuración > Mi armario marca lo que tienes: fino o grueso. El color es opcional y no hace falta. Desde ahí también añades el widget a la pantalla de inicio.",
            "My wardrobe\nIn Settings > My wardrobe mark what you own: thin or thick. Colour is optional and not required. You also add the widget to the home screen from there.",
            "Mein Kleiderschrank\nMarkiere unter Einstellungen > Mein Kleiderschrank, was du hast: dünn oder dick. Die Farbe ist optional. Dort fügst du auch das Widget zum Startbildschirm hinzu."
        ),
        "🗓" to tr(
            "Tu horario\nEn Configuración > Horarios dices dónde estás cada día y de qué tipo es el sitio (trabajo, ocio, monte). Con trabajo no te recomienda chándal ni camiseta. Puedes definir la hora de despertarte entre semana y en fin de semana: si no hay alarma antes, el widget te avisa. Sin definir, usa tu primera alarma del reloj.",
            "Your schedule\nIn Settings > Schedule you say where you are each day and what kind of place it is (work, leisure, hills). For work it will not suggest a tracksuit or T-shirt. You can set your wake-up time on weekdays and weekends: if there is no alarm before it, the widget warns you. If not set, your first clock alarm is used.",
            "Dein Zeitplan\nUnter Einstellungen > Zeiten sagst du, wo du jeden Tag bist und welche Art Ort es ist (Arbeit, Freizeit, Berge). Bei Arbeit schlägt sie keine Jogginghose oder kein T-Shirt vor. Du kannst die Weckzeit unter der Woche und am Wochenende festlegen: gibt es davor keinen Wecker, warnt dich das Widget. Ohne Angabe wird dein erster Wecker verwendet."
        ),
        "🚦" to tr(
            "Incidencias\nEn la pantalla principal, bajo Incidencias, hay una sección por transporte: 🚆 Cercanías, 🚌 Bus y 🚗 Coche. Solo se muestra lo que se ha podido comprobar de verdad; si algo no se pudo comprobar, lo dice. Para que funcione, crea tus rutas en Configuración > Mis rutas con sus líneas y carreteras. En Cercanías solo se muestra tu sentido.",
            "Incidents\nOn the main screen, under Incidents, there is a section per transport: 🚆 Commuter rail, 🚌 Bus and 🚗 Car. Only what could really be checked is shown; if something could not be checked, it says so. To make it work, create your routes in Settings > My routes with their lines and roads. For commuter rail only your direction is shown.",
            "Störungen\nAuf dem Hauptbildschirm gibt es unter Störungen einen Abschnitt je Verkehrsmittel: 🚆 Nahverkehr, 🚌 Bus und 🚗 Auto. Es wird nur angezeigt, was wirklich geprüft werden konnte; wenn etwas nicht geprüft werden konnte, steht es da. Lege dazu unter Einstellungen > Meine Routen deine Routen mit Linien und Straßen an. Bei Cercanías wird nur deine Richtung gezeigt."
        ),
        "⚠" to tr(
            "Avisos del widget\nAbajo, «Nada que avisar» si todo está bien (y qué se comprobó). Si no, verás lluvia, frío o calor a la vuelta, riesgo en trayectos al aire libre, incidencias o que no tienes alarma.",
            "Widget notices\nAt the bottom, «Nothing to report» if all is well (and what was checked). Otherwise you will see rain, cold or heat on the way back, risk on outdoor trips, incidents or a missing alarm.",
            "Widget-Hinweise\nUnten steht «Nichts zu melden», wenn alles in Ordnung ist (und was geprüft wurde). Sonst siehst du Regen, Kälte oder Hitze auf dem Rückweg, Risiken auf Wegen im Freien, Störungen oder einen fehlenden Wecker."
        ),
        "🔄" to tr(
            "Actualización\nEl widget se refresca solo cuando cambia el momento del día (salir, casa, dormir) y cada pocos minutos. Toca el texto de arriba a la derecha para refrescarlo al instante.",
            "Updating\nThe widget refreshes by itself when the time of day changes (going out, home, bed) and every few minutes. Tap the text at the top right to refresh it immediately.",
            "Aktualisierung\nDas Widget aktualisiert sich selbst, wenn sich der Moment des Tages ändert (ausgehen, zu Hause, schlafen) und alle paar Minuten. Tippe auf den Text oben rechts, um es sofort zu aktualisieren."
        )
    )
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        items.forEach { (emoji, txt) ->
            val title = txt.substringBefore("\n")
            val body = txt.substringAfter("\n")
            androidx.compose.material3.Text("$emoji $title", style = MaterialTheme.typography.titleMedium)
            androidx.compose.material3.Text(body, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(14.dp))
        }
    }
}
