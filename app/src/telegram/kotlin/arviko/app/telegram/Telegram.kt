package arviko.app.telegram

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import arviko.app.ArvikoApp
import arviko.app.ui.Iconos
import arviko.datos.OpcionesImportacion
import arviko.motor.importacion.MensajeExportado
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import org.drinkless.tdlib.TdApi
import java.time.Instant
import java.time.ZoneId

/** Conexión directa con Telegram: solo lectura de los grupos que elija el usuario. */
object Telegram {
    const val disponible = true
    /** Con Telegram conectado no hace falta importar exportaciones JSON. */
    const val ocultarJson = true
    private var cliente by mutableStateOf<ClienteTelegram?>(null)
    private fun cliente(c: Context) = cliente ?: ClienteTelegram(c.applicationContext).also { cliente = it }

    /** Deslizar para refrescar en Buscar: lee lo nuevo de los grupos (si hay sesión y no se está leyendo ya). */
    fun refrescar(app: ArvikoApp) {
        if (leyendo != null) return
        val tg = cliente(app)
        // Si Telegram aún se está conectando (p. ej. justo al abrir), se espera un poco en vez de no hacer nada.
        if (tg.estado.value is TdApi.AuthorizationStateReady) { lanzar(app, tg, null); return }
        alcanceApp.launch {
            val listo = kotlinx.coroutines.withTimeoutOrNull(15_000) { tg.estado.first { it is TdApi.AuthorizationStateReady } }
            if (listo != null) lanzar(app, tg, null)
        }
    }

    /** Hay una lectura en curso: el recálculo espera a que termine (ambos escriben mucho en la base). */
    val ocupado: Boolean get() = leyendo != null

    /** Borra los archivos que TDLib haya guardado (fotos, miniaturas…); la sesión se conserva. */
    suspend fun liberar(app: ArvikoApp) {
        val tg = cliente ?: return
        if (tg.estado.value !is TdApi.AuthorizationStateReady) return
        tg.enviar(TdApi.OptimizeStorage(0, 0, 0, 0, null, null, null, false, 0))
    }

    /** Cliente cerrado (tras cerrar sesión): la pantalla crea uno nuevo, con las mismas claves. */
    fun reiniciar() { cliente = null }

    /** Claves equivocadas: se borran y se empieza otra conexión (TDLib solo las acepta al arrancar). */
    fun cambiarClaves(c: Context) {
        Claves.borrar(c)
        cliente?.cerrar()
        cliente = null
    }
    private val alcanceApp = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    /** Lectura en curso (también la automática al abrir): texto de progreso o null. */
    var leyendo by mutableStateOf<String?>(null); private set
    /** Cuánto lleva la lectura, de 0 a 1 (estimado por la fecha a la que ya se llegó en cada grupo). */
    var porcentaje by mutableStateOf(0f); private set
    var resultado by mutableStateOf<String?>(null); private set
    var errorLectura by mutableStateOf<String?>(null); private set

    /** Al abrir la app: si hay sesión y grupos elegidos y pasaron más de 15 minutos, lee lo nuevo sola. */
    fun alAbrir(app: ArvikoApp) {
        val prefs = app.getSharedPreferences("telegram", Context.MODE_PRIVATE)
        if (prefs.getStringSet("grupos", emptySet()).isNullOrEmpty()) return
        val pendiente = prefs.all.keys.any { it.startsWith("pend_") }
        if (!pendiente && Instant.now().epochSecond - prefs.getLong("ultima", 0L) < 15 * 60) return
        val tg = cliente(app)
        alcanceApp.launch {
            val listo = kotlinx.coroutines.withTimeoutOrNull(20_000) {
                tg.estado.first { it is TdApi.AuthorizationStateReady || it is TdApi.AuthorizationStateWaitPhoneNumber }
            }
            if (listo is TdApi.AuthorizationStateReady) lanzar(app, tg, null)
        }
    }

    /**
     * Empieza la lectura fuera de la pantalla: sigue aunque se cambie de sección o se salga de la
     * app (servicio con notificación de progreso). Si se corta, la próxima vez sigue donde quedó.
     */
    fun lanzar(app: ArvikoApp, tg: ClienteTelegram, gruposConocidos: List<ClienteTelegram.GrupoTg>?) {
        if (leyendo != null) return
        leyendo = "Preparando…"; porcentaje = 0f; errorLectura = null
        ServicioLectura.iniciar(app)
        alcanceApp.launch {
            // Si se está recalculando, se espera a que termine (no pelean por la base).
            while (app.tareas.trabajando) { leyendo = "Esperando a que termine el recálculo…"; kotlinx.coroutines.delay(1000) }
            // Aviso si Telegram deja de responder: el porcentaje no se mueve en 2 minutos.
            val vigia = launch {
                var ultimo = -1f; var desde = System.currentTimeMillis()
                while (true) {
                    kotlinx.coroutines.delay(15_000)
                    if (porcentaje != ultimo) { ultimo = porcentaje; desde = System.currentTimeMillis() }
                    else if (System.currentTimeMillis() - desde > 120_000 && leyendo?.startsWith("Leyendo") == true)
                        leyendo = "Telegram tarda en responder; sigo intentándolo (${(porcentaje * 100).toInt()} %)…"
                }
            }
            try { leer(app, tg, gruposConocidos) }
            catch (e: ErrorTelegram) { errorLectura = traducir(e) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                errorLectura = (if (esRed(e.message)) "Se perdió la conexión. " else "La lectura se cortó. ") +
                    "Lo ya leído está guardado; vuelve a pulsar «Leer» para seguir donde quedó."
            }
            finally { vigia.cancel(); leyendo = null; ServicioLectura.parar(app); app.tareas.alTerminarLectura() }
        }
    }

    /**
     * Lectura desde la revisión periódica (app cerrada): sin servicio ni notificación de avance.
     * Devuelve false si no se pudo (sin sesión o error), para que Android lo reintente más tarde.
     */
    suspend fun leerSinPantalla(app: ArvikoApp): Boolean {
        if (leyendo != null) return true
        val prefs = app.getSharedPreferences("telegram", Context.MODE_PRIVATE)
        if (prefs.getStringSet("grupos", emptySet()).isNullOrEmpty()) return true
        val tg = cliente(app)
        val listo = kotlinx.coroutines.withTimeoutOrNull(30_000) {
            tg.estado.first { it is TdApi.AuthorizationStateReady || it is TdApi.AuthorizationStateWaitPhoneNumber }
        }
        if (listo !is TdApi.AuthorizationStateReady) return listo is TdApi.AuthorizationStateWaitPhoneNumber
        leyendo = "Poniéndose al día…"
        return try { leer(app, tg, null); true } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }
        finally { leyendo = null }
    }

    /**
     * Lee los grupos elegidos: la primera vez, los últimos N días; después, solo lo publicado desde
     * la última lectura de cada grupo (con 10 minutos de margen). Dos grupos a la vez, con pausas.
     * Tras cada lote guardado apunta hasta dónde llegó («pend_<grupo>»), para seguir si se corta.
     */
    private suspend fun leer(app: ArvikoApp, tg: ClienteTelegram, gruposConocidos: List<ClienteTelegram.GrupoTg>?) {
        val prefs = app.getSharedPreferences("telegram", Context.MODE_PRIVATE)
        val elegidos = prefs.getStringSet("grupos", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        val grupos = (gruposConocidos ?: tg.grupos()).filter { it.chatId in elegidos }
        val limite = Instant.now().minusSeconds(app.ajustes.diasMaximos * 86_400L).epochSecond
        val zona = ZoneId.systemDefault()
        val resumen = mutableListOf<String>()
        // «Leer más antiguo»: esta vez se leen todos los días elegidos en Ajustes (lo repetido no se guarda dos veces).
        val antiguo = prefs.getBoolean("leer_antiguo", false)
        val semaforo = kotlinx.coroutines.sync.Semaphore(2)
        // Como mucho 2 lecturas a la vez en total (tramos de un grupo o grupos distintos): no cargar a Telegram.
        val flujos = kotlinx.coroutines.sync.Semaphore(2)
        val empezo = System.currentTimeMillis()
        val leidos = java.util.concurrent.ConcurrentHashMap<String, Int>()
        val avance = java.util.concurrent.ConcurrentHashMap<Long, Float>()
        fun mostrar() {
            porcentaje = if (grupos.isEmpty()) 1f else grupos.sumOf { (avance[it.chatId] ?: 0f).toDouble() }.toFloat() / grupos.size
            // Tiempo estimado con la velocidad real de esta lectura (solo cuando ya hay base para calcularlo).
            val seg = (System.currentTimeMillis() - empezo) / 1000.0
            val eta = if (porcentaje in 0.04f..0.99f && seg > 20) seg * (1 - porcentaje) / porcentaje else null
            val falta = eta?.let { if (it < 90) " · falta menos de 2 min" else " · faltan unos ${Math.round(it / 60)} min" } ?: ""
            val texto = "Leyendo ${(porcentaje * 100).toInt()} %$falta: " + leidos.entries.joinToString(" · ") { "${it.key} ${it.value}" }
            leyendo = texto
            ServicioLectura.actualizar(app, texto, porcentaje)
        }
        kotlinx.coroutines.coroutineScope {
            grupos.map { g ->
                async {
                    semaforo.acquire()
                    try {
                        val nombre = arviko.app.ui.grupoCorto(g.nombre)
                        val inicio = Instant.now().epochSecond
                        val ultimaGrupo = prefs.getLong("ultima_${g.chatId}", 0L)
                        // Lectura cortada: «v2;inicio;arriba:abajo:id;…» (o el formato antiguo «inicio,id,abajo»).
                        val pend = arviko.datos.Pendiente.leer(prefs.getString("pend_${g.chatId}", null))
                        var nuevos = 0; var total = 0
                        suspend fun guardar(lote: List<TdApi.Message>) {
                            total += lote.size; leidos[nombre] = total; mostrar()
                            val exportados = lote.filter { it.forwardInfo == null }.mapNotNull { m ->
                                val t = ClienteTelegram.texto(m).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                MensajeExportado(ClienteTelegram.idServidor(m), m.date.toLong(),
                                    Instant.ofEpochSecond(m.date.toLong()).atZone(zona).toLocalDate(), t, m.editDate != 0)
                            }
                            // Transacciones cortas (300 mensajes): así la lista, los favoritos o la ciudad
                            // que toque el usuario no esperan a que termine un lote grande.
                            exportados.chunked(300).forEach { parte ->
                                val r = withContext(Dispatchers.IO) {
                                    app.servicio.importarMensajes(ClienteTelegram.idExportacion(g.chatId), g.nombre, g.tipo, parte,
                                        OpcionesImportacion(diasMaximos = app.ajustes.diasMaximos, posproceso = false))
                                }
                                nuevos += r.nuevos
                            }
                            app.tareas.avisarCambios()
                        }
                        val pausa = if (ultimaGrupo > 0 && pend == null) 100L else 150L
                        // Descargar y guardar a la vez: mientras se guarda un lote, ya se pide el siguiente.
                        suspend fun leerYGuardar(desde: Long, desdeId: Long, alPagina: (Int) -> Unit, despues: (List<TdApi.Message>) -> Unit) =
                            kotlinx.coroutines.coroutineScope {
                                val canal = kotlinx.coroutines.channels.Channel<List<TdApi.Message>>(2)
                                val guardando = launch { for (lote in canal) { guardar(lote); despues(lote) } }
                                try { tg.mensajes(g.chatId, desde, pausaMs = pausa, desdeId = desdeId, alPagina = alPagina) { canal.send(it) } }
                                finally { canal.close() }
                                guardando.join()
                            }
                        // Tramos de fechas: [arriba, abajo], empezando en el mensaje desdeId (0 = el más nuevo).
                        // Se leen hasta 2 a la vez (en total, sumando grupos); lo que queda se apunta para seguir si se corta.
                        class Tramo(val arriba: Long, val abajo: Long, @Volatile var id: Long, @Volatile var llegado: Long)
                        val ref = pend?.inicio ?: inicio
                        fun apuntar(ts: List<Tramo>) = prefs.edit().putString("pend_${g.chatId}",
                            "v2;$ref;" + ts.joinToString(";") { "${it.arriba}:${it.abajo}:${it.id}" }).apply()
                        suspend fun leerTramos(ts: List<Tramo>, todos: List<Tramo> = ts, base: Float = 0f, peso: Float = 1f) {
                            val total = ts.sumOf { (it.arriba - it.abajo).coerceAtLeast(1) }.toFloat()
                            fun avanzar() {
                                val f = ts.sumOf { (it.arriba - it.llegado).coerceIn(0, it.arriba - it.abajo) } / total
                                avance[g.chatId] = (base + peso * f).coerceIn(0f, 0.99f); mostrar()
                            }
                            apuntar(todos)
                            kotlinx.coroutines.coroutineScope {
                                ts.forEach { t ->
                                    launch {
                                        flujos.withPermit {
                                            leerYGuardar(t.abajo, t.id, { f -> t.llegado = f.toLong(); avanzar() }) { lote ->
                                                t.id = lote.minOf { it.id }; synchronized(todos) { apuntar(todos) }
                                            }
                                        }
                                        t.llegado = t.abajo; avanzar()
                                    }
                                }
                            }
                        }
                        /** Id del primer mensaje en o antes de esa fecha, para empezar un tramo ahí (0 si no se puede). */
                        suspend fun idEn(fecha: Long): Long =
                            runCatching { tg.enviar(TdApi.GetChatMessageByDate(g.chatId, fecha.toInt())).id }.getOrDefault(0L)
                        when {
                            pend != null -> {
                                // Lectura cortada: primero lo publicado mientras tanto, después lo que faltaba.
                                leerYGuardar(pend.inicio - 600, 0L, {}) { }
                                leerTramos(pend.tramos.map { (ar, ab, id) -> Tramo(ar, ab, id, ar) })
                            }
                            ultimaGrupo > 0 && !antiguo -> leerTramos(listOf(Tramo(inicio, maxOf(limite, ultimaGrupo - 600), 0L, inicio)))
                            else -> {
                                // Primera lectura: solo las últimas 2 semanas (unos minutos); «Leer más antiguo» trae los N días.
                                @Suppress("NAME_SHADOWING") val limite = if (antiguo) limite else maxOf(limite, inicio - 14 * 86_400L)
                                // Primera lectura: los últimos 7 días primero (Buscar sirve enseguida) y luego el resto en 2 tramos a la vez.
                                val semana = maxOf(limite, inicio - 7 * 86_400L)
                                val medio = (semana + limite) / 2
                                val idSemana = if (semana > limite) idEn(semana) else 0L
                                val idMedio = if (idSemana != 0L) idEn(medio) else 0L
                                val ts = mutableListOf(Tramo(inicio, semana, 0L, inicio))
                                if (semana > limite) {
                                    if (idSemana != 0L && idMedio != 0L) { ts += Tramo(semana, medio, idSemana, semana); ts += Tramo(medio, limite, idMedio, medio) }
                                    else ts[0] = Tramo(inicio, limite, 0L, inicio)
                                }
                                // El primero solo; los demás, en paralelo.
                                val total = (inicio - limite).coerceAtLeast(1).toFloat()
                                leerYGuardar(ts[0].abajo, 0L, { f -> avance[g.chatId] = ((inicio - f) / total).coerceIn(0f, 0.99f); mostrar() }) { lote ->
                                    ts[0].id = lote.minOf { it.id }; apuntar(ts)
                                }
                                if (ts.size > 1) {
                                    // Ya leído el primer tramo, el pendiente solo guarda los que faltan.
                                    val hecho = (inicio - semana) / total
                                    leerTramos(ts.drop(1), base = hecho, peso = 1f - hecho)
                                }
                            }
                        }
                        prefs.edit().putLong("ultima_${g.chatId}", inicio).remove("pend_${g.chatId}").apply()
                        avance[g.chatId] = 1f; mostrar()
                        synchronized(resumen) { resumen += "$nombre: $nuevos nuevos" }
                    } finally { semaforo.release() }
                }
            }.forEach { it.await() }
        }
        runCatching { revisarGuardados(app, tg, grupos) }
        // Una sola vez al final (no en cada lote): repetidos, precios dudosos y antigüedad.
        withContext(Dispatchers.IO) {
            app.servicio.posprocesar(OpcionesImportacion(diasMaximos = app.ajustes.diasMaximos)) { paso, total, que ->
                // Progreso real del ordenado: paso y qué hace.
                leyendo = "Ordenando ($paso de $total): $que…"; porcentaje = paso.toFloat() / (total + 1)
                ServicioLectura.actualizar(app, leyendo!!, porcentaje)
            }
        }
        prefs.edit().putLong("ultima", Instant.now().epochSecond).putBoolean("leer_antiguo", false).apply()
        resultado = "Al día. " + resumen.joinToString(" · ")
        app.tareas.avisarCambios()
        app.tareas.revisarAlertas()
    }

    /**
     * Favoritos y lista de la compra: comprueba en Telegram si sus anuncios siguen publicados. Los
     * borrados se quitan de la base (pasan a «Ya no disponible»); los editados se vuelven a leer
     * (por si ahora dicen «agotado»). Pocas peticiones: solo lo guardado, de 100 en 100.
     */
    private suspend fun revisarGuardados(app: ArvikoApp, tg: ClienteTelegram, grupos: List<ClienteTelegram.GrupoTg>) {
        val zona = ZoneId.systemDefault()
        for ((chatOrigen, ids) in app.guardados.mensajesGuardados()) {
            val g = grupos.firstOrNull { ClienteTelegram.idExportacion(it.chatId) == chatOrigen } ?: continue
            for (lote in ids.chunked(100)) {
                val r = tg.enviar(TdApi.GetMessages(g.chatId, lote.map { it shl 20 }.toLongArray()))
                val borrados = lote.filterIndexed { i, id ->
                    r.messages.getOrNull(i) == null &&
                        // Solo si Telegram confirma que no existe (no por un fallo de red).
                        runCatching { tg.enviar(TdApi.GetMessage(g.chatId, id shl 20)); false }
                            .getOrElse { e -> e is ErrorTelegram && e.codigo == 404 }
                }
                val presentes = r.messages.filterNotNull().filter { it.forwardInfo == null }.mapNotNull { m ->
                    val t = ClienteTelegram.texto(m).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    MensajeExportado(ClienteTelegram.idServidor(m), m.date.toLong(),
                        Instant.ofEpochSecond(m.date.toLong()).atZone(zona).toLocalDate(), t, m.editDate != 0)
                }
                withContext(Dispatchers.IO) {
                    if (presentes.isNotEmpty()) app.servicio.importarMensajes(chatOrigen, g.nombre, g.tipo, presentes,
                        OpcionesImportacion(diasMaximos = app.ajustes.diasMaximos, posproceso = false))
                    app.servicio.reflejarBorrados(chatOrigen, borrados)
                }
                kotlinx.coroutines.delay(150)
            }
        }
        app.tareas.avisarCambios()
    }

    /** Ajustes → Telegram: revisión con la app cerrada, claves y sesión. */
    @Composable
    fun Ajustes(app: ArvikoApp) {
        val c = MaterialTheme.colorScheme
        val tg = cliente(app)
        val estado by tg.estado.collectAsState()
        val alcance = rememberCoroutineScope()
        val prefs = remember { app.getSharedPreferences("telegram", Context.MODE_PRIVATE) }
        var segundoPlano by remember { mutableStateOf(prefs.getBoolean("segundo_plano", false)) }
        var confirmar by remember { mutableStateOf(false) }
        val permiso = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        val conectado = estado is TdApi.AuthorizationStateReady
        arviko.app.ui.Bloque("Cuenta de Telegram", Iconos.Mensaje) {
            Text(if (conectado) "Conectada. Solo se leen los grupos que elijas en Importar." else "Sin conectar. Conéctala desde Importar.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Revisar con la app cerrada", style = MaterialTheme.typography.bodyLarge)
                    Text("Cada 3 horas, con internet y batería suficiente, lee lo nuevo y te avisa de tus alertas. Gasta algo de batería y datos.",
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(segundoPlano, { v ->
                    segundoPlano = v
                    prefs.edit().putBoolean("segundo_plano", v).apply()
                    if (v && !arviko.app.Notificaciones.permitidas(app)) permiso.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    RevisionPeriodica.programar(app, v)
                }, modifier = Modifier.padding(start = 12.dp))
            }
            Row(Modifier.padding(top = 8.dp)) {
                if (Claves.leer(app) != null) TextButton(onClick = { cambiarClaves(app) }) { Text("Cambiar claves") }
                if (conectado) TextButton(onClick = { confirmar = true }) { Text("Cerrar sesión", color = c.error) }
            }
        }
        if (confirmar) androidx.compose.material3.AlertDialog(onDismissRequest = { confirmar = false },
            title = { Text("¿Cerrar la sesión de Telegram?") },
            text = { Text("Las ofertas ya guardadas se quedan. Para leer otra vez tendrás que entrar con tu número.") },
            confirmButton = { TextButton(onClick = {
                confirmar = false
                alcance.launch { runCatching { tg.cerrarSesion() }; prefs.edit().remove("ultima").apply() }
            }) { Text("Cerrar sesión", color = c.error) } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } })
    }

    @Composable
    fun Bloque(app: ArvikoApp) {
        val tg = cliente(app)
        val estado by tg.estado.collectAsState()
        val faltanClaves by tg.faltanClaves.collectAsState()
        val alcance = rememberCoroutineScope()
        val c = MaterialTheme.colorScheme
        var entrada by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var trabajando by remember { mutableStateOf(false) }
        var grupos by remember { mutableStateOf<List<ClienteTelegram.GrupoTg>>(emptyList()) }
        val prefs = remember { app.getSharedPreferences("telegram", Context.MODE_PRIVATE) }
        var elegidos by remember { mutableStateOf(prefs.getStringSet("grupos", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()) }
        var progreso by remember { mutableStateOf<String?>(null) }
        val ultima = remember(leyendo) { prefs.getLong("ultima", 0L) }
        // Android 13+: permiso para la notificación de progreso (si lo niega, la lectura sigue igual).
        val permiso = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        fun pedirAvisos() {
            if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(app,
                    android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                permiso.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        fun intentar(accion: suspend () -> Unit) = alcance.launch {
            trabajando = true; error = null
            try { accion(); entrada = "" } catch (e: ErrorTelegram) { error = traducir(e) } catch (e: Exception) { error = if (esRed(e.message)) "No hay conexión con Telegram. Revisa tu internet y vuelve a intentarlo." else "Algo falló. Vuelve a intentarlo." }
            trabajando = false
        }

        Card(Modifier.fillMaxWidth().animateContentSize(), shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = c.surfaceContainer)) {
            Column(Modifier.padding(18.dp)) {
                // Cabecera con el estado de la conexión.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(Iconos.Mensaje, null, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Telegram", style = MaterialTheme.typography.titleMedium)
                        val listo = estado is TdApi.AuthorizationStateReady
                        Text(if (listo) "Conectado" else "Sin conectar", style = MaterialTheme.typography.labelMedium,
                            color = if (listo) c.secondary else c.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))

                when (val e = estado) {
                    null, is TdApi.AuthorizationStateWaitTdlibParameters ->
                        if (faltanClaves) AsistenteClaves(app) { tg.clavesListas() } else Cargando("Preparando la conexión…")
                    is TdApi.AuthorizationStateWaitPhoneNumber -> {
                        Pasos(1)
                        var pais by remember { mutableStateOf(Paises.porDefecto) }
                        Paso("Tu número de teléfono", "Sin el prefijo: ya va delante (toca la bandera para cambiar de país).", entrada, { entrada = it },
                            KeyboardType.Phone, trabajando, "Recibir código", delante = { SelectorPais(pais) { pais = it } }) {
                            intentar { tg.enviarTelefono(Paises.numeroCompleto(pais, entrada)) }
                        }
                        if (Claves.leer(app) != null && error != null) TextButton(onClick = { cambiarClaves(app); error = null }) { Text("Cambiar claves de Telegram") }
                    }
                    is TdApi.AuthorizationStateWaitCode -> {
                        Pasos(2)
                        Paso("Código de Telegram", "Te llegó en la app de Telegram o por SMS.", entrada, { entrada = it },
                            KeyboardType.Number, trabajando, "Entrar") { intentar { tg.enviarCodigo(entrada.trim()) } }
                    }
                    is TdApi.AuthorizationStateWaitPassword -> {
                        Pasos(3)
                        Paso("Contraseña en dos pasos", "La que pusiste en Telegram para proteger tu cuenta.", entrada, { entrada = it },
                            KeyboardType.Password, trabajando, "Entrar", oculto = true) { intentar { tg.enviarContrasena(entrada) } }
                    }
                    is TdApi.AuthorizationStateReady -> {
                        LaunchedEffect(Unit) { if (grupos.isEmpty()) intentar { grupos = tg.grupos() } }
                        Text("Elige los grupos de los que quieres ver ofertas.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                        if (grupos.isEmpty() && trabajando) Cargando("Buscando tus grupos…")
                        var filtro by remember { mutableStateOf("") }
                        fun guardarElegidos(n: Set<Long>) {
                            elegidos = n
                            prefs.edit().putStringSet("grupos", n.map { it.toString() }.toSet()).apply()
                        }
                        val clave = filtro.trim().lowercase()
                        val visibles = if (clave.isEmpty()) grupos else grupos.filter { it.nombre.lowercase().contains(clave) }
                        if (grupos.size > 5) {
                            OutlinedTextField(filtro, { filtro = it }, Modifier.fillMaxWidth().padding(top = 10.dp), singleLine = true,
                                placeholder = { Text("Buscar grupo") }, leadingIcon = { Icon(Iconos.Buscar, null, Modifier.size(18.dp)) },
                                shape = RoundedCornerShape(14.dp))
                        }
                        if (grupos.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${elegidos.count { id -> grupos.any { it.chatId == id } }} de ${grupos.size} elegidos",
                                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { guardarElegidos(elegidos + visibles.map { it.chatId }) }) { Text("Todos") }
                            TextButton(onClick = { guardarElegidos(elegidos - visibles.map { it.chatId }.toSet()) }) { Text("Ninguno") }
                        }
                        // Caja de altura fija (unos 5 grupos) con su propio desplazamiento: con 30 grupos no se alarga la pantalla.
                        Surface(color = c.surfaceContainerLow, shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
                            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(8.dp)) {
                                val (compraventa, otros) = visibles.partition { ClienteTelegram.esCompraventa(it.nombre) }
                                listOf("Compraventa" to compraventa, "Otros grupos" to otros).filter { it.second.isNotEmpty() }.forEach { (titulo, lista) ->
                                    Text(titulo, style = MaterialTheme.typography.labelLarge, color = c.primary, modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        lista.forEach { g ->
                                            FilaGrupo(g, g.chatId in elegidos) { v -> guardarElegidos(if (v) elegidos + g.chatId else elegidos - g.chatId) }
                                        }
                                    }
                                }
                                if (visibles.isEmpty() && grupos.isNotEmpty()) Text("Ningún grupo con ese nombre.", style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                            }
                        }
                        val textoLectura = leyendo
                        if (textoLectura != null) {
                            Surface(color = c.secondaryContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    // ARVIKO baila mientras lee tus grupos.
                                    arviko.app.ui.Mascota(arviko.app.ui.Escena.BAILE, 72.dp, Modifier.align(Alignment.CenterHorizontally))
                                    Text(textoLectura, style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer)
                                    LinearProgressIndicator(progress = { porcentaje }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                                    Text("Puedes cambiar de pantalla o salir de la app: la lectura sigue y lo nuevo aparece en Buscar.",
                                        style = MaterialTheme.typography.bodySmall, color = c.onSecondaryContainer.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        } else (errorLectura ?: resultado ?: progreso)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = c.secondary, modifier = Modifier.padding(top = 12.dp))
                        }
                        Button(enabled = !trabajando && leyendo == null && elegidos.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp),
                            shape = RoundedCornerShape(16.dp), onClick = {
                                pedirAvisos()
                                lanzar(app, tg, grupos.ifEmpty { null })
                            }) {
                            Icon(Iconos.Importar, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(if (elegidos.isEmpty()) "Elige al menos un grupo" else "Leer lo nuevo de ${elegidos.size} grupo(s)")
                        }
                        if (ultima > 0 && leyendo == null) TextButton(onClick = {
                            prefs.edit().putBoolean("leer_antiguo", true).apply(); lanzar(app, tg, grupos.ifEmpty { null })
                        }) { Text("Leer más antiguo (hasta ${app.ajustes.diasMaximos} días)") }
                        if (ultima > 0) Text("Última lectura: " + java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", java.util.Locale.forLanguageTag("es-ES"))
                            .format(Instant.ofEpochSecond(ultima).atZone(ZoneId.systemDefault())),
                            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = c.outlineVariant)
                        Text("La primera vez se leen las últimas 2 semanas (con «Leer más antiguo», hasta ${app.ajustes.diasMaximos} días); después, solo lo nuevo. Al abrir la app se ponen al día solos si pasaron más de 15 minutos. ARVIKO nunca envía mensajes ni marca nada como leído.",
                            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        TextButton(onClick = { intentar { tg.cerrarSesion(); grupos = emptyList()
                            app.getSharedPreferences("telegram", Context.MODE_PRIVATE).edit().remove("ultima").apply() } }) { Text("Cerrar sesión de Telegram", color = c.error) }
                    }
                    is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing -> Cargando("Cerrando sesión…")
                    // Tras cerrar sesión TDLib queda cerrado: se empieza un cliente nuevo (vuelve a pedir el número).
                    is TdApi.AuthorizationStateClosed -> {
                        LaunchedEffect(tg) { reiniciar(); grupos = emptyList(); error = null }
                        Cargando("Cerrando sesión…")
                    }
                    // Pasos que ARVIKO no usa (p. ej. entrar con correo o código QR): se explica sin nombres técnicos.
                    else -> Text("Telegram pide un paso de inicio de sesión que ARVIKO aún no admite. Cierra la sesión e inténtalo con tu número.",
                        style = MaterialTheme.typography.bodySmall)
                }
                error?.let {
                    Surface(color = c.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            arviko.app.ui.Mascota(arviko.app.ui.Escena.SORPRESA, 48.dp, Modifier.padding(start = 6.dp))
                            Text(it, color = c.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
        }
    }

    private fun traducir(e: ErrorTelegram): String = when {
        e.message.orEmpty().contains("PHONE_NUMBER_INVALID") -> "El número no es válido. Escríbelo con el prefijo, por ejemplo +53…"
        e.message.orEmpty().contains("PHONE_CODE_INVALID") -> "El código no es correcto."
        e.message.orEmpty().contains("PHONE_CODE_EXPIRED") -> "El código caducó. Pide uno nuevo."
        e.message.orEmpty().contains("PASSWORD_HASH_INVALID") -> "La contraseña no es correcta."
        e.message.orEmpty().contains("API_ID_INVALID") || e.message.orEmpty().contains("API_ID_PUBLISHED_FLOOD") ->
            "Telegram no acepta esas claves. Toca «Cambiar claves de Telegram» y vuelve a pegarlas."
        e.codigo == 429 -> "Telegram pide esperar un poco antes de seguir."
        e.message.orEmpty().contains("PHONE_NUMBER_BANNED") -> "Telegram no deja usar ese número."
        e.message.orEmpty().contains("PHONE_NUMBER_FLOOD") || e.message.orEmpty().contains("FLOOD") -> "Demasiados intentos. Espera un rato y vuelve a probar."
        e.message.orEmpty().contains("PHONE_CODE_EMPTY") -> "Escribe el código que te llegó."
        e.message.orEmpty().contains("SESSION_PASSWORD_NEEDED") -> "Tu cuenta tiene contraseña en dos pasos: escríbela en el siguiente paso."
        esRed(e.message) -> "No hay conexión con Telegram. Revisa tu internet y vuelve a intentarlo."
        else -> "Telegram no aceptó el paso (${e.message?.take(60)}). Vuelve a intentarlo."
    }

    /** Fallos de conexión (sin internet, tiempo agotado): se explican sin términos técnicos. */
    private fun esRed(m: String?): Boolean {
        val t = m.orEmpty().lowercase()
        return listOf("connection", "network", "timeout", "timed out", "unreachable", "failed to connect", "socket").any { it in t }
    }

    /**
     * Asistente para que cada persona ponga SUS claves de Telegram: la página de Telegram se abre
     * dentro de la app y las claves se pegan de una vez. Telegram no deja crearlas desde otra app:
     * ese paso lo hace la persona (unos 2 minutos).
     */
    @Composable
    private fun AsistenteClaves(app: ArvikoApp, alGuardar: () -> Unit) {
        appRef = app.applicationContext
        val c = MaterialTheme.colorScheme
        val portapapeles = androidx.compose.ui.platform.LocalClipboardManager.current
        var verWeb by remember { mutableStateOf(false) }
        var id by remember { mutableStateOf("") }
        var hash by remember { mutableStateOf("") }
        var aviso by remember { mutableStateOf<String?>(null) }
        // Códigos encontrados al volver de la página: se ofrecen con un solo botón.
        var listos by remember { mutableStateOf<Claves.Par?>(null) }
        // Lee el portapapeles solo tras un gesto (botón «Pegar») o al volver de la página de Telegram.
        fun pegar(): Boolean {
            // Todo lo que haya en el portapapeles (texto y, si la página copió en HTML, su texto plano).
            val texto = runCatching {
                val cm = app.getSystemService(android.content.ClipboardManager::class.java)
                val clip = cm.primaryClip
                (0 until (clip?.itemCount ?: 0)).joinToString("\n") { clip!!.getItemAt(it).coerceToText(app)?.toString().orEmpty() }
            }.getOrNull().orEmpty().ifBlank { portapapeles.getText()?.text.orEmpty() }
            val c = arviko.datos.CodigosTelegram.detectar(texto)
            c.apiId?.let { id = it.toString() }
            c.apiHash?.let { hash = it }
            val par = Claves.validas(id, hash)
            listos = par
            aviso = when {
                par != null -> null
                c.apiId == null && c.apiHash == null -> "No encontré códigos en lo copiado. En la página de Telegram mantén pulsado el número del «App api_id», cópialo y vuelve; luego haz lo mismo con el «App api_hash»."
                id.isEmpty() -> "Ya tengo el api_hash. Copia también el «App api_id» y vuelve."
                hash.isEmpty() -> "Ya tengo el api_id. Copia también el «App api_hash» y vuelve."
                else -> "Revisa los códigos: alguno no tiene el formato correcto."
            }
            return par != null
        }
        fun usar(par: Claves.Par) {
            Claves.guardar(app, par)
            runCatching {
                val cm = app.getSystemService(android.content.ClipboardManager::class.java)
                if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
            }
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            alGuardar()
        }
        Text("Conecta tu cuenta", style = MaterialTheme.typography.titleSmall)
        Text("ARVIKO usa tus propias claves de Telegram: no lleva las de nadie y solo lee los grupos que elijas.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        val pasos = listOf(
            "Entra en la página de Telegram" to "Toca el botón de abajo, pon tu número y pide el código UNA sola vez: llega por Telegram. Si sale «too many tries», espera unas horas (hasta 24 h).",
            "Crea la app" to "Entra en «API development tools». En «App title» pon ARVIKO Shop y en «Short name» arvikoshop. Plataforma: Android. Deja la URL vacía y toca «Create application».",
            "Copia las claves" to "Copia el «App api_id» y el «App api_hash» (o selecciona los dos juntos) y vuelve aquí.",
        )
        pasos.forEachIndexed { i, (t, d) ->
            Row(Modifier.padding(bottom = 10.dp)) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = c.onPrimaryContainer)
                }
                Column(Modifier.padding(start = 10.dp)) {
                    Text(t, style = MaterialTheme.typography.bodyLarge)
                    Text(d, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
        }
        Button(onClick = { verWeb = true }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
            Text("Abrir la página de Telegram aquí")
        }
        androidx.compose.material3.OutlinedButton(onClick = { pegar() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
            shape = RoundedCornerShape(16.dp)) { Text("Pegar las claves copiadas") }
        aviso?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.secondary, modifier = Modifier.padding(top = 8.dp)) }
        // Justo debajo del botón, para que se vea al pegar (antes salía arriba, fuera de la pantalla).
        listos?.let { par ->
            Surface(color = c.secondaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("Encontré tus códigos", style = MaterialTheme.typography.titleSmall, color = c.onSecondaryContainer)
                    Text("api_id ${par.apiId} · api_hash ${par.apiHash.take(4)}…${par.apiHash.takeLast(4)}",
                        style = MaterialTheme.typography.bodySmall, color = c.onSecondaryContainer)
                    Button(onClick = { usar(par) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp),
                        shape = RoundedCornerShape(14.dp)) { Text("Usar estos códigos") }
                }
            }
        }

        OutlinedTextField(id, { id = it.filter(Char::isDigit) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("api_id") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
        OutlinedTextField(hash, { hash = it.trim() }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("api_hash") },
            singleLine = true, shape = RoundedCornerShape(14.dp),
            supportingText = { Text("32 letras y números. Se guarda cifrado en este teléfono.") })
        val par = Claves.validas(id, hash)
        // Por qué no se puede guardar todavía.
        if (par == null && (id.isNotEmpty() || hash.isNotEmpty())) Text(when {
            id.isEmpty() -> "Falta el api_id."
            hash.isEmpty() -> "Falta el api_hash."
            Claves.validas(id, "0".repeat(32)) == null -> "El api_id debe tener de 5 a 10 números."
            else -> "El api_hash debe tener 32 letras y números (te faltan ${maxOf(0, 32 - hash.length)})."
        }, style = MaterialTheme.typography.bodySmall, color = c.error, modifier = Modifier.padding(top = 4.dp))
        Button(enabled = par != null, onClick = {
            // Guarda cifrado, vacía el portapapeles y borra la sesión de la página (auditoría, D-1).
            usar(par!!)
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp), shape = RoundedCornerShape(16.dp)) {
            Text("Guardar y seguir")
        }
        if (verWeb) PaginaTelegram(alCerrar = { verWeb = false; pegar() }, alCopiarNombre = { portapapeles.setText(androidx.compose.ui.text.AnnotatedString("ARVIKO")) })
    }

    /** my.telegram.org dentro de la app, a pantalla completa. Solo navega por esa página. */
    @Composable
    private fun PaginaTelegram(alCerrar: () -> Unit, alCopiarNombre: () -> Unit) {
        val c = MaterialTheme.colorScheme
        androidx.compose.ui.window.Dialog(onDismissRequest = alCerrar,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().fillMaxHeight(), color = c.surface) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.IconButton(onClick = alCerrar) { Icon(Iconos.Cerrar, "Volver a ARVIKO") }
                        Text("Copia las claves y vuelve", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))

                    }
                    // ARVIKO te guía por pasos encima de la página (no lee ni escribe en ella).
                    GuiaClaves(alCopiar = { t -> runCatching {
                        app().getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("ARVIKO", t)) } })
                    androidx.compose.ui.viewinterop.AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { ctx ->
                        android.webkit.WebView(ctx).apply {
                            settings.javaScriptEnabled = true // la página de Telegram lo necesita para entrar
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest): Boolean =
                                    !(r.url.scheme == "https" && r.url.host == "my.telegram.org")
                            }
                            loadUrl("https://my.telegram.org/auth?to=apps")
                        }
                    })
                }
            }
        }
    }

    private var appRef: Context? = null
    private fun app(): Context = appRef!!

    /** Pasos para my.telegram.org con ARVIKO: qué poner en cada campo, con botón para copiarlo. */
    @Composable
    private fun GuiaClaves(alCopiar: (String) -> Unit) {
        val c = MaterialTheme.colorScheme
        var paso by remember { mutableStateOf(0) }
        val pasos = listOf(
            Triple("Escribe tu número con el prefijo (+53…) y toca «Next». Pide el código UNA vez: te llega a Telegram.", null, null),
            Triple("Escribe el código que te llegó y toca «Sign In». Luego toca «API development tools».", null, null),
            Triple("En «App title» pon ARVIKO Shop. En «Short name» pon arvikoshop.", "ARVIKO Shop", "arvikoshop"),
            Triple("En «Platform» elige Android. Deja «URL» vacío y toca «Create application».", null, null),
            Triple("Verás «App api_id» y «App api_hash». Mantén pulsado cada uno, cópialo y toca la X de arriba para volver.", null, null),
        )
        Surface(color = c.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                arviko.app.ui.Mascota(if (paso == pasos.lastIndex) arviko.app.ui.Escena.SORPRESA else arviko.app.ui.Escena.BUSCAR, 56.dp)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Paso ${paso + 1} de ${pasos.size}", style = MaterialTheme.typography.labelMedium, color = c.onSecondaryContainer)
                    Text(pasos[paso].first, style = MaterialTheme.typography.bodySmall, color = c.onSecondaryContainer)
                    Row {
                        pasos[paso].second?.let { v -> TextButton(onClick = { alCopiar(v) }) { Text("Copiar «$v»") } }
                        pasos[paso].third?.let { v -> TextButton(onClick = { alCopiar(v) }) { Text("Copiar «$v»") } }
                    }
                    Row {
                        if (paso > 0) TextButton(onClick = { paso-- }) { Text("Atrás") }
                        if (paso < pasos.lastIndex) TextButton(onClick = { paso++ }) { Text("Siguiente") }
                    }
                }
            }
        }
    }

    @Composable
    private fun Cargando(texto: String) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }

    /** Número → Código → Contraseña, con el paso actual resaltado. */
    @Composable
    private fun Pasos(actual: Int) {
        val c = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Número", "Código", "Contraseña").forEachIndexed { i, nombre ->
                val n = i + 1
                val activo = n == actual
                val hecho = n < actual
                Box(Modifier.size(26.dp).clip(CircleShape).background(when { activo -> c.primary; hecho -> c.secondaryContainer; else -> c.surfaceContainerHighest }),
                    contentAlignment = Alignment.Center) {
                    if (hecho) Icon(Iconos.Hecho, null, Modifier.size(14.dp), tint = c.onSecondaryContainer)
                    else Text("$n", style = MaterialTheme.typography.labelMedium, color = if (activo) c.onPrimary else c.onSurfaceVariant)
                }
                Text(nombre, style = MaterialTheme.typography.labelMedium, color = if (activo) c.onSurface else c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp))
                if (n < 3) HorizontalDivider(Modifier.weight(1f).padding(horizontal = 8.dp), color = c.outlineVariant)
            }
        }
    }

    @Composable
    private fun Paso(etiqueta: String, ayuda: String, valor: String, alCambiar: (String) -> Unit, teclado: KeyboardType, trabajando: Boolean,
                     boton: String, oculto: Boolean = false, delante: (@Composable () -> Unit)? = null, alEnviar: () -> Unit) {
        Column {
            var ver by remember { mutableStateOf(false) }
            OutlinedTextField(valor, alCambiar, Modifier.fillMaxWidth(), label = { Text(etiqueta) }, singleLine = true, leadingIcon = delante,
                supportingText = { Text(ayuda) }, shape = RoundedCornerShape(14.dp),
                // Sin autocorrección: algunos teclados meten un espacio tras el punto.
                keyboardOptions = KeyboardOptions(keyboardType = teclado, autoCorrectEnabled = false),
                visualTransformation = if (oculto && !ver) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (oculto) ({
                    androidx.compose.material3.IconButton(onClick = { ver = !ver }) {
                        Icon(if (ver) Iconos.Ocultar else Iconos.Ver, if (ver) "Ocultar contraseña" else "Ver contraseña")
                    }
                }) else null)
            Button(onClick = alEnviar, enabled = !trabajando && valor.isNotBlank(), shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) { Text(if (trabajando) "Un momento…" else boton) }
        }
    }

    /** Bandera y prefijo delante del número; al tocarlo, la lista de países. */
    @Composable
    private fun SelectorPais(pais: Pais, alElegir: (Pais) -> Unit) {
        var abierto by remember { mutableStateOf(false) }
        Box {
            Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Cambiar país") { abierto = true }
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(pais.bandera, style = MaterialTheme.typography.titleMedium)
                Text(" ${pais.prefijo}", style = MaterialTheme.typography.bodyLarge)
                Icon(Iconos.Abajo, null, Modifier.size(16.dp).padding(start = 2.dp))
            }
            androidx.compose.material3.DropdownMenu(abierto, { abierto = false }, Modifier.height(360.dp)) {
                Paises.todos.forEach { p ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("${p.bandera}  ${p.nombre}  ${p.prefijo}") },
                        onClick = { alElegir(p); abierto = false })
                }
            }
        }
    }

    /** Un grupo como fila seleccionable: fondo y marca cuando está elegido. */
    @Composable
    private fun FilaGrupo(g: ClienteTelegram.GrupoTg, elegido: Boolean, alCambiar: (Boolean) -> Unit) {
        val c = MaterialTheme.colorScheme
        val fondo by animateColorAsState(if (elegido) c.primaryContainer else c.surfaceContainerHigh, label = "fondo")
        Surface(color = fondo, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { alCambiar(!elegido) }) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(arviko.app.ui.grupoCorto(g.nombre), style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                        color = if (elegido) c.onPrimaryContainer else c.onSurface)
                    if (g.archivado) Text("En chats archivados", style = MaterialTheme.typography.labelSmall,
                        color = if (elegido) c.onPrimaryContainer.copy(alpha = 0.8f) else c.onSurfaceVariant)
                }
                Box(Modifier.size(24.dp).clip(CircleShape).background(if (elegido) c.primary else Color.Transparent), contentAlignment = Alignment.Center) {
                    if (elegido) Icon(Iconos.Hecho, null, Modifier.size(16.dp), tint = c.onPrimary)
                    else Box(Modifier.size(22.dp).clip(CircleShape).background(c.outlineVariant))
                }
            }
        }
    }
}
