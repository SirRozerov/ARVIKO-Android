@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package arviko.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import arviko.app.ArvikoApp
import arviko.datos.FilaOferta
import arviko.datos.RepositorioOfertas
import arviko.datos.entidades.GrupoEntidad
import arviko.motor.busqueda.Orden
import arviko.motor.reglas.Detalle
import arviko.motor.reglas.DetectorDetalles
import arviko.motor.reglas.TipoDetalle
import kotlinx.coroutines.launch

/** Filtros de Buscar. Lo que se escribe en la búsqueda («hasta 3000») tiene prioridad. */
@Immutable
data class Filtros(
    val precioMin: Double? = null,
    val precioMax: Double? = null,
    val soloDomicilio: Boolean = false,
    val grupoId: Long? = null,
    /** Lo más reciente primero por defecto (decisión del proyecto, 3 dic 2026). */
    val orden: Orden = Orden.FECHA,
    /** 0 = todo, 1 = solo hoy, 7 = últimos 7 días. */
    val dias: Int = 0,
    val excluirGrupoId: Long? = null,
    val ocultarDudosos: Boolean = false,
) {
    val activos: Int get() = listOf(precioMin != null || precioMax != null, soloDomicilio, grupoId != null, orden != Orden.FECHA,
        dias != 0, excluirGrupoId != null, ocultarDudosos).count { it }
}

val TIPOS_EN_TARJETA = setOf(TipoDetalle.DOMICILIO, TipoDetalle.PAGO, TipoDetalle.ESTADO, TipoDetalle.GARANTIA)

/** «Nuevo/usado» solo tiene sentido en artículos, no en comida, medicinas ni divisas. */
fun detallesParaMostrar(f: FilaOferta): List<Detalle> = DetectorDetalles.decodificar(f.detalles).filter { d ->
    d.tipo != TipoDetalle.ESTADO || f.categoria !in setOf("alimentos", "medicamentos", "insumos_medicos", "divisas", "aseo", "bebidas")
}

@Composable
fun EtiquetaDetalle(d: Detalle) {
    val c = MaterialTheme.colorScheme
    val a = LocalAvisos.current
    when (d.tipo) {
        TipoDetalle.DOMICILIO -> if (d.texto == "Sin domicilio") Etiqueta(d.texto, Iconos.Domicilio, a.neutroFondo, a.neutroTexto)
            else Etiqueta(d.texto, Iconos.Domicilio, c.secondaryContainer, c.onSecondaryContainer)
        TipoDetalle.PAGO -> Etiqueta(d.texto, Iconos.Pago, c.primaryContainer, c.onPrimaryContainer)
        TipoDetalle.BILLETES -> Etiqueta(d.texto, Iconos.Pago, a.dudosoFondo, a.dudosoTexto)
        TipoDetalle.PRESENTACION -> Etiqueta(d.texto, Iconos.Compra, c.tertiaryContainer, c.onTertiaryContainer)
        else -> Etiqueta(d.texto, null, a.neutroFondo, a.neutroTexto)
    }
}

/** Todo lo que se sabe de una oferta, con el texto del anuncio (sin teléfonos ni enlaces). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaDetalle(app: ArvikoApp, f: FilaOferta, veces: Int, alCerrar: () -> Unit, alComparar: () -> Unit, alContactar: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var texto by remember { mutableStateOf<String?>(null) }
    var cargado by remember { mutableStateOf(false) }
    var linea by remember { mutableStateOf<String?>(null) }
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val alcance = androidx.compose.runtime.rememberCoroutineScope()
    var historial by remember { mutableStateOf<arviko.datos.SerieProducto?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var crearAlerta by remember { mutableStateOf(false) }
    var confirmarOcultar by remember { mutableStateOf(false) }
    LaunchedEffect(f.ofertaId, "historial") {
        historial = app.tendencias.serie(f.producto, app.ciudad, java.time.LocalDate.now(), 30,
            if (f.tipo == "COMPRA") "COMPRA" else "VENTA")
    }
    LaunchedEffect(f.ofertaId) {
        texto = app.repositorio.textoDe(f); cargado = true
        // La línea concreta de esta oferta: se vuelve a leer el anuncio (rápido, sin tocar la base).
        linea = texto?.let { t ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                arviko.motor.extraccion.ExtractorOfertas().extraer(arviko.motor.modelo.Publicacion("", "", null, t)).ofertas
                    .getOrNull(f.indice)?.textoSegmento?.takeIf { it.isNotBlank() && it.trim() != t.trim() }
            }
        }
    }
    ModalBottomSheet(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.Bottom) {
                // Precio y moneda saltan de línea si la letra es muy grande.
                androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.Bottom) {
                    // Sin precio no se grita: va en gris y más pequeño (prueba de la 0.18, se veía como un error).
                    val importe = importeTexto(f)
                    Text(importe ?: if (f.categoria == "divisas") "Tasa sin indicar" else "Sin precio",
                        style = if (importe != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                        color = if (importe != null) androidx.compose.ui.graphics.Color.Unspecified else c.onSurfaceVariant)
                    if (f.precioCentimos != null) Text(monedaTexto(f), style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp))
                }
                // ARVIKO busca contigo; si es lo más barato de ese producto, se sorprende.
                var masBarata by remember(f.ofertaId) { mutableStateOf(false) }
                LaunchedEffect(f.ofertaId) {
                    masBarata = runCatching {
                        app.repositorio.comparar(f.producto).grupos.firstOrNull { it.moneda == f.moneda && it.unidadBase == f.unidadBase }
                            ?.filas?.firstOrNull()?.ofertaId == f.ofertaId
                    }.getOrDefault(false)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Mascota(if (masBarata) Escena.SORPRESA else Escena.BUSCAR, 64.dp)
                    if (masBarata) Text("¡La más barata!", style = MaterialTheme.typography.labelSmall, color = c.secondary)
                }
            }
            Text(nombreProducto(f.producto), style = MaterialTheme.typography.titleLarge)
            RepositorioOfertas.accionDivisa(f)?.let {
                Etiqueta(it, if (f.tipo == "COMPRA") Iconos.Compra else Iconos.Pago, c.secondaryContainer, c.onSecondaryContainer)
            }
            listOfNotNull(cantidadTexto(f), unitarioCorto(f)).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }

            val detalles = detallesParaMostrar(f)
            if (detalles.isNotEmpty()) {
                Text("Detalles", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    detalles.forEach { EtiquetaDetalle(it) }
                }
                // Las condiciones (límite del domicilio…) solo aquí, no en la tarjeta de la lista.
                detalles.filter { it.condicion != null }.forEach {
                    Text(it.completo.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyMedium,
                        color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }

            Text("Publicado", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            Text("${grupoCorto(f.grupo)} · ${fechaRelativa(f)} (${fechaTexto(f)})" + if (veces > 1) " · publicado $veces veces" else "", style = MaterialTheme.typography.bodyMedium)
            if (posiblementeVendido(f)) Text("Posiblemente vendido: tiene más de 7 días y no se ha vuelto a publicar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val avisos = buildList {
                if (f.medicamentoControlado) add("Medicamento controlado: su venta sin receta puede ser ilegal.")
                else if (f.esMedicamento) add("Medicamento: comprueba receta, origen y caducidad.")
                if (f.precioDudoso) add("Precio dudoso: muy por debajo de lo habitual para este producto.")
                if (f.monedaSupuesta) add("El anuncio no dice la moneda: se supone ${f.moneda}.")
            }
            avisos.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }

            linea?.let { l ->
                Text("Esta oferta", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                Surface(color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(l, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(12.dp))
                }
            }
            Text("Anuncio completo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            Surface(color = c.surfaceContainerHigh, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    when {
                        !cargado -> "…"
                        texto == null -> "El texto de este anuncio se borró al cumplir 30 días; se conservan solo sus precios."
                        else -> texto!!
                    },
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp),
                )
            }
            Text("Sin teléfonos ni enlaces: para hablar con quien publicó el anuncio, «Contactar» abre el mensaje en Telegram.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            // Historial del precio de este producto (30 días, tus grupos de la ciudad elegida).
            historial?.takeIf { s -> s.puntos.count { it.second != null } >= 2 }?.let { s ->
                Text("Precio en los últimos 30 días", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                val k = if (s.unidad.endsWith("kg") && Peso.librasEnListas) Peso.KG_POR_LB else 1.0
                GraficoSerie(s.puntos.map { (d, v) -> d to v?.times(k) }, unidad = if (k != 1.0) s.unidad.replace("kg", "lb") else s.unidad)
            }

            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = alComparar) { Icon(Iconos.Comparar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Comparar") }
                if (RepositorioOfertas.enlaceTelegram(f) != null) FilledTonalButton(onClick = alContactar) {
                    Icon(Iconos.Mensaje, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Contactar")
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { mensaje = "Añadido a la lista de la compra."; app.tareas.enSegundoPlano { app.compras.anadir(f) } }) {
                    Icon(Iconos.Mas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Añadir a la lista")
                }
                TextButton(onClick = {
                    val texto = "${nombreProducto(f.producto)}: " + (importeTexto(f)?.let { "$it ${monedaTexto(f)}" } ?: "sin precio") +
                        (cantidadTexto(f)?.let { " · $it" } ?: "") + (unitarioCorto(f)?.let { " ($it)" } ?: "") +
                        "\n${grupoCorto(f.grupo)} · ${fechaTexto(f)}" +
                        // Enlace al mensaje original (se abre a quien esté en el grupo). Sin teléfonos ni nombres.
                        (RepositorioOfertas.enlaceTelegram(f)?.let { "\nAnuncio: $it" } ?: "") + "\nVisto en ARVIKO"
                    runCatching { contexto.startActivity(android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto), "Compartir oferta")) }
                }) { Icon(Iconos.Compartir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Compartir") }
                TextButton(onClick = { crearAlerta = true }) {
                    Icon(Iconos.Campana, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Alerta de precio")
                }
                TextButton(onClick = { confirmarOcultar = true }) {
                    Icon(Iconos.Ocultar, null, Modifier.size(18.dp), tint = c.error); Spacer(Modifier.width(6.dp)); Text("Esto está mal", color = c.error)
                }
            }
            mensaje?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.secondary, modifier = Modifier.padding(top = 4.dp)) }
        }
    }

    if (crearAlerta) DialogoAlerta(f, alCerrar = { crearAlerta = false }) { a ->
        crearAlerta = false
        alcance.launch { app.compras.crearAlerta(a); mensaje = "Alerta creada: te avisaré cuando aparezca." }
    }
    // «Mal leída» (0.19): la persona dice QUÉ está mal; se guarda solo en el teléfono como ejemplo para
    // mejorar el lector, y se puede compartir a mano desde Ajustes → Alertas.
    if (confirmarOcultar) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmarOcultar = false },
        title = { Text("¿Qué está mal?") },
        text = {
            Column {
                Text("La oferta deja de salir y queda guardada en tu teléfono como ejemplo para mejorar ARVIKO. Puedes volver a mostrarla en Ajustes.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                MOTIVOS_MAL_LEIDA.forEach { m ->
                    androidx.compose.material3.OutlinedButton(onClick = {
                        confirmarOcultar = false
                        alcance.launch { app.compras.ocultar(f, m); alCerrar() }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 2.dp)) { Text(m) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { confirmarOcultar = false }) { Text("Cancelar") } },
    )
}

/** Crear una alerta: «avísame si baja de…» o «si sube de…», por libra/kg/unidad o por precio total. */
@Composable
fun DialogoAlerta(f: FilaOferta, alCerrar: () -> Unit, alCrear: (arviko.datos.entidades.AlertaEntidad) -> Unit) {
    val porUnidad = f.precioUnitario != null
    val libras = f.unidadBase == "kg" && Peso.librasEnListas
    val actual = unitario(f, libras)?.first ?: f.precioCentimos?.div(100.0)
    val unidadTexto = if (porUnidad) (unitario(f, libras)?.second ?: "") else "en total"
    var baja by remember { mutableStateOf(f.tipo != "COMPRA") }
    var texto by remember { mutableStateOf(actual?.let { "%.0f".format(it) } ?: "") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Alerta de precio: ${nombreProducto(f.producto)}") },
        text = {
            Column {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(baja, { baja = true }, { Text("Si baja de") })
                    FilterChip(!baja, { baja = false }, { Text("Si sube de") })
                }
                OutlinedTextField(texto, { texto = it.filter(Char::isDigit).take(7) }, Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("CUP " + if (porUnidad) "por $unidadTexto" else unidadTexto) }, singleLine = true,
                    supportingText = { if (texto.isEmpty()) Text("Escribe el precio para poder crear la alerta.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("Se comprueba cada vez que se leen tus grupos (o importas), con los anuncios nuevos. Te avisa con una notificación.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(enabled = texto.toDoubleOrNull() != null, onClick = {
            val v = texto.toDouble()
            // Se guarda por la unidad base (kg): si se escribió por libra, se convierte.
            val valor = if (porUnidad && libras) v / Peso.KG_POR_LB else v
            alCrear(arviko.datos.entidades.AlertaEntidad(producto = f.producto, sentido = if (baja) "BAJA" else "SUBE", valor = valor,
                porUnidad = porUnidad, tipo = if (f.tipo == "COMPRA") "COMPRA" else "VENTA"))
        }) { Text("Crear alerta") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaFiltros(actuales: Filtros, grupos: List<GrupoEntidad>, alCerrar: () -> Unit, alAplicar: (Filtros) -> Unit) {
    val c = MaterialTheme.colorScheme
    var min by remember { mutableStateOf(actuales.precioMin?.let { formatoNumero(it) } ?: "") }
    var max by remember { mutableStateOf(actuales.precioMax?.let { formatoNumero(it) } ?: "") }
    var domicilio by remember { mutableStateOf(actuales.soloDomicilio) }
    var grupo by remember { mutableStateOf(actuales.grupoId) }
    var orden by remember { mutableStateOf(actuales.orden) }
    var dias by remember { mutableStateOf(actuales.dias) }
    var excluir by remember { mutableStateOf(actuales.excluirGrupoId) }
    var sinDudosos by remember { mutableStateOf(actuales.ocultarDudosos) }
    ModalBottomSheet(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainer) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Filtros", style = MaterialTheme.typography.headlineSmall)

            Text("Ordenar", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Orden.FECHA to "Más reciente", Orden.PRECIO to "Más barato", Orden.PRECIO_DESC to "Más caro", Orden.PRECIO_UNITARIO to "Precio por libra/l/u")
                    .forEach { (o, t) -> FilterChip(selected = orden == o, onClick = { orden = o }, label = { Text(t) }) }
            }

            Text("Fecha", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Todo", 1 to "Solo hoy", 7 to "Últimos 7 días").forEach { (d, t) -> FilterChip(selected = dias == d, onClick = { dias = d }, label = { Text(t) }) }
            }

            Text("Precio", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(min, { min = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, Modifier.weight(1f),
                    label = { Text("Desde") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(max, { max = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, Modifier.weight(1f),
                    label = { Text("Hasta") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Text("En la moneda de cada anuncio (normalmente CUP).", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Solo con domicilio", style = MaterialTheme.typography.bodyLarge)
                    Text("Anuncios que dicen que llevan a casa.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Switch(domicilio, { domicilio = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ocultar precios dudosos", style = MaterialTheme.typography.bodyLarge)
                    Text("Los muy por debajo de lo habitual.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                Switch(sinDudosos, { sinDudosos = it })
            }

            if (grupos.size > 1) {
                HorizontalDivider(color = c.outlineVariant)
                Text("Grupo", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = grupo == null, onClick = { grupo = null }, label = { Text("Todos") })
                    grupos.forEach { g -> FilterChip(selected = grupo == g.id, onClick = { grupo = g.id; if (excluir == g.id) excluir = null },
                        label = { Text(grupoCorto(g.nombre), maxLines = 1) }) }
                }
                Text("Excluir un grupo", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = excluir == null, onClick = { excluir = null }, label = { Text("Ninguno") })
                    grupos.forEach { g -> FilterChip(selected = excluir == g.id, onClick = { excluir = g.id; if (grupo == g.id) grupo = null },
                        label = { Text(grupoCorto(g.nombre), maxLines = 1) }) }
                }
            }

            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                TextButton(onClick = { alAplicar(Filtros()) }) { Text("Quitar filtros") }
                Button(onClick = {
                    alAplicar(Filtros(numero(min), numero(max), domicilio, grupo, orden, dias, excluir, sinDudosos))
                }) { Text("Aplicar") }
            }
        }
    }
}

private fun numero(s: String): Double? = s.replace(".", "").replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }
private fun formatoNumero(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString().replace('.', ',')

/** Motivos de «Esto está mal» (0.19). Se guardan tal cual en la oferta oculta. */
internal val MOTIVOS_MAL_LEIDA = listOf("El precio está mal", "El producto está mal", "No es una venta", "Está repetida", "Otra cosa")
