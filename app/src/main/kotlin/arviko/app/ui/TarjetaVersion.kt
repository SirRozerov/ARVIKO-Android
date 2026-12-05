package arviko.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import arviko.datos.EstadoActualizacion
import kotlinx.coroutines.launch

/**
 * Versión y actualizaciones en Ajustes → Acerca de: ARVIKO, la versión instalada, un botón ancho
 * para comprobar y el resultado en su propia tarjeta (al día, versión nueva o error). Sustituye al
 * botón suelto de antes, que se veía tosco (prueba real de la 0.18, 5 dic 2026).
 */
@Composable
fun TarjetaVersion(version: String) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var estado by remember { mutableStateOf<EstadoActualizacion?>(null) }
    var comprobando by remember { mutableStateOf(false) }
    var actualizar by remember { mutableStateOf(false) }
    fun abrir(url: String) = runCatching {
        contexto.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
    val ancho = Modifier.fillMaxWidth().heightIn(min = 48.dp)

    Surface(color = c.surfaceContainerHigh, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mascota(if (comprobando) Escena.BUSCAR else Escena.REPOSO, 56.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text("ARVIKO Shop", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Versión ${version.removeSuffix("-prueba")}" + if (version.endsWith("-prueba")) " · beta" else "",
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            FilledTonalButton(onClick = {
                comprobando = true
                alcance.launch {
                    estado = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { arviko.app.comprobarActualizacion(version) }
                    comprobando = false
                }
            }, enabled = !comprobando, modifier = ancho) {
                if (comprobando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Iconos.Importar, null, Modifier.size(20.dp))
                Text(if (comprobando) "  Comprobando…" else "  Buscar actualizaciones")
            }
            AnimatedContent(estado, label = "estadoVersion") { e ->
                Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (e) {
                        is EstadoActualizacion.Nueva -> {
                            Surface(color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shape = RoundedCornerShape(16.dp)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Mascota(Escena.ANUNCIO, 44.dp)
                                    Column(Modifier.padding(start = 10.dp)) {
                                        Text("¡Hay una versión nueva!", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("ARVIKO ${e.version}. Tus datos se conservan.", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            Button(onClick = { actualizar = true }, modifier = ancho) { Text("Descargar la versión nueva") }
                            OutlinedButton(onClick = { abrir(e.enlace) }, modifier = ancho) {
                                Icon(Iconos.Github, null, Modifier.size(18.dp)); Text("  Ver en GitHub")
                            }
                            if (actualizar) ActualizarAhora(e.version, alGithub = { abrir(e.enlace) }) { actualizar = false }
                        }
                        EstadoActualizacion.AlDia -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Iconos.Hecho, null, tint = verdeAhorro(), modifier = Modifier.size(20.dp))
                            Text("  Tienes la última versión.", style = MaterialTheme.typography.bodyLarge)
                        }
                        is EstadoActualizacion.NoSePudo -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Iconos.Aviso, null, tint = c.error, modifier = Modifier.size(20.dp))
                            Text("  No se pudo comprobar: ${e.motivo}.", style = MaterialTheme.typography.bodyMedium)
                        }
                        null -> {}
                    }
                }
            }
        }
    }
}
