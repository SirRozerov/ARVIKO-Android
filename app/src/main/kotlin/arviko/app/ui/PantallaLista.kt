package arviko.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import arviko.app.ArvikoApp
import arviko.datos.RepositorioCompras
import arviko.datos.entidades.ElementoListaEntidad
import kotlinx.coroutines.launch
import java.util.Locale

internal val ES_LISTA = Locale.forLanguageTag("es-ES")
internal fun importe(v: Double) = if (v % 1.0 == 0.0) String.format(ES_LISTA, "%,.0f", v) else String.format(ES_LISTA, "%,.2f", v)

/** Lista de la compra: lo que piensas comprar, con el total estimado por moneda. */
@Composable
fun PantallaLista(app: ArvikoApp, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    var lista by remember { mutableStateOf<List<ElementoListaEntidad>>(emptyList()) }
    var noDisponibles by remember { mutableStateOf<Map<Triple<Long, Long, Int>, String>>(emptyMap()) }
    var masBaratas by remember { mutableStateOf<Map<Long, arviko.datos.FilaOferta>>(emptyMap()) }
    fun recargar() = alcance.launch {
        lista = app.compras.lista(); noDisponibles = app.guardados.noDisponibles()
        masBaratas = runCatching { app.compras.masBaratas(lista) }.getOrDefault(emptyMap())
    }
    LaunchedEffect(app.tareas.terminadas) { recargar() }
    val total = RepositorioCompras.total(lista)

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        item { Encabezado("Lista de la compra", subtitulo = "Añade ofertas desde Buscar con el botón +.", escena = Escena.COMPRAR) }
        if (lista.isEmpty()) item { Vacio("Tu lista está vacía", "Cuando veas una oferta que te interese, tócala y pulsa «Añadir a la lista».", Escena.COMPRAR) }
        // Todo comprado: ARVIKO lo celebra.
        if (lista.isNotEmpty() && lista.all { it.hecho }) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Mascota(Escena.BAILE, 96.dp)
                Text("¡Lo compraste todo!", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(lista, key = { it.id }) { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(e.hecho, { v -> alcance.launch { app.compras.marcar(e.id, v); recargar() } })
                Column(Modifier.weight(1f)) {
                    Text((if (e.unidades > 1) "${e.unidades} × " else "") + e.producto.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (e.hecho) TextDecoration.LineThrough else null,
                        color = if (e.hecho) c.onSurfaceVariant else c.onSurface)
                    Text(grupoCorto(e.grupo), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    // Lista inteligente: dónde sale más barato esta semana.
                    masBaratas[e.id]?.let { m ->
                        Text("Más barato en ${grupoCorto(m.grupo)}: " + (unitarioCorto(m) ?: (importe(m.precioCentimos!! / 100.0) + " CUP")),
                            style = MaterialTheme.typography.labelMedium, color = c.secondary)
                    }
                    noDisponibles[Triple(e.grupoId, e.mensajeIdOrigen, e.indice)]?.let { m ->
                        Text(if (m == "AGOTADA") "Agotado" else "Ya no disponible: el anuncio se borró",
                            style = MaterialTheme.typography.labelMedium, color = c.error)
                    }
                }
                e.precioCentimos?.let {
                    Text(importe(it * e.unidades / 100.0) + " " + (e.moneda ?: ""),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = CIFRAS))
                }
                IconButton(onClick = { alcance.launch { app.compras.unidades(e.id, e.unidades + 1); recargar() } }) {
                    Icon(Iconos.Mas, "Una unidad más", Modifier.size(18.dp))
                }
                IconButton(onClick = { alcance.launch { app.compras.quitar(e.id); recargar() } }) {
                    Icon(Iconos.Cerrar, "Quitar de la lista", Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = c.outlineVariant)
        }
        if (lista.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.End) {
                Text("Total estimado", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                total.porMoneda.forEach { (m, v) ->
                    Text(importe(v) + " " + m, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = CIFRAS), color = c.secondary)
                }
                // Todo junto en CUP y en USD, con la tasa que se use.
                val tasa = Conversion.tasaUsdLista()
                if (tasa != null && total.porMoneda.keys.all { it == "CUP" || it == "USD" } && total.porMoneda.isNotEmpty()) {
                    val (t, origen) = tasa
                    val enCup = (total.porMoneda["CUP"] ?: 0.0) + (total.porMoneda["USD"] ?: 0.0) * t
                    if (total.porMoneda.size > 1 || total.porMoneda.containsKey("CUP")) {
                        Text("En total ≈ " + importe(enCup) + " CUP · ≈ " + importe(enCup / t) + " USD",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = CIFRAS), modifier = Modifier.padding(top = 6.dp))
                        Text("A " + importe(t) + " CUP por USD (" + origen + ")", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                } else if (tasa == null && total.porMoneda.isNotEmpty())
                    Text("Total en CUP y USD: tasa sin configurar (escríbela en Ajustes → Precios y unidades).",
                        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                if (total.sinPrecio > 0) Text("${total.sinPrecio} sin precio", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    if (lista.any { it.hecho }) TextButton(onClick = { alcance.launch { app.compras.quitarHechos(); recargar() } }) { Text("Quitar lo comprado") }
                    Button(onClick = {
                        val texto = RepositorioCompras.textoLista(lista, ::importe)
                        runCatching {
                            contexto.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), "Compartir lista"))
                        }
                    }) { Icon(Iconos.Compartir, null, Modifier.size(18.dp)); Text("  Compartir") }
                }
            }
        }
    }
}
