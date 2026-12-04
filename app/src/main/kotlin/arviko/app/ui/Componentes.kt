package arviko.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import arviko.app.R

/** El logo aprobado, tal cual (solo se escala). */
@Composable
fun LogoArviko(tamano: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo_arviko), contentDescription = "Logo de ARVIKO Shop",
        modifier = modifier.size(tamano).clip(RoundedCornerShape(tamano / 5)))
}

/** Pastilla pequeña con icono: avisos y datos de una oferta. */
@Composable
fun Etiqueta(texto: String, icono: ImageVector?, fondo: Color, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = fondo, contentColor = color) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icono != null) Icon(icono, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(texto, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Título de pantalla con subtítulo opcional. */
@Composable
fun Encabezado(titulo: String, modifier: Modifier = Modifier, subtitulo: String? = null, escena: Escena? = null) {
    Row(modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.headlineMedium)
            if (subtitulo != null) Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // ARVIKO acompaña cada pantalla (Lista, Tendencias…).
        if (escena != null) Mascota(escena, 64.dp)
    }
}

/** Tarjeta de bloque con icono y título (Importar, Ajustes). */
@Composable
fun Bloque(titulo: String, icono: ImageVector?, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)) {
                if (icono != null) Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                Text(titulo, style = MaterialTheme.typography.titleMedium)
            }
            contenido()
        }
    }
}

/** Barra de progreso de la tarea en curso (importar o recalcular), con su etapa y porcentaje. */
@Composable
fun ProgresoTarea(tareas: arviko.app.Tareas) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
    // ARVIKO piensa mientras se recalcula o se guarda una copia.
    Mascota(Escena.PENSAR, 56.dp)
    Column(Modifier.padding(start = 8.dp)) {
        val p = tareas.progreso
        Text(tareas.etapa + (p?.let { " ${(it * 100).toInt()} %" } ?: ""), style = MaterialTheme.typography.bodyMedium)
        if (p != null) androidx.compose.material3.LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        else androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        Text("Puedes cambiar de pestaña; no cierres la app hasta que termine.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
    }
}

/** Evita que el teléfono se bloquee (y Android pause la app) mientras dura una tarea larga. */
@Composable
fun MantenerPantallaEncendida(activo: Boolean) {
    val vista = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(activo) {
        vista.keepScreenOn = activo
        onDispose { vista.keepScreenOn = false }
    }
}
