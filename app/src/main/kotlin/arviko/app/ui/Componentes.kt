package arviko.app.ui

import androidx.compose.foundation.Image
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
fun Encabezado(titulo: String, modifier: Modifier = Modifier, subtitulo: String? = null, escena: Escena? = null, ayuda: Ayuda? = null) {
    Row(modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // heading(): TalkBack puede saltar de título en título.
            Text(titulo, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (subtitulo != null) Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Guía corta de la pantalla, contada por ARVIKO.
            if (ayuda != null) BotonComoFunciona(ayuda, Modifier.padding(top = 2.dp))
        }
        // ARVIKO acompaña cada pantalla (Lista, Tendencias…).
        if (escena != null) MascotaCabecera(escena, if (pocoAncho()) 48.dp else 64.dp)
    }
}

/**
 * ARVIKO en la cabecera: entra con un saltito al abrir la pantalla y, si lo tocas, saluda un momento.
 * Con «Reducir animaciones» (o sin animaciones en Android) aparece quieto y sin saltos.
 */
@Composable
fun MascotaCabecera(escena: Escena, tamano: Dp) {
    val quieta = sinAnimaciones()
    var saludando by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val entrada = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (quieta) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!quieta) entrada.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 260f))
    }
    androidx.compose.runtime.LaunchedEffect(saludando) { if (saludando) { kotlinx.coroutines.delay(2_000); saludando = false } }
    Mascota(if (saludando && !quieta) Escena.SALUDO else escena, tamano,
        Modifier.graphicsLayer {
            val e = entrada.value
            translationY = (1f - e) * 24.dp.toPx()
            alpha = e.coerceIn(0f, 1f)
            scaleX = 0.85f + 0.15f * e; scaleY = scaleX
        }.clickable(onClickLabel = "Saludar a ARVIKO") { saludando = true })
}

/** Tarjeta de bloque con icono y título (Importar, Ajustes). */
@Composable
fun Bloque(titulo: String, icono: ImageVector?, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    // animateContentSize: al abrir o cerrar algo dentro, la tarjeta crece y encoge suave.
    Card(modifier.fillMaxWidth().then(if (Animaciones.reducir) Modifier else Modifier.animateContentSize()), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)) {
                if (icono != null) Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                Text(titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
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
