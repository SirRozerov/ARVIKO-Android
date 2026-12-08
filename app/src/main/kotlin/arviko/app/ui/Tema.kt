package arviko.app.ui
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Colores tomados del logo aprobado (el logo no se modifica). */
object Marca {
    val Fondo = Color(0xFF01020B)
    val Azul = Color(0xFF0A6CFF)
    val AzulClaro = Color(0xFF3D8BFF)
    val Cian = Color(0xFF1BFBFD)
    val Marino = Color(0xFF020F4F)
}

/** Modo fácil (Ajustes → Apariencia): letra y botones más grandes, para leer sin gafas. */
object ModoFacil {
    var activo by androidx.compose.runtime.mutableStateOf(false)
    /** Cuánto crece todo (botones, márgenes) y cuánto más la letra. */
    const val ESCALA = 1.12f
    const val LETRA = 1.15f
}

enum class ModoTema(val titulo: String) { OSCURO("Oscuro"), CLARO("Claro"), SISTEMA("Sistema") }

@Composable
fun ModoTema.esOscuro(): Boolean = when (this) {
    ModoTema.OSCURO -> true
    ModoTema.CLARO -> false
    ModoTema.SISTEMA -> isSystemInDarkTheme()
}

/** Estilo A, «Noche acogedora» (decisión del proyecto, 4 dic 2026): azul noche cálido, cian y dorado. */
private val Oscuro = darkColorScheme(
    primary = Color(0xFF7AA2FF), onPrimary = Color(0xFF0B1A4D),
    primaryContainer = Color(0xFF2B3A86), onPrimaryContainer = Color(0xFFE3E9FF),
    secondary = Color(0xFF5EF0E6), onSecondary = Color(0xFF00302C),
    secondaryContainer = Color(0xFF1F4B5E), onSecondaryContainer = Color(0xFFA6FFF2),
    tertiary = Color(0xFFFFD38A), onTertiary = Color(0xFF3A2600),
    background = Color(0xFF0B1026), onBackground = Color(0xFFF3F1FF),
    surface = Color(0xFF0B1026), onSurface = Color(0xFFF3F1FF),
    surfaceVariant = Color(0xFF1F2852), onSurfaceVariant = Color(0xFFA9B1D6),
    surfaceContainerLowest = Color(0xFF070B1C), surfaceContainerLow = Color(0xFF111839),
    surfaceContainer = Color(0xFF161D3F), surfaceContainerHigh = Color(0xFF1F2852),
    surfaceContainerHighest = Color(0xFF283265),
    outline = Color(0xFF3C4675), outlineVariant = Color(0xFF2A3359),
    error = Color(0xFFFF8A8A), onError = Color(0xFF3A0000),
    errorContainer = Color(0xFF4A1620), onErrorContainer = Color(0xFFFFDAD6),
)

/** Estilo B, «Día suave»: crema, tarjetas blancas, azul y turquesa. */
private val Claro = lightColorScheme(
    primary = Color(0xFF3D6BFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE6FF), onPrimaryContainer = Color(0xFF10225C),
    secondary = Color(0xFF0FA3B1), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFF7F2), onSecondaryContainer = Color(0xFF0E5E55),
    tertiary = Color(0xFFB06A00), onTertiary = Color.White,
    background = Color(0xFFFFF7EE), onBackground = Color(0xFF22264A),
    surface = Color(0xFFFFF7EE), onSurface = Color(0xFF22264A),
    surfaceVariant = Color(0xFFF2ECFF), onSurfaceVariant = Color(0xFF4C5174), // 0.20: más contraste (≈7:1) para leer con sol fuerte
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFBF6),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF2ECFF),
    surfaceContainerHighest = Color(0xFFE9E2FB),
    outline = Color(0xFFCFC8E0), outlineVariant = Color(0xFFE8E1F2),
    error = Color(0xFFC62828), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)

/** Formas más redondeadas y amables en toda la app (rediseño, etapa 1). */
private val Formas = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)

/** Colores con significado propio (avisos), que Material 3 no trae. */
@Immutable
data class ColoresAviso(
    val medicamentoFondo: Color, val medicamentoTexto: Color,
    val dudosoFondo: Color, val dudosoTexto: Color,
    val neutroFondo: Color, val neutroTexto: Color,
)

private val AvisosOscuro = ColoresAviso(
    Color(0xFF3B0E14), Color(0xFFFF8A8A),
    Color(0xFF3A2A05), Color(0xFFFFC94D),
    Color(0xFF1A2238), Color(0xFFB4BED8),
)
private val AvisosClaro = ColoresAviso(
    Color(0xFFFFE1E1), Color(0xFFB71C1C),
    Color(0xFFFFF0C7), Color(0xFF8A5A00),
    Color(0xFFE6EAF3), Color(0xFF465170),
)

val LocalAvisos = staticCompositionLocalOf { AvisosOscuro }

/** Inter (licencia OFL), fuente variable: un solo archivo con todos los pesos. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Inter = androidx.compose.ui.text.font.FontFamily(
    listOf(400 to FontWeight.Normal, 500 to FontWeight.Medium, 600 to FontWeight.SemiBold, 700 to FontWeight.Bold).map { (w, peso) ->
        androidx.compose.ui.text.font.Font(arviko.app.R.font.inter, peso,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)))
    }
)

/** Cifras de igual ancho: los precios quedan alineados en columna. */
const val CIFRAS = "tnum"

private fun tipografia(): Typography {
    val t = Typography()
    fun androidx.compose.ui.text.TextStyle.inter(peso: FontWeight? = null, espacio: Double? = null) =
        copy(fontFamily = Inter, fontWeight = peso ?: fontWeight,
            letterSpacing = espacio?.let { androidx.compose.ui.unit.TextUnit(it.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp) } ?: letterSpacing)
    return t.copy(
        displaySmall = t.displaySmall.inter(FontWeight.SemiBold, -0.5),
        headlineMedium = t.headlineMedium.inter(FontWeight.SemiBold, -0.4),
        headlineSmall = t.headlineSmall.inter(FontWeight.SemiBold, -0.3),
        titleLarge = t.titleLarge.inter(FontWeight.SemiBold, -0.2),
        titleMedium = t.titleMedium.inter(FontWeight.Medium),
        titleSmall = t.titleSmall.inter(FontWeight.Medium),
        bodyLarge = t.bodyLarge.inter(), bodyMedium = t.bodyMedium.inter(), bodySmall = t.bodySmall.inter(),
        labelLarge = t.labelLarge.inter(FontWeight.SemiBold), labelMedium = t.labelMedium.inter(FontWeight.Medium),
        labelSmall = t.labelSmall.inter(FontWeight.Medium),
    )
}

/**
 * Negro puro (0.20): en pantallas OLED (la mayoría de los móviles de gama media y alta) un píxel negro
 * va apagado y no gasta batería. Opcional: en Ajustes → Apariencia.
 */
object NegroPuro {
    var activo by androidx.compose.runtime.mutableStateOf(false)
}

private val OscuroNegro = Oscuro.copy(
    background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF07080F), surfaceContainer = Color(0xFF0D0F1C), surfaceContainerHigh = Color(0xFF161A2E),
    surfaceContainerHighest = Color(0xFF1F2440), surfaceVariant = Color(0xFF161A2E),
)

@Composable
fun TemaArviko(oscuro: Boolean = true, contenido: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAvisos provides if (oscuro) AvisosOscuro else AvisosClaro) {
        MaterialTheme(colorScheme = if (oscuro) (if (NegroPuro.activo) OscuroNegro else Oscuro) else Claro, typography = tipografia(), shapes = Formas, content = contenido)
    }
}

/**
 * Pantalla «estrecha» medida en letras: con la letra o el zoom de pantalla muy grandes (personas que
 * ven poco) cabe poco texto por línea. Entonces las filas se apilan en vez de apretar los textos,
 * que si no se parten letra a letra. Un móvil normal da unos 400; con letra al máximo, menos de 250. Por debajo de 330 se apila.
 */
@Composable
fun pocoAncho(): Boolean = anchoEnLetras() < 330f

/** Ancho de la ventana en «sp»: dp divididos por la escala de la letra. */
@Composable
fun anchoEnLetras(): Float {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val anchoPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
    return anchoPx / d.density / d.fontScale
}

/** Letra máxima de la app: la del sistema (hasta 2×) por la de Ajustes y el modo fácil, sin pasar de 2× salvo que el sistema pida más. */
fun letraTope(sistema: Float, app: Float): Float = minOf(sistema * app, maxOf(2f, sistema))
