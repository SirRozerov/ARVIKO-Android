package arviko.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import arviko.motor.tendencias.Ciudades

/**
 * Pregunta la ciudad de un grupo. La sugerencia sale del nombre del grupo; también se puede
 * buscar el municipio o marcar «Varias ciudades». La ciudad es del grupo, no de cada anuncio.
 */
@Composable
fun DialogoCiudad(grupo: String, actual: String?, sugerencia: String?, alCerrar: () -> Unit, alElegir: (String?) -> Unit) {
    var q by remember { mutableStateOf("") }
    val lista = remember(q) { Ciudades.buscar(q) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("¿De qué ciudad es este grupo?") },
        text = {
            Column {
                Text("«$grupo». Sirve para que los precios y la tasa del dólar no se mezclen entre ciudades.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sugerencia != null && q.isEmpty()) FilterChip(selected = actual == sugerencia, onClick = { alElegir(sugerencia) },
                    label = { Text("Sugerida: $sugerencia") }, modifier = Modifier.padding(top = 8.dp))
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                    label = { Text("Buscar municipio") })
                LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 6.dp)) {
                    item {
                        Text(Ciudades.VARIAS, Modifier.fillMaxWidth().clickable { alElegir(Ciudades.VARIAS) }.padding(vertical = 10.dp),
                            color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    items(lista) { c ->
                        Text(c, Modifier.fillMaxWidth().clickable { alElegir(c) }.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { alElegir(null) }) { Text("Sin indicar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Más tarde") } },
    )
}

/** Chip «📍 Colón ▾» con las ciudades de los grupos y «Todas las ciudades». */
@Composable
fun SelectorCiudad(ciudades: List<String>, elegida: String?, alElegir: (String?) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        AssistChip(onClick = { abierto = true }, label = { Text(elegida ?: "Todas las ciudades") },
            leadingIcon = { Icon(Iconos.Lugar, null, Modifier.size(16.dp)) })
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(text = { Text("Todas las ciudades") }, onClick = { abierto = false; alElegir(null) })
            ciudades.filter { it != Ciudades.VARIAS }.forEach { c ->
                DropdownMenuItem(text = { Text(c) }, onClick = { abierto = false; alElegir(c) })
            }
        }
    }
}
