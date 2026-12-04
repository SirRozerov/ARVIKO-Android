package arviko.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import arviko.app.ArvikoApp
import kotlinx.coroutines.delay

enum class Seccion(val titulo: String, val icono: ImageVector) {
    BUSCAR("Buscar", Iconos.Buscar), TENDENCIAS("Tendencias", Iconos.Tendencias), LISTA("Lista", Iconos.Lista), IMPORTAR("Importar", Iconos.Importar),
    AJUSTES("Ajustes", Iconos.Ajustes)
}

/** Pantalla de inicio con el logo y después la navegación con barra inferior; «Comparar» se abre desde un resultado. */
@Composable
fun PantallaPrincipal(app: ArvikoApp, modo: ModoTema, alCambiarTema: (ModoTema) -> Unit,
                      letra: Float = 1f, alCambiarLetra: (Float) -> Unit = {}) {
    var inicio by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) { if (inicio) { delay(1100); inicio = false } }
    Crossfade(targetState = inicio, label = "inicio") { mostrarInicio ->
        if (mostrarInicio) PantallaInicio() else Navegacion(app, modo, alCambiarTema, letra, alCambiarLetra)
    }
}

/** Siempre sobre el fondo del logo, sea cual sea el tema. */
@Composable
fun PantallaInicio() {
    Box(Modifier.fillMaxSize().background(Marca.Fondo), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoArviko(176.dp)
            Spacer(Modifier.height(20.dp))
            Text("ARVIKO Shop", color = Marca.Cian, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
            Text("Ofertas de tus grupos, en tu teléfono", color = Marca.Cian.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
            Mascota(Escena.SALUDO, 88.dp, Modifier.padding(top = 18.dp))
        }
    }
}

@Composable
private fun Navegacion(app: ArvikoApp, modo: ModoTema, alCambiarTema: (ModoTema) -> Unit, letra: Float, alCambiarLetra: (Float) -> Unit) {
    var seccion by rememberSaveable { mutableStateOf(Seccion.BUSCAR) }
    var comparando by rememberSaveable { mutableStateOf<String?>(null) }
    // La búsqueda vive aquí para que siga ahí al volver de «Comparar» o de otra sección.
    val busqueda = remember { EstadoBusqueda() }
    LaunchedEffect(app.tareas.consultaPendiente) { if (app.tareas.consultaPendiente != null) { seccion = Seccion.BUSCAR; comparando = null } }
    Scaffold(containerColor = MaterialTheme.colorScheme.background    ) { relleno ->
        // El contenido deja sitio abajo para la barra flotante.
        val m = Modifier.padding(top = relleno.calculateTopPadding(), bottom = relleno.calculateBottomPadding() + 84.dp)
        Box(Modifier.fillMaxSize()) {
        AnimatedContent(targetState = comparando to seccion, label = "seccion",
            transitionSpec = { fadeIn() togetherWith fadeOut() }) { (comp, sec) ->
            when {
                comp != null -> PantallaComparar(app, comp, alVolver = { comparando = null }, modifier = m)
                sec == Seccion.BUSCAR -> PantallaBuscar(app, busqueda, alComparar = { comparando = it }, alImportar = { seccion = Seccion.IMPORTAR },
                    alTendencias = { seccion = Seccion.TENDENCIAS }, modifier = m)
                sec == Seccion.TENDENCIAS -> PantallaTendencias(app, modifier = m)
                sec == Seccion.LISTA -> PantallaLista(app, modifier = m)
                sec == Seccion.IMPORTAR -> PantallaImportar(app, modifier = m)
                else -> PantallaAjustes(app, modo, alCambiarTema, letra = letra, alCambiarLetra = alCambiarLetra, modifier = m)
            }
        }
        // Guía corta la primera vez que se abre la app.
        var verGuia by remember { mutableStateOf(!app.ajustes.guiaVista) }
        if (verGuia) GuiaInicial(alTerminar = { app.ajustes.guiaVista = true; verGuia = false; seccion = Seccion.IMPORTAR })
        BarraFlotante(seccion.takeIf { comparando == null }, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = relleno.calculateBottomPadding() + 12.dp, start = 24.dp, end = 24.dp)) { seccion = it; comparando = null }
        }
    }
}

/** Barra de navegación flotante en forma de píldora: solo iconos, la sección activa en una cápsula clara. */
@Composable
private fun BarraFlotante(actual: Seccion?, modifier: Modifier = Modifier, alElegir: (Seccion) -> Unit) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(modifier.fillMaxWidth().widthIn(max = 420.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = c.surfaceContainerHigh.copy(alpha = 0.94f), shadowElevation = 8.dp, tonalElevation = 2.dp) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            Seccion.entries.forEach { s ->
                val activa = s == actual
                val fondo by androidx.compose.animation.animateColorAsState(if (activa) c.primaryContainer else Color.Transparent, label = "fondo")
                Box(Modifier.weight(1f).height(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .background(fondo).clickable(onClickLabel = s.titulo) { alElegir(s) }
                    .semantics { contentDescription = s.titulo; selected = activa }, contentAlignment = Alignment.Center) {
                    Icon(s.icono, contentDescription = null, tint = if (activa) c.onPrimaryContainer else c.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/** Tres pasos para empezar; se ve una sola vez (y se puede saltar). */
@Composable
private fun GuiaInicial(alTerminar: () -> Unit) {
    val pasos = listOf(
        Triple(Iconos.Importar, "1. Conecta Telegram", "En Importar, un asistente te ayuda a crear tus claves y a entrar con tu número. ARVIKO solo lee los grupos que elijas."),
        Triple(Iconos.Buscar, "2. Busca como hablas", "«pollo hasta 900 la libra», «aceite», «dólar». Te muestra lo más barato y el precio por libra o por kilo."),
        Triple(Iconos.Campana, "3. Guarda y recibe avisos", "Añade a la lista de la compra con +, guarda búsquedas y toca la campana para que te avise de ofertas nuevas."),
    )
    var paso by remember { mutableStateOf(0) }
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.AlertDialog(
        onDismissRequest = alTerminar,
        icon = { Mascota(Escena.SALUDO, 72.dp) },
        title = { Text(pasos[paso].second) },
        text = {
            Column {
                Text(pasos[paso].third, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center) {
                    pasos.indices.forEach { i ->
                        Box(Modifier.padding(3.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (i == paso) c.secondary else c.outlineVariant))
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { if (paso < pasos.lastIndex) paso++ else alTerminar() }) {
                Text(if (paso < pasos.lastIndex) "Siguiente" else "Empezar")
            }
        },
        dismissButton = { if (paso < pasos.lastIndex) androidx.compose.material3.TextButton(onClick = alTerminar) { Text("Saltar") } },
    )
}
