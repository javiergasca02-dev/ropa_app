package com.example.ropatiempo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.ropatiempo.ui.theme.RopaTiempoTheme
import java.time.LocalDate
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // Se incrementa cada vez que vuelves a la app (por ejemplo, desde los ajustes del sistema)
    private var resumeTick by mutableStateOf(0)

    // Destino pedido por el widget (ropatiempo://open/TRIP, TRIP_TOMORROW, MAIN, MAIN_INCIDENTS)
    private var openTarget by mutableStateOf<String?>(null)

    private fun readTarget(i: android.content.Intent?) {
        val d = i?.data
        if (d != null && d.scheme == "ropatiempo") openTarget = d.lastPathSegment
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readTarget(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
        WakeScheduler.reconcile(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        readTarget(intent)
        L.load(this)
        val storage = AppStorage(this)
        // Al abrir la app se descartan los cambios temporales que ya han terminado
        val data = storage.load().let { d ->
            d.copy(
                temporaryChanges = d.temporaryChanges.filter { !it.endDate.isBefore(LocalDate.now()) },
                // Limpieza: los transportes sueltos ya no se usan, ahora mandan las rutas
                blocks = d.blocks.map { it.copy(preferredId = null, backupId = null) },
                transports = emptyList()
            )
        }.let { Photos.importCatalog(this, it) }
        storage.save(data) // la primera vez guarda los valores iniciales
        Photos.loadPairs(this)
        // El widget se pone al día con lo que haya cambiado (ropa nueva, ajustes...)
        lifecycleScope.launch { runCatching { WearWidget().updateAll(this@MainActivity) } }

        setContent {
            RopaTiempoTheme {
                var appData by remember { mutableStateOf(data) }
                var screen by remember { mutableStateOf(Screen.MAIN) }
                var detailId by remember { mutableStateOf<String?>(null) }
                var langChosen by remember { mutableStateOf(L.isChosen(this@MainActivity)) }
                var onboarding by remember { mutableStateOf(!Onboarding.isDone(this@MainActivity)) }

                // Pantalla abierta desde un atajo de la principal: al volver atrás se regresa a la principal
                var shortcut by remember { mutableStateOf<Screen?>(null) }
                var tripTomorrow by remember { mutableStateOf(false) }
                var focusIncidents by remember { mutableStateOf(0) }

                // Toque en el widget: abre la pantalla que corresponde
                val target = openTarget
                androidx.compose.runtime.LaunchedEffect(target, onboarding, langChosen) {
                    if (target == null || onboarding || !langChosen) return@LaunchedEffect
                    when (target) {
                        "TRIP", "TRIP_TOMORROW" -> {
                            tripTomorrow = target == "TRIP_TOMORROW"
                            shortcut = Screen.TRIP
                            screen = Screen.TRIP
                        }
                        "GENERATE" -> { shortcut = Screen.GENERATE; screen = Screen.GENERATE }
                        "MAIN_INCIDENTS" -> { shortcut = null; screen = Screen.MAIN; focusIncidents++ }
                        else -> { shortcut = null; screen = Screen.MAIN }
                    }
                    openTarget = null
                }

                // Cada cambio se guarda en el móvil, actualiza la pantalla y reprograma los avisos
                val update: (AppData) -> Unit = {
                    appData = it
                    storage.save(it)
                    WakeScheduler.reconcile(this@MainActivity, it)
                }

                val goBack: () -> Unit = {
                    if (screen == shortcut) {
                        shortcut = null
                        screen = Screen.MAIN
                    } else {
                        screen.parent()?.let { screen = it }
                    }
                }
                val detailPlace = appData.places.firstOrNull { it.id == detailId }

                // El botón Atrás del móvil sube un nivel
                BackHandler(enabled = !onboarding && screen.parent() != null) { goBack() }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    if (!langChosen) {
                        LanguageChooser(
                            onChosen = { L.set(this@MainActivity, it); langChosen = true },
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else if (onboarding) {
                        OnboardingScreen(
                            data = appData,
                            onChange = update,
                            tick = resumeTick,
                            onFinish = {
                                Onboarding.setDone(this@MainActivity, true)
                                screen = Screen.MAIN
                                onboarding = false
                            },
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else {
                        Column(Modifier.padding(innerPadding)) {
                            // Cabecera de cada pantalla
                            when (screen) {
                                Screen.MAIN -> MainHeader(
                                    onManage = { screen = Screen.MANAGE },
                                    onConfig = { screen = Screen.CONFIG },
                                    onTrip = { tripTomorrow = false; screen = Screen.TRIP },
                                    onGuide = { screen = Screen.GUIDE },
                                    onGenerate = { screen = Screen.GENERATE }
                                )
                                Screen.MANAGE -> ScreenHeader(
                                    title = "Destinos",
                                    onBack = goBack,
                                    actionText = "+ Añadir destino",
                                    onAction = { screen = Screen.ADD_DESTINATION }
                                )
                                Screen.PLACE_DETAIL ->
                                    ScreenHeader(detailPlace?.name ?: "Destino", goBack)
                                else -> ScreenHeader(screen.title(), goBack)
                            }

                            // Contenido
                            when (screen) {
                                Screen.MAIN -> TodayScreen(
                                    data = appData,
                                    focusIncidents = focusIncidents,
                                    onOpen = {
                                        shortcut = it
                                        screen = it
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Screen.MANAGE -> ManageDestinationsScreen(
                                    data = appData,
                                    onChange = update,
                                    onOpen = {
                                        detailId = it.id
                                        screen = Screen.PLACE_DETAIL
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Screen.PLACE_DETAIL ->
                                    detailPlace?.let { PlaceDetailScreen(it, Modifier.weight(1f)) }
                                Screen.ADD_DESTINATION -> AddDestinationScreen(
                                    data = appData,
                                    onChange = update,
                                    onPicked = { screen = Screen.MANAGE },
                                    modifier = Modifier.weight(1f)
                                )
                                Screen.CONFIG -> ConfigHome({ screen = it }, Modifier.weight(1f))
                                Screen.CONFIG_SCHEDULE ->
                                    ScheduleScreen(appData, update, Modifier.weight(1f))
                                Screen.CONFIG_CLOTHING ->
                                    ClothingScreen(appData, update, Modifier.weight(1f))
                                Screen.CONFIG_ALERTS ->
                                    AlertsScreen(appData, update, Modifier.weight(1f), resumeTick)
                                Screen.CONFIG_ROUTES ->
                                    RoutesScreen(appData, update, Modifier.weight(1f))
                                Screen.GUIDE -> GuideScreen(Modifier.weight(1f))
                                Screen.GENERATE -> GenerateScreen(appData, Modifier.weight(1f))
                                Screen.TRIP ->
                                    TripScreen(appData, update, Modifier.weight(1f), tomorrow = tripTomorrow)
                                Screen.TRANSIT ->
                                    TransitScreen(appData, update, Modifier.weight(1f))
                                Screen.CONFIG_WARDROBE ->
                                    WardrobeScreen(appData, update, Modifier.weight(1f))
                                Screen.CONFIG_FAVORITES ->
                                    FavoritesScreen(appData, update, Modifier.weight(1f))
                                Screen.ABOUT -> AboutScreen(Modifier.weight(1f))
                                Screen.CONFIG_ADVANCED ->
                                    AdvancedScreen(appData, update, { screen = it }, Modifier.weight(1f), resumeTick)
                            }
                        }
                    }
                }
            }
        }
    }
}
