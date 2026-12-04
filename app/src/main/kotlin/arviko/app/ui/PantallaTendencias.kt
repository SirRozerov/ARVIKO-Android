package arviko.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import arviko.app.ArvikoApp
import arviko.datos.CambioProducto
import arviko.datos.SerieProducto
import arviko.datos.TasaDivisa
import arviko.motor.tendencias.Referencia
import arviko.motor.tendencias.Tasas
import java.time.LocalDate
import java.util.Locale

private val ES = Locale.forLanguageTag("es-ES")
private fun cup(v: Double) = String.format(ES, "%,.0f", v)
private fun cupUnidad(v: Double) = if (v >= 100) cup(v) else String.format(ES, "%,.2f", v)
private fun diaCorto(d: Long): String {
    val f = LocalDate.ofEpochDay(d)
    val hoy = LocalDate.now()
    return when (f) { hoy -> "hoy"; hoy.minusDays(1) -> "ayer"; else -> "${f.dayOfMonth}/${f.monthValue}" }
}

/** «De tus 3 grupos» / «de Colón (2 grupos)»: de dónde sale la cifra. */
private fun origen(ciudad: String?, grupos: Int) = when {
    ciudad == null && grupos == 1 -> "de tu grupo"
    ciudad == null -> "de tus $grupos grupos"
    grupos == 1 -> "de tu grupo de $ciudad"
    else -> "de tus $grupos grupos de $ciudad"
}

@Composable
private fun Flecha(cambio: Double?) {
    val c = MaterialTheme.colorScheme
    val a = LocalAvisos.current
    if (cambio == null) return
    val (txt, color) = when {
        Tasas.esIgual(cambio) -> "= igual" to c.onSurfaceVariant
        cambio > 0 -> "▲ ${String.format(ES, "%.1f", cambio)} %" to a.medicamentoTexto
        else -> "▼ ${String.format(ES, "%.1f", -cambio)} %" to c.secondary
    }
    Text(txt, style = MaterialTheme.typography.labelLarge, color = color)
}

/** Texto de respaldo: cuántos anuncios y de qué días. */
private fun respaldo(r: Referencia): String =
    "${r.anuncios} anuncios" + if (r.dias > 1) " de ${r.dias} días" else if (r.dia != LocalDate.now().toEpochDay()) " del ${diaCorto(r.dia)}" else " de hoy"

/** Tarjeta de arriba de Buscar: el dólar de hoy en los grupos de tu ciudad. Al tocarla abre Tendencias. */
@Composable
fun TarjetaTasa(app: ArvikoApp, alAbrir: () -> Unit) {
    var tasas by remember { mutableStateOf<List<TasaDivisa>?>(null) }
    var grupos by remember { mutableStateOf(0) }
    val ciudad = app.ciudad
    LaunchedEffect(ciudad, app.tareas.terminadas) {
        tasas = app.tendencias.tasasHoy(ciudad, LocalDate.now())
        // Lo que te dan por tus dólares: la cara de quien COMPRA (decisión del proyecto, 3 dic 2026).
        Conversion.tasasHoy = tasas.orEmpty().mapNotNull { t -> t.compran?.let { t.divisa to it.mediana } }.toMap()
        grupos = app.db.dao().grupos().count { ciudad == null || it.ciudad == ciudad }
    }
    val t = tasas ?: return
    if (grupos == 0) return
    val c = MaterialTheme.colorScheme
    val usd = t.first { it.divisa == "USD" }
    var abierta by remember { mutableStateOf(false) }
    Card(onClick = { abierta = !abierta }, modifier = Modifier.fillMaxWidth().animateContentSize(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = c.primaryContainer, contentColor = c.onPrimaryContainer)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Franja: lo esencial en una línea. Al tocarla se abre con el detalle.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tasa de hoy · ${origen(ciudad, grupos)}", style = MaterialTheme.typography.labelMedium)
                    // La tasa la marca quien COMPRA dólares: es lo que recibe quien los cambia por CUP.
                    val v = usd.compran
                    if (v == null) Text("Pocos datos hoy de quien compra dólares", style = MaterialTheme.typography.titleMedium)
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("USD ${cup(v.mediana)}", style = MaterialTheme.typography.titleLarge)
                        Flecha(Tasas.cambio(usd.compranAntes?.mediana, v.mediana))
                        t.filter { it.divisa != "USD" && it.compran != null }.forEach {
                            Text("${it.divisa} ${cup(it.compran!!.mediana)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text("Lo que pagan por 1 dólar quienes compran", style = MaterialTheme.typography.bodySmall,
                        color = c.onPrimaryContainer.copy(alpha = 0.8f))
                }
                Icon(if (abierta) Iconos.Arriba else Iconos.Abajo, if (abierta) "Cerrar" else "Ver detalle", Modifier.size(20.dp))
            }
            if (abierta) {
                if (usd.venden != null || usd.compran != null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ValorTasa("Te compran 1 USD a", usd.compran, usd.compranAntes, Modifier.weight(1f))
                    ValorTasa("Te venden 1 USD a (otra cara)", usd.venden, usd.vendenAntes, Modifier.weight(1f))
                } else Text("Hacen falta al menos ${Tasas.MINIMO_ANUNCIOS} anuncios de hoy. " + if (arviko.app.telegram.Telegram.disponible) "Lee tus grupos en Importar." else "Importa una exportación más reciente.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                Text("Referencia: la mediana de los anuncios de tus grupos, no un precio exacto.",
                    style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer.copy(alpha = 0.8f), modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.TextButton(onClick = alAbrir, contentPadding = PaddingValues(0.dp)) { Text("Ver la semana en Tendencias") }
            }
        }
    }
}

@Composable
private fun ValorTasa(titulo: String, r: Referencia?, antes: Referencia?, modifier: Modifier) {
    Column(modifier) {
        Text(titulo, style = MaterialTheme.typography.bodySmall)
        if (r == null) Text("Pocos datos", style = MaterialTheme.typography.titleMedium)
        else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(cup(r.mediana), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(4.dp))
                Text("CUP", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 5.dp))
            }
            Flecha(Tasas.cambio(antes?.mediana, r.mediana))
            Text(respaldo(r), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Gráfico de línea con área en degradado, guías y animación al entrar. Los días sin anuncios
 * quedan como hueco. La escala se ajusta al rango real, pero nunca a menos del 1,5 % del valor:
 * así se ve el movimiento sin exagerar cambios de unos pocos pesos. [otra]: segunda serie
 * (la otra cara de la divisa), en otro color.
 */
@Composable
fun GraficoSerie(puntos: List<Pair<Long, Double?>>, modifier: Modifier = Modifier, unidad: String = "CUP",
                 otra: List<Pair<Long, Double?>>? = null, nombre: String? = null, nombreOtra: String? = null) {
    val c = MaterialTheme.colorScheme
    val linea = c.secondary
    val lineaOtra = c.tertiary
    var elegido by remember(puntos) { mutableStateOf<Int?>(null) }
    val rejilla = c.outlineVariant
    val valores = puntos.mapNotNull { it.second } + otra.orEmpty().mapNotNull { it.second }
    // Animación al entrar: la línea se dibuja de izquierda a derecha.
    val avance = remember(puntos) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(puntos) { avance.animateTo(1f, androidx.compose.animation.core.tween(700)) }
    Column(modifier) {
        if (valores.isEmpty()) {
            Text("Sin anuncios en estos días.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            return@Column
        }
        val min0 = valores.min(); val max0 = valores.max()
        val medio = (min0 + max0) / 2
        val rango = maxOf(max0 - min0, kotlin.math.abs(medio) * 0.015, 1.0)
        val bajo = medio - rango * 0.65
        val alto = medio + rango * 0.65
        val sel = elegido?.let { puntos.getOrNull(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (otra != null && nombre != null && nombreOtra != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Leyenda(linea, nombre); Spacer(Modifier.width(10.dp)); Leyenda(lineaOtra, nombreOtra)
            } else Text("Máx. ${cupUnidad(max0)}", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text(if (sel?.second != null) "${etiquetaDia(sel.first)}: ${cupUnidad(sel.second!!)} $unidad" else "Toca para ver un día",
                style = MaterialTheme.typography.labelMedium, color = if (sel != null) linea else c.onSurfaceVariant)
        }
        // El día más cercano al dedo, con datos. Se puede tocar o deslizar el dedo a lo largo de la gráfica.
        fun elegirEn(xDedo: Float, ancho: Int) {
            val n = puntos.size
            elegido = puntos.indices.filter { puntos[it].second != null }.minByOrNull { i ->
                val x = if (n == 1) ancho / 2f else ancho * i / (n - 1).toFloat()
                kotlin.math.abs(x - xDedo)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical = 6.dp)
            .pointerInput(puntos) { detectTapGestures { elegirEn(it.x, size.width) } }
            // Solo el arrastre horizontal: el desplazamiento vertical de la pantalla sigue funcionando.
            .pointerInput(puntos) {
                detectHorizontalDragGestures(
                    onDragStart = { elegirEn(it.x, size.width) },
                ) { cambio, _ -> cambio.consume(); elegirEn(cambio.position.x, size.width) }
            }) {
            val n = puntos.size
            fun x(i: Int) = if (n == 1) size.width / 2 else size.width * i / (n - 1)
            fun y(v: Double) = (size.height - (v - bajo) / (alto - bajo) * size.height).toFloat()
            // Guías suaves: tres líneas punteadas.
            val puntos3 = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 10f))
            listOf(0.15f, 0.5f, 0.85f).forEach { f ->
                drawLine(rejilla.copy(alpha = 0.6f), Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.5f, pathEffect = puntos3)
            }
            fun dibujar(serie: List<Pair<Long, Double?>>, color: Color, conArea: Boolean) {
                // Tramos seguidos (un hueco corta la línea), con curvas suaves entre puntos.
                val tramos = mutableListOf<MutableList<Offset>>()
                serie.forEachIndexed { i, (_, v) ->
                    if (v == null) { tramos.add(mutableListOf()); return@forEachIndexed }
                    if (tramos.isEmpty()) tramos.add(mutableListOf())
                    tramos.last().add(Offset(x(i), y(v)))
                }
                val limiteX = size.width * avance.value
                clipRect(right = limiteX) {
                    tramos.filter { it.isNotEmpty() }.forEach { t ->
                        val camino = Path().apply {
                            moveTo(t[0].x, t[0].y)
                            for (k in 1 until t.size) {
                                val a = t[k - 1]; val b = t[k]; val mx = (a.x + b.x) / 2
                                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
                            }
                        }
                        if (conArea && t.size > 1) {
                            val area = Path().apply { addPath(camino); lineTo(t.last().x, size.height); lineTo(t[0].x, size.height); close() }
                            drawPath(area, androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0f)), startY = 0f, endY = size.height))
                        }
                        drawPath(camino, color, style = Stroke(5f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        if (t.size == 1) drawCircle(color, 6f, t[0])
                    }
                }
            }
            otra?.let { dibujar(it, lineaOtra, conArea = false) }
            dibujar(puntos, linea, conArea = true)
            // Último dato y el elegido, marcados.
            puntos.indexOfLast { it.second != null }.takeIf { it >= 0 && avance.value >= 1f }?.let { i ->
                drawCircle(linea, 8f, Offset(x(i), y(puntos[i].second!!)))
            }
            elegido?.let { i ->
                val v = puntos.getOrNull(i)?.second ?: return@let
                val p = Offset(x(i), y(v))
                drawLine(linea.copy(alpha = 0.4f), Offset(p.x, 0f), Offset(p.x, size.height), 2f)
                drawCircle(linea.copy(alpha = 0.25f), 22f, p); drawCircle(linea, 10f, p)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mín. ${cupUnidad(min0)}", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Text("${diaCorto(puntos.first().first)} → ${diaCorto(puntos.last().first)}", style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun Leyenda(color: Color, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(Modifier.size(10.dp).background(color, androidx.compose.foundation.shape.CircleShape))
        Text(" $texto", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tendencias: dólar, euro y MLC de la semana y los productos que más cambian, por ciudad. */
@Composable
fun PantallaTendencias(app: ArvikoApp, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    var ciudades by remember { mutableStateOf<List<String>>(emptyList()) }
    var dias by remember { mutableStateOf(7) }
    var divisa by remember { mutableStateOf("dolar (usd)") }
    var serieDivisa by remember { mutableStateOf<SerieProducto?>(null) }
    var serieCompra by remember { mutableStateOf<SerieProducto?>(null) }
    var cambios by remember { mutableStateOf<List<CambioProducto>?>(null) }
    var producto by remember { mutableStateOf<String?>(null) }
    var serieProducto by remember { mutableStateOf<SerieProducto?>(null) }
    val ciudad = app.ciudad
    val hoy = LocalDate.now()

    LaunchedEffect(app.tareas.terminadas) { ciudades = app.tendencias.ciudades() }
    LaunchedEffect(ciudad, divisa, dias, app.tareas.terminadas) {
        // Primero quien COMPRA (lo que recibes por tus dólares); quien vende, como dato secundario.
        serieDivisa = app.tendencias.serie(divisa, ciudad, hoy, dias, "COMPRA")
        serieCompra = app.tendencias.serie(divisa, ciudad, hoy, dias, "VENTA")
    }
    LaunchedEffect(ciudad, app.tareas.terminadas) { cambios = null; cambios = app.tendencias.cambiosSemana(ciudad, hoy) }
    LaunchedEffect(producto, ciudad, dias) { serieProducto = producto?.let { app.tendencias.serie(it, ciudad, hoy, dias) } }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Encabezado("Tendencias", subtitulo = "Calculadas solo con los anuncios de tus grupos.", escena = Escena.SENALA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ciudades.isNotEmpty()) SelectorCiudad(ciudades, ciudad, app::elegirCiudad)
                FilterChip(dias == 7, { dias = 7 }, { Text("7 días") })
                FilterChip(dias == 30, { dias = 30 }, { Text("30 días") })
            }
        }
        item {
            Bloque("Divisas", Iconos.Pago) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(arviko.datos.RepositorioTendencias.DIVISAS) { (corto, canonico) ->
                        FilterChip(divisa == canonico, { divisa = canonico }, { Text(corto) })
                    }
                }
                val v = serieDivisa
                if (v == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                else {
                    ResumenSerie("Te compran a (quienes compran)", v)
                    // Las dos caras en la misma gráfica: lo que pagan quienes compran y lo que piden quienes venden.
                    val otraCara = serieCompra?.takeIf { it.referencia != null }?.puntos
                    GraficoSerie(v.puntos, Modifier.padding(top = 6.dp), unidad = v.unidad.replace("CUP por u", "CUP"),
                        otra = otraCara, nombre = "Te compran", nombreOtra = "Te venden")
                    serieCompra?.let { if (it.referencia != null) ResumenSerie("Te venden a (otra cara)", it) }
                }
            }
        }
        item {
            Bloque("Esta semana frente a la anterior", Iconos.Tendencias) {
                val l = cambios
                when {
                    l == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    l.isEmpty() -> Text("Aún no hay dos semanas de anuncios para comparar.", color = c.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    else -> {
                        Text("Toca un producto para ver su gráfico.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        l.take(15).forEachIndexed { i, ca ->
                            if (i > 0) HorizontalDivider(color = c.outlineVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    FilterChip(producto == ca.producto, { producto = if (producto == ca.producto) null else ca.producto },
                                        { Text(ca.producto.replaceFirstChar { it.uppercase() }) })
                                    val k = if (ca.unidad.endsWith("kg") && Peso.librasEnListas) Peso.KG_POR_LB else 1.0
                                    Text("${cupUnidad(ca.antes * k)} → ${cupUnidad(ca.ahora * k)} ${if (k != 1.0) ca.unidad.replace("kg", "lb") else ca.unidad}", style = MaterialTheme.typography.bodySmall,
                                        color = c.onSurfaceVariant)
                                }
                                Flecha(ca.cambio)
                            }
                            if (producto == ca.producto) serieProducto?.let { s ->
                                ResumenSerie("Referencia", s)
                                val su = enUnidadElegida(s)
                                GraficoSerie(su.puntos, Modifier.padding(bottom = 8.dp), unidad = su.unidad)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("Una referencia es la mediana de los anuncios distintos (un anuncio republicado cuenta una vez), sin valores absurdos. " +
                "Con menos de ${Tasas.MINIMO_ANUNCIOS} anuncios no se da cifra. Los datos son tan recientes como tu última lectura.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    }
}

/** Las series en kg se muestran por libra salvo que el ajuste diga kilos. */
private fun enUnidadElegida(s: SerieProducto): SerieProducto {
    if (!s.unidad.endsWith("kg") || !Peso.librasEnListas) return s
    val k = Peso.KG_POR_LB
    fun r(x: arviko.motor.tendencias.Referencia?) = x?.copy(mediana = x.mediana * k, minimo = x.minimo * k, maximo = x.maximo * k)
    return s.copy(unidad = s.unidad.replace("kg", "lb"), puntos = s.puntos.map { (d, v) -> d to v?.times(k) }, referencia = r(s.referencia),
        semanaActual = s.semanaActual?.times(k), semanaAnterior = s.semanaAnterior?.times(k))
}

@Composable
private fun ResumenSerie(titulo: String, serie: SerieProducto) {
    val s = enUnidadElegida(serie)
    val r = s.referencia
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r == null) Text("Pocos datos", style = MaterialTheme.typography.titleMedium)
            else Text("${cupUnidad(r.mediana)} ${s.unidad}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (r != null) Text("${respaldo(r)} · de ${cupUnidad(r.minimo)} a ${cupUnidad(r.maximo)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Flecha(Tasas.cambio(s.semanaAnterior, s.semanaActual))
    }
}

@Suppress("unused") private val transparente = Color.Transparent
