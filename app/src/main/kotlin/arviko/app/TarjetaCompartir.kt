package arviko.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File

/**
 * Tarjeta para compartir como imagen (idea 10 de la 0.21): «Tasa de hoy» o el precio de un producto,
 * con la marca ARVIKO. Por privacidad NUNCA lleva vendedor, grupo, teléfono ni enlace al anuncio:
 * solo lo que se pasa aquí (título, cifra, detalle y fecha). Imagen pequeña (1080×1080, PNG).
 */
object TarjetaCompartir {
    data class Contenido(val titulo: String, val cifra: String, val detalle: String, val pie: String)

    const val TAMANO = 1080

    fun dibujar(c: Context, t: Contenido): Bitmap {
        val bmp = Bitmap.createBitmap(TAMANO, TAMANO, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(bmp)
        val fondo = Paint().apply {
            shader = LinearGradient(0f, 0f, TAMANO.toFloat(), TAMANO.toFloat(), 0xFF0B1030.toInt(), 0xFF0A6CFF.toInt(), Shader.TileMode.CLAMP)
        }
        lienzo.drawRect(0f, 0f, TAMANO.toFloat(), TAMANO.toFloat(), fondo)
        val inter = runCatching { androidx.core.content.res.ResourcesCompat.getFont(c, R.font.inter) }.getOrNull() ?: Typeface.DEFAULT
        fun pincel(tam: Float, color: Int, negrita: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = tam; this.color = color; typeface = Typeface.create(inter, if (negrita) Typeface.BOLD else Typeface.NORMAL)
        }
        val margen = 90f
        val ancho = TAMANO - 2 * margen
        // Marca arriba.
        lienzo.drawText("ARVIKO Shop", margen, 160f, pincel(64f, 0xFF7FE7FF.toInt(), negrita = true))
        // Título (hasta 2 líneas), cifra grande y detalle.
        var y = 360f
        partir(t.titulo, pincel(72f, 0xFFFFFFFF.toInt(), true), ancho).take(2).forEach { lienzo.drawText(it, margen, y, pincel(72f, 0xFFFFFFFF.toInt(), true)); y += 90f }
        y += 70f
        val grande = pincel(170f, 0xFFFFFFFF.toInt(), true)
        while (grande.measureText(t.cifra) > ancho && grande.textSize > 60f) grande.textSize -= 10f
        lienzo.drawText(t.cifra, margen, y + 100f, grande)
        y += 210f
        partir(t.detalle, pincel(50f, 0xFFD6E4FF.toInt()), ancho).take(3).forEach { lienzo.drawText(it, margen, y, pincel(50f, 0xFFD6E4FF.toInt())); y += 66f }
        // Pie: fecha y de dónde sale el dato.
        val caja = RectF(margen - 20f, TAMANO - 230f, TAMANO - margen + 20f, TAMANO - 110f)
        lienzo.drawRoundRect(caja, 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
        lienzo.drawText(t.pie, margen, TAMANO - 155f, pincel(40f, 0xFFFFFFFF.toInt()).also {
            while (it.measureText(t.pie) > ancho && it.textSize > 24f) it.textSize -= 2f
        })
        return bmp
    }

    /** Parte un texto en líneas que quepan en [ancho]. */
    private fun partir(texto: String, p: Paint, ancho: Float): List<String> {
        val lineas = mutableListOf<String>(); var actual = ""
        for (w in texto.split(' ').filter { it.isNotEmpty() }) {
            val prueba = if (actual.isEmpty()) w else "$actual $w"
            if (p.measureText(prueba) <= ancho || actual.isEmpty()) actual = prueba else { lineas += actual; actual = w }
        }
        if (actual.isNotEmpty()) lineas += actual
        return lineas
    }

    /** Guarda la imagen en la caché de la app y abre «Compartir». La imagen se sobrescribe cada vez. */
    fun compartir(c: Context, t: Contenido) {
        runCatching {
            val dir = File(c.cacheDir, "compartir").apply { mkdirs() }
            val f = File(dir, "arviko.png")
            f.outputStream().use { dibujar(c, t).compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(c, c.packageName + ".archivos", f)
            val envio = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            c.startActivity(Intent.createChooser(envio, "Compartir imagen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
