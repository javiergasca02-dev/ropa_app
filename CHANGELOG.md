# Historial de versiones de RopaTiempo ("¿Qué me pongo?")

Cada versión indica lo que cambia y lo que queda pendiente en ese momento.
Las versiones se publican en https://github.com/javiergasca02-dev/ropa_app/releases con el APK adjunto.

## [0.1.0] - 2026-12-09
Reconstrucción completa de la app en el repositorio.
- Proyecto Android (Kotlin + Jetpack Compose), compilación automática en GitHub Actions.
- Tiempo por destino (Open-Meteo), horarios, viajes puntuales, rutas manuales y automáticas (OSRM).
- Incidencias: DGT, Consorcio de Transportes y retrasos de Cercanías en tiempo real (Renfe).
- Notificación de la mañana con la alarma del reloj, asistente de bienvenida de 7 pasos.
Pendiente: probar todo en el móvil.

## [0.2.0] - 2026-12-09
- Hora final de recomendación por tipo de día (21:00 entre semana, 22:00 fines de semana).
- Pantalla "Próximo trayecto": llegada estimada en coche, tiempo en destino, lluvia e incidencias.
- Búsqueda de transporte público por estaciones (Metro, Cercanías, metro ligero) sin transbordos.
- Idiomas es/en/de con banderas (traducción parcial), icono nuevo y nombre "¿Qué me pongo?".
Pendiente: traducir el resto de textos.

## [0.3.0] - 2026-12-09
- "Mi armario" por categorías y grosor, tipo de sitio en los horarios (trabajo, ocio, deporte).
- Widget con muñeco vestido por pasos, recomendación de abrigo e incidencias.
- La notificación pasa a ser opcional (desactivada por defecto).
Pendiente: simplificar el widget y la app.

## [1.9.0] - 2027-01-01

### Añadido
- **Favoritos**: guarda un conjunto desde el generador o desde la pantalla principal. Aparecen en «Tus favoritos»; al tocar uno se monta con el abrigo que pida el tiempo.
- **Mes de prueba**: durante 30 días se va rotando la ropa para probar conjuntos distintos. Después salen primero los favoritos. Se puede terminar antes o empezar otro.

### Cambiado
- Una camisa, camiseta o polo no vuelve a recomendarse hasta pasados diez días, para dar tiempo a lavarla. Pantalones, jerséis, sudaderas y calzado sí se repiten. Si no queda ninguna limpia, sale la que lleva más días y se avisa.
- En el widget, al tocar la prenda de arriba solo se pasa por las limpias, y se apunta la que dejas puesta.
- Al volver a casa se mantiene la ropa del día si sirve, sin gastar otra camisa.

## [1.8.0] - 2027-01-01

### Añadido
- **Generar conjunto**: escribe qué vas a hacer («voy a una boda», «ceno con mi novia») o elige entre 17 ocasiones, y la app monta un conjunto con tu ropa y el tiempo de ese rato. Cada ocasión tiene su escenario. «Generar otro» da uno distinto.
- «Me lo pongo» lleva ese conjunto al widget para hoy o para mañana (cambio de planes), y se puede volver a lo automático cuando quieras.
- «Probar otro tiempo»: para ver qué recomendaría con frío, calor o lluvia.
- El conjunto se ve montado con las fotos de tus prendas: cuello de la camisa por dentro del jersey, chaleco bajo la americana y calzado a juego. También en el widget (se puede volver al muñeco en Mi armario).
- Botón «Otro» en el widget para cambiar de conjunto sin abrir la app.
- Toda la ropa nueva en el catálogo: pantalones, chaquetas, jerséis, sudaderas, polos, camisetas, deporte y calzado.
- Chalecos, americanas y zapatos como tipos de prenda; usos de gimnasio, correr, rugby, en casa, fin de semana y traje.

### Cambiado
- Un solo recomendador para el widget, la pantalla de hoy, el aviso de mañana y el generador. Si encadenas planes, se queda con lo más formal y lo más abrigado del día; el deporte va aparte, en la mochila.
- En el horario eliges qué vas a hacer, no solo el tipo de sitio.
- Procura no repetir lo que te has puesto en los últimos días.
- Traje los días 24, 25 y 31 de diciembre, en bodas y en eventos.
- Al actualizar la app, la ropa nueva y el widget se ponen al día solos.

## [1.7.2] - 2027-01-01
Tu ropa real en la app.
- Catálogo: 22 camisas y 14 pantalones sacados de fotos reales, sobre fondo blanco y con el tono medido en la tela. Sustituyen a los 4 dibujos anteriores. Se añaden solos al abrir la app; si borras uno, no vuelve a aparecer.
- Mangas: la camisa sale con manga larga si llevas jersey o sudadera encima, y con las mangas dobladas si va sola o solo con abrigo. Las de catering y la de traje, siempre largas.
- Ocasiones de cada prenda (día a día, trabajo, trabajo a veces, catering, eventos, monte, playa) y "Solo con calor", editables en la ficha de Mi armario. Las prendas de verano solo salen con 20° o más de sensación.
- Nuevos tipos de sitio en los horarios: Catering, Evento / salida formal y Playa.
- Fuera del trabajo también salen camisas y polos, no solo camisetas, y las prendas rotan más de un día a otro.
- Aviso en "Tu conjunto ahora" cuando el pantalón deja ver el calcetín.
Pendiente: probar en el móvil; faltan camisetas, polos, jerséis, abrigos, cortos y calzado.

## [1.7.1] - 2026-01-01
- Catálogo: primeras 4 camisas redibujadas sobre fondo blanco (Cloking salvia, La Pinta rosa, Ralph Lauren rosa oxford, Cloking azul vaquera), marcadas para trabajo. Se importan solas al abrir la app.
- tools/catalogo/camisas.py: generador de las ilustraciones (para añadir más prendas con el mismo estilo).

## [1.7.0] - 2026-12-31
Armario con fotos.
- Mi armario > "Añadir con fotos": eliges varias fotos; la app recorta cada prenda, la pone sobre fondo blanco con sombra suave y detecta color principal y secundario y, si puede, el tipo. Todo en el móvil; la foto original no se guarda. Las prendas nuevas salen marcadas en naranja hasta que las revisas.
- Ficha de cada prenda: tipo, grosor, para qué sirve (deporte / casual / trabajo), si aguanta la lluvia, color principal y secundario.
- Conjuntos: en el trabajo no sale ropa de deporte (ni de trabajo haciendo deporte); los colores se eligen para que combinen (neutros con todo, evita choques entre colores vivos) y con lluvia se prefieren prendas impermeables.
- Las fotos se ven en el armario, en una tarjeta "Tu conjunto ahora" de la pantalla principal y en el resumen del widget.
- Catálogo incluido en la app: si existe assets/catalog/catalog.json se importa al abrir (para prendas preparadas aparte).
Pendiente: probar en el móvil el recorte (necesita Google Play Services y descargar un modelo la primera vez) y la detección del tipo, que es orientativa.

## [1.6.0] - 2026-12-10
- Pantalla "Privacidad y licencias" en Configuración: qué datos usa la app, fuentes con sus licencias y atribuciones.
- Añadidos LICENSE (MIT) y PRIVACY.md al repositorio. Eliminado el permiso de ubicación, que no se usaba.

## [1.5.1] - 2026-12-10
- Widget: ningún texto se corta; si no cabe en una línea pasa a varias, y si el widget es pequeño se reduce el texto para que todo quepa. Se pueden redimensionar los widgets sin perder información.
Pendiente: probar en el móvil con distintos tamaños.

## [1.5.0] - 2026-12-10
Widget con escenas y toques que abren la app.
- Polo blanco. Sol grande (tiempo de ahora) a la derecha del muñeco, encima del abrigo que lleva; si no hace falta abrigo, abrigo gris tachado en rojo. Sin palabras del tiempo ni nube de mañana.
- Trabajo: casco de ingeniero y portátil con un radar verde en la mano.
- Fuera de tus tramos (hasta volver a casa): por tu zona, con parque y terraza de fondo y una cerveza en la mano (desde las 13 h; antes, paseando). El abrigo y el jersey siguen la escalera de temperaturas.
- Noche: pijama, osito y tele encendida; desde las 23 h o con menos de 8 h para la alarma, tele apagada, "Hora de dormir" y recordatorio de la alarma (al tocarlo se abre el reloj).
- Tocar el widget abre la app: ruta de mañana -> Próximo trayecto de mañana; línea de salida/alarma -> Próximo trayecto; avisos, incidencias y eventos -> Incidencias; ropa y tiempo -> pantalla principal. El refresco pasa al "↻ hora" de abajo.
- Texto del widget algo más grande.
Pendiente: probar en el móvil el aspecto (escenas, tamaños), los eventos de Madrid y las rutas Transitous/OSRM (no verificables desde el entorno de desarrollo).

## [1.4.0] - 2026-12-10
Capas por temperatura, fondo por hora del día, sol y eventos.
- Escalera de ropa configurable (Configuración > Ropa y horas): fina → gruesa → +abrigo fino → abrigo grueso → todo grueso. Con abrigo siempre hay capa debajo. Si no tienes la prenda en Mi armario, usa la más parecida y el widget avisa.
- Cabecera en dos líneas a todo el ancho: hoy y mañana, con el icono del tiempo.
- Más espacio para el muñeco: textos de abajo más pequeños. A los lados, el tiempo de ahora y el de mañana (sol, nublado, lluvia, nieve, tormenta…).
- Cara sin cambios: el frío se indica con marcas de tiritona y copo de nieve, y el calor con gotas de sudor.
- Fondo del widget según la hora real: mañana alegre, día, atardecer y noche con estrellas.
- Abajo: hora de amanecer y atardecer.
- Eventos cerca de tus sitios (calles cortadas, carreras, manifestaciones, mercadillos, luces de Navidad…) con las fechas si duran varios días. Fuente: datos abiertos del Ayuntamiento de Madrid, solo en la ciudad de Madrid.
Pendiente: probar los eventos con datos reales (el entorno de desarrollo no llega a esas direcciones).

## [1.3.2] - 2026-12-10
Widget reorganizado y capas siempre visibles.
- Con abrigo, el muñeco lleva siempre jersey, forro o sudadera debajo (antes podía salir solo polo + abrigo).
- Arriba, a todo el ancho: dónde estás hoy y su tiempo, y a la derecha el de mañana.
- Debajo del muñeco: resumen «base + capa + abrigo» con los mismos colores del muñeco y la palabra FINO (azul) o GRUESO (naranja) bien visible. Tocar una prenda pasa a la siguiente opción.
- Las prendas gruesas se dibujan bastante más grandes y oscuras que las finas (jersey, forro, sudadera y abrigo).
- Debajo: salida, alarma, incidencias y demás avisos.
Pendiente: verlo en el widget real; el atuendo guardado se recalcula una vez.

## [1.3.1] - 2026-12-10
Muñeco del widget rehecho.
- Pelo marrón, orejas y cuello; cabeza más grande.
- Zapatos marrones, el izquierdo mirando a la izquierda y el derecho a la derecha.
- Pantalón cargo caqui (corto y chándal también con su dibujo).
- Jersey fino: ajustado y celeste. Jersey grueso: redondo, ladrillo, con punto y puños. Se distingue de un vistazo.
- Colores fijos que combinan: ya no dependen del color elegido en el armario.
- El abrigo ya no se pone al muñeco: cuelga a su lado en una percha. Grueso: negro con capucha. Fino: azul sin capucha.
- Pijama con el mismo pelo y cabeza.
Pendiente: verlo en el widget real.

## [1.3.0] - 2026-12-10
Nueva apariencia y avisos más sencillos.
- Diseño nuevo: colores, tarjetas redondeadas, menús con iconos, claro y oscuro.
- Horas: botones − / + de 30 en 30 minutos y, al tocar la hora, un reloj como el de la alarma del móvil. Los ajustes que solo guardan horas enteras (fin de la ropa, pijama, despertar, hora de salida del tramo) suben de hora en hora. La hora de llegada del horario ya admite minutos (por ejemplo 8:30).
- Valores numéricos con botones − / + grandes y redondos en todos los ajustes.
- Pantalla principal con tarjetas: próximo trayecto, hoy, tiempo e incidencias. En Destinos eliges cómo vas a cada sitio.
- Notificación: ya no hay aviso diario. Solo, si lo activas en Configuración > Avisos de retraso, un aviso por la mañana cuando hoy tardas bastante más de lo habitual o hay incidencias en tu ruta. Sin permiso de alarmas exactas ni ahorro de batería. El permiso de notificaciones solo se pide al activar ese aviso.
- Asistente de bienvenida más corto: sin pasos de permisos; pregunta cómo vas (coche / transporte público) y el tiempo de preparación.
- Guía rápida actualizada.
Pendiente: probar en el móvil. Con coche solo se detectan retrasos por incidencias de la DGT (no hay tráfico en directo).

## [1.2.0] - 2026-12-10
Planificador de trayecto: la app decide la ruta, tú solo dices cómo vas.
- Al añadir un destino, la app pregunta si vas en coche, en transporte público u otro (se puede cambiar en Próximo trayecto).
- Calcula a qué hora salir de casa para llegar a la hora de tu horario (con margen) y a qué hora poner la alarma (tiempo de preparación, 30 min por defecto, ajustable y con ajuste solo para un día).
- Coche: ruta y tiempo sin tráfico (OSRM) + 10 min de colchón; incidencias de la DGT. No hay tráfico en directo.
- Transporte público: metro, bus y Cercanías combinados con Transitous. Si hay rutas parecidas te pide elegir; si no eliges, usa la más rápida.
- Las rutas para comprobar incidencias y lluvia se crean solas.
- Widget y mensaje diario: salida, llegada y alarma, y aviso si tu alarma suena más tarde de lo necesario.
Pendiente: probar en el móvil (Transitous y OSRM no se pueden probar desde el entorno de desarrollo).

## [1.1.0] - 2026-12-10
Buscador de rutas en transporte público.
- Configuración > Transporte público ahora es un buscador de verdad: eliges origen, destino y hora de salida (ahora o a una hora) y te da hasta 5 conexiones con Metro, Cercanías, autobús y tranvía, con transbordos, andar, líneas y horarios.
- Usa Transitous (https://transitous.org), servicio gratuito y abierto con los horarios oficiales. Ya no depende de OpenStreetMap/Overpass, que daba error.
- "Añadir a mis rutas" guarda la conexión como ruta, con todos sus tramos, para los avisos de incidencias.
- Sin comprobar en un móvil real: si falla, el mensaje de error dice el motivo exacto.
Pendiente: probar el buscador en el móvil; avisar si se usa mucho (Transitous pide no pasar de 720 búsquedas al día).

## [1.0.1] - 2026-12-10
Arreglo de la búsqueda de Transporte público (daba error o timeout).
- La búsqueda de estaciones prueba tres servidores de OpenStreetMap y reintenta si uno está saturado, en vez de fallar con el primero.
- Las dos búsquedas (origen y destino) se hacen a la vez y se guardan mientras la app está abierta.
- Las líneas ahora salen también de las rutas de OpenStreetMap (Cercanías, Metro, metro ligero), no solo de las etiquetas de cada estación.
- Si falla, el mensaje dice qué servidor respondió y qué pasó.
Pendiente: confirmar en el móvil Pinar de Chamartín → Getafe.

## [1.0.0] - 2026-12-10
Primera versión completa.
- Widget por momentos: salir (ropa del sitio y de la vuelta), casa (ropa cómoda, sin abrigo) y dormir (pijama a rayas, gorrito y osito). Cambia justo a su hora (actualización programada) y el pijama se quita con tu hora de despertarte o con tu primera alarma del reloj.
- Botones grandes "Pasé frío / Pasé calor" (20 % del alto) encima de los avisos, y contador en el widget con el ajuste personal ("Ajuste personal: -3° a la sensación"). Se restablece en Configuración > Ropa.
- Ropa de mañana por la noche, avisos de frío/calor y paraguas a la vuelta, caras con frío y calor.
- Incidencias: bajo el resumen, tres secciones (🚆 Cercanías, 🚌 Bus, 🚗 Coche; 🚇 solo si tienes metro o tranvía en tus rutas) con lo comprobado de verdad: avisos, "no se pudo comprobar" o sin incidencias. Cercanías solo en tu sentido.
- Aviso "no tienes alarma para despertarte" cuando falta, con hora de despertarse opcional entre semana y fin de semana.
- Mini guía en la app (menú ☰ > Guía rápida) en tres idiomas.
- Español, inglés y alemán en toda la app, el widget y la notificación.
- Sin chaleco, sin fotos de ropa, colores opcionales.
Pendiente: traducir con detalle algunas frases dinámicas; limpiar campos antiguos del modelo; probar a fondo en más móviles.

## [0.6.0] - 2026-12-09
Más inteligencia en el widget e idiomas.
- Idiomas: toda la interfaz, el widget y la notificación se pueden ver en español, inglés y alemán (traducción por frases, ver Glossary.kt). Las fechas y los días salen en el idioma elegido.
- La ventana de tiempo de "salir" incluye la hora de después del tramo (la vuelta): el widget avisa si a la vuelta hará más frío o calor y si el paraguas es para la vuelta.
- "Pasé frío / pasé calor" en el widget (en casa y de noche): corrige tu sensibilidad (hasta ±6°) y recalcula la ropa. Se restablece en Configuración > Ropa.
- Por la noche, el widget dice qué ropa te tocará mañana (p. ej. "polo + jersey grueso + abrigo fino").
- La carita del muñeco cambia: tiritando con frío (sensación de 5° o menos), con sudor con calor (28° o más).
- Cercanías: solo se muestran los trenes en tu sentido (se deduce de las paradas del horario de Renfe y de tus lugares). La primera vez se vuelve a descargar el horario (~16 MB).
Pendiente: probar todo en el móvil; afinar traducciones (algunas frases dinámicas pueden quedar a medias); limpiar campos antiguos del modelo.

## [0.5.0] - 2026-12-09
El widget sigue la rutina del día.
- Tres momentos: SALIR (desde 2 h antes del tramo del horario hasta que termina: ropa para ese sitio y esas horas, con abrigo), CASA (ropa cómoda, sin abrigo, con el tiempo de casa) y DORMIR (a partir de las 20:00 por defecto: pijama a rayas, gorrito y osito).
- Por la mañana el muñeco pasa de pijama a la ropa del día a la hora de despertarte (o 2 h antes de salir). Al terminar el tramo vuelve a ropa de casa.
- El widget muestra el tiempo del resto del día y el de mañana (con el primer sitio al que vas).
- Aviso "⏰ No tienes alarma para despertarte" si no hay ninguna alarma del reloj antes de salir (o antes de la hora de despertarse definida). Con alarma puesta no sale.
- Nuevos ajustes en Configuración > Ropa: hora del pijama, hora de despertarse entre semana y en fin de semana (sin definir por defecto).
- Chaleco eliminado de toda la app.
- Publicación de versiones arreglada: GitHub crea la etiqueta y la Release con el APK al subir una versión.
Pendiente: probar los tres momentos en el móvil; traducir el resto de textos a en/de; limpiar campos antiguos del modelo; Cercanías solo en tu sentido; ajuste de sensibilidad personal.

## [0.4.1] - 2026-12-09
Widget rehecho según lo pedido.
- El muñeco ocupa todo el alto (menos la franja de avisos) y tiene carita sonriente; se ve vestido con lo de hoy, jersey fino o grueso incluido.
- A la derecha, resumen del día ("Trabajo Getafe, de 7 a 15 h", sensación térmica y lluvia) y debajo el dibujo de la ropa de hoy (p. ej. polo + jersey grueso + abrigo fino) con una nota pequeña con la otra opción.
- Tocar una prenda del dibujo pasa a la siguiente opción (ninguna, fino, grueso...). Tocar el resumen refresca.
- Abajo: "Nada que avisar" en grande y en pequeño lo comprobado (Cercanías sin incidencias, sin atascos ni accidentes previstos). Si algo no se pudo comprobar o hay incidencia, se detalla medio de transporte, qué pasa y dónde.
- Quitada la lista de prendas por colores del widget. El chaleco solo se propone de junio a septiembre.
- Decidido: no habrá fotos de ropa.
Pendiente: probar el widget en el móvil (proporciones); traducir el resto de textos a en/de; limpiar campos antiguos del modelo; Cercanías solo en tu sentido; ajuste de sensibilidad personal ("hoy pasé frío").

## [0.4.0] - 2026-12-09
Widget rediseñado, armario simplificado y pantalla principal más limpia.
- Widget: el muñeco ocupa todo el alto (80 %) y el 20 % inferior es para incidencias y avisos. A la izquierda, las capas de arriba (jersey, forro, sudadera, chaleco, cuello vuelto); a la derecha, el abrigo recomendado.
- El muñeco se monta solo cada día: pantalón y calzado por defecto; base (camiseta, polo o camisa) según el sitio donde vas (trabajo: polo o camisa, alternando; casa o monte: camiseta); y la mejor combinación de capa + abrigo. Todo se puede cambiar con un toque.
- Combinaciones: recomienda varias capas con el abrigo más fino posible ("jersey grueso + abrigo fino") y una alternativa ("o: jersey fino + abrigo grueso"), con notas cuando estás entre dos opciones.
- Solo grosores fino y grueso (el cuello vuelto solo en medio).
- El color de las prendas es opcional y sirve para distinguirlas; si no marcas nada se usan todas sin color.
- Pantalla principal: solo resumen del día, tiempo por destino plegado e incidencias en un resumen de una línea con detalle desplegable; accesos directos movidos al menú.
- Versiones publicadas en GitHub con APK y esta lista de cambios (workflow release.yml y tools/publicar.sh).
Pendiente:
- Probar en el móvil las proporciones del widget y el cálculo de abrigos (valores estimados).
- Traducir el resto de textos a inglés y alemán.
- Quitar campos antiguos del modelo (transports, preferredId, backupId).
- Resaltar en Cercanías solo el sentido que toca según la ruta.
- Ajuste de sensibilidad personal (paso frío/calor) y fotos de ropa para mejores iconos.
