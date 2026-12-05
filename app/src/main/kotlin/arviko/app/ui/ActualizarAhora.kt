package arviko.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import arviko.app.Actualizador
import arviko.app.ErrorActualizacion
import arviko.datos.ApkPublicado
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** Pasos de «Actualizar ahora». */
private sealed interface PasoActualizar {
    data object Buscando : PasoActualizar
    data class Confirmar(val apk: ApkPublicado) : PasoActualizar
    data class Descargando(val hecho: Long, val total: Long) : PasoActualizar
    data object Comprobando : PasoActualizar
    data class Permiso(val archivo: File) : PasoActualizar
    data class Listo(val archivo: File) : PasoActualizar
    data class Fallo(val mensaje: String) : PasoActualizar
}

private fun mb(bytes: Long) = String.format(java.util.Locale.forLanguageTag("es-ES"), "%.0f MB", bytes / 1_048_576.0)

/**
 * «Actualizar ahora», paso a paso y siempre con salida: confirma el tamaño antes de gastar datos,
 * muestra el avance, comprueba la huella y la firma, pide el permiso de Android solo si hace falta y
 * abre el instalador. Si algo falla, ofrece reintentar o ir a GitHub. [alGithub] abre la página de la versión.
 */
@Composable
fun ActualizarAhora(version: String, alGithub: () -> Unit, alCerrar: () -> Unit) {
    val c = LocalContext.current
    val alcance = rememberCoroutineScope()
    var paso by remember { mutableStateOf<PasoActualizar>(PasoActualizar.Buscando) }
    var trabajo by remember { mutableStateOf<Job?>(null) }

    fun buscar() {
        paso = PasoActualizar.Buscando
        trabajo = alcance.launch {
            paso = try {
                Actualizador.apkDe(version)?.let { PasoActualizar.Confirmar(it) }
                    ?: PasoActualizar.Fallo("Esta versión no trae un archivo que ARVIKO pueda comprobar. Descárgala desde GitHub.")
            } catch (e: ErrorActualizacion) { PasoActualizar.Fallo(e.message.orEmpty()) }
            catch (e: java.io.IOException) { PasoActualizar.Fallo("Sin conexión o GitHub no responde. Prueba más tarde.") }
        }
    }
    fun seguir(archivo: File) {
        paso = if (Actualizador.tienePermiso(c)) {
            runCatching { Actualizador.abrirInstalador(c, archivo) }
                .fold({ PasoActualizar.Listo(archivo) }, { PasoActualizar.Fallo("No se pudo abrir el instalador de Android.") })
        } else PasoActualizar.Permiso(archivo)
    }
    fun descargar(apk: ApkPublicado) {
        paso = PasoActualizar.Descargando(0, apk.bytes)
        trabajo = alcance.launch {
            paso = try {
                val f = Actualizador.descargar(c, apk) { h, t -> paso = PasoActualizar.Descargando(h, t) }
                paso = PasoActualizar.Comprobando
                if (!Actualizador.esActualizacionLegitima(c, f)) {
                    f.delete()
                    PasoActualizar.Fallo("El archivo no está firmado por ARVIKO o no es más nuevo que el tuyo. No se instala, por seguridad.")
                } else { seguir(f); paso }
            } catch (e: ErrorActualizacion) { PasoActualizar.Fallo(e.message.orEmpty()) }
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { buscar() }
    // Al volver del ajuste del permiso, se sigue solo si ya se dio.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            val p = paso
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME && p is PasoActualizar.Permiso && Actualizador.tienePermiso(c)) seguir(p.archivo)
        }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }
    fun cancelar() { trabajo?.cancel(); alCerrar() }

    val p = paso
    val (escena, titulo, texto) = when (p) {
        PasoActualizar.Buscando -> Triple(Escena.BUSCAR, "Preparando…", "Buscando la versión $version en GitHub.")
        is PasoActualizar.Confirmar -> Triple(Escena.ANUNCIO, "¿Descargar la versión $version?",
            "Ocupa ${mb(p.apk.bytes)}. Gasta datos: mejor con Wi-Fi.\n\nARVIKO comprobará que el archivo es el original y después Android te preguntará si quieres instalarlo.")
        is PasoActualizar.Descargando -> Triple(Escena.BAILE, "Descargando…", "${mb(p.hecho)} de ${mb(p.total)}. Si se corta, sigue donde iba.")
        PasoActualizar.Comprobando -> Triple(Escena.CANDADO, "Comprobando…", "ARVIKO revisa que el archivo es el original y está firmado por ARVIKO.")
        is PasoActualizar.Permiso -> Triple(Escena.CANDADO, "Falta un permiso",
            "Android pide que permitas a ARVIKO abrir el instalador («Instalar apps desconocidas» o «Permitir de esta fuente»). " +
                "Actívalo en la pantalla que se abre y vuelve atrás. Solo sirve para instalar las versiones de ARVIKO.")
        is PasoActualizar.Listo -> Triple(Escena.SALUDO, "¡Ya casi!", "Toca «Instalar» en la pantalla de Android. Tus datos se conservan.")
        is PasoActualizar.Fallo -> Triple(Escena.SORPRESA, "No se pudo actualizar", p.mensaje)
    }
    AlertDialog(
        onDismissRequest = { if (p !is PasoActualizar.Descargando) cancelar() },
        icon = { Mascota(escena, 80.dp) },
        title = { Text(titulo, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(texto, style = MaterialTheme.typography.bodyLarge)
                if (p is PasoActualizar.Descargando) LinearProgressIndicator(progress = { (p.hecho.toFloat() / p.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                if (p is PasoActualizar.Buscando || p is PasoActualizar.Comprobando)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        },
        // Botones uno debajo de otro, anchos y altos: fáciles de tocar con letra grande.
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ancho = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                when (p) {
                    is PasoActualizar.Confirmar -> Button(onClick = { descargar(p.apk) }, modifier = ancho) { Text("Descargar ${mb(p.apk.bytes)}") }
                    is PasoActualizar.Permiso -> Button(onClick = { Actualizador.abrirPermiso(c) }, modifier = ancho) { Text("Abrir el permiso") }
                    is PasoActualizar.Listo -> Button(onClick = { seguir(p.archivo) }, modifier = ancho) { Text("Abrir el instalador otra vez") }
                    is PasoActualizar.Fallo -> Button(onClick = { buscar() }, modifier = ancho) { Text("Reintentar") }
                    else -> {}
                }
                if (p is PasoActualizar.Fallo || p is PasoActualizar.Confirmar)
                    TextButton(onClick = { alGithub(); cancelar() }, modifier = ancho) { Text("Ir a GitHub") }
                TextButton(onClick = ::cancelar, modifier = ancho) {
                    Text(when (p) { is PasoActualizar.Descargando, PasoActualizar.Buscando -> "Cancelar"; is PasoActualizar.Listo -> "Cerrar"; else -> "Ahora no" })
                }
            }
        },
    )
}
