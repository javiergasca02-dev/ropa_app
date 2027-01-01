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
        "✨" to tr(
            "Generar un conjunto\nEn ✨ Generar conjunto escribe qué vas a hacer («voy a una boda») o elige la ocasión. La app mira el tiempo de ese rato, puntúa las combinaciones de tu armario y te enseña la mejor en su escenario. Toca «Otro» para ver una distinta y «Me lo pongo» para que salga en el widget hasta que acabe el día. Sin tocar nada, el widget usa estas mismas reglas con tu horario: se queda con lo más formal y lo más frío de lo que tengas seguido.",
            "Generate an outfit\nIn ✨ Generate outfit type what you are going to do («a wedding») or pick the occasion. The app checks the weather for that time, scores the combinations in your wardrobe and shows the best one in its setting. Tap «Another» for a different one and «Wear it» to keep it on the widget until the day ends. Otherwise the widget applies the same rules to your schedule: the most formal and coldest of what you have in a row.",
            "Outfit generieren\nUnter ✨ Outfit generieren schreibst du, was du vorhast («eine Hochzeit»), oder wählst den Anlass. Die App prüft das Wetter, bewertet die Kombinationen aus deinem Schrank und zeigt die beste. Mit «Anderes» kommt ein neues, mit «Anziehen» bleibt es bis zum Tagesende im Widget. Sonst nutzt das Widget dieselben Regeln mit deinem Zeitplan: das formellste und kälteste zählt."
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
        "🚪" to tr(
            "A qué hora salir y la alarma\nAl añadir un destino te pregunto si vas en coche o en transporte público. Con eso calculo a qué hora salir de casa para llegar a la hora de tu horario (con margen) y a qué hora poner la alarma (tu tiempo de preparación). En transporte público elijo yo la ruta; si hay dos parecidas te pido que elijas, y si no, uso la más rápida. Lo ves en el widget y en ☰ > Próximo trayecto. Para un día suelto puedes cambiar solo ese día el tiempo de preparación.",
            "When to leave and the alarm\nWhen you add a destination I ask whether you go by car or public transport. With that I work out when to leave home to arrive on time (with margin) and when to set the alarm (your prep time). For public transport I pick the route; if two are similar I ask you to choose, otherwise the fastest is used. You see it in the widget and in ☰ > Next trip. For a single day you can change just that day's prep time.",
            "Abfahrt und Wecker\nBeim Hinzufügen eines Ziels frage ich, ob du mit dem Auto oder öffentlich fährst. Damit berechne ich, wann du losgehen musst, um pünktlich anzukommen (mit Puffer), und wann der Wecker klingeln soll (deine Vorbereitungszeit). Im öffentlichen Verkehr wähle ich die Route; bei zwei ähnlichen frage ich dich, sonst nehme ich die schnellste. Du siehst es im Widget und unter ☰ > Nächste Fahrt."
        ),
        "🔔" to tr(
            "Aviso de retraso\nEn Configuración > Avisos de retraso puedes activar una notificación que solo sale por la mañana si hoy tardas bastante más de lo normal o hay incidencias en tu ruta. Si todo va normal, no molesta.",
            "Delay alert\nIn Settings > Delay alerts you can turn on a notification that only appears in the morning if today takes much longer than usual or there are incidents on your route. If all is normal it stays quiet.",
            "Verspätungswarnung\nUnter Einstellungen > Verspätungswarnungen kannst du eine Benachrichtigung aktivieren, die nur morgens kommt, wenn es heute viel länger dauert oder Störungen auf deiner Route sind."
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
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        items.forEach { (emoji, txt) ->
            val title = txt.substringBefore("\n")
            val body = txt.substringAfter("\n")
            SectionCard(title = "$emoji $title") {
                androidx.compose.material3.Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
