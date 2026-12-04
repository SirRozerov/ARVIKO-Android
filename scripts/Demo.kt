import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion

/** Uso: ./scripts/demo.sh ["texto 1" "texto 2" ...] */
fun main(args: Array<String>) {
    val textos = args.toList().ifEmpty {
        listOf(
            "🔥🔥 Arroz 5 kg — 3000 cup, disponible",
            "Huevos cartón de 30",
            "Pollo 2000 cup",
            "• Arroz 1 lb 120 cup\n• Aceite 1 L 950 cup",
            "Vendo celular Samsung A15 128 GB en 180 USD, con cargador",
            "Detergente en polvo 1 kg 900 cup. Disponible. No quedan de 500 g.",
            "Aceite 1 L \$950 no disponible",
        )
    }
    val ex = ExtractorOfertas()
    for (t in textos) {
        println("Entrada: ${t.replace("\n", " ⏎ ")}")
        for (o in ex.extraer(Publicacion("demo", "demo", null, t)).ofertas) {
            val precio = o.precio?.let { "${it.valor} ${it.moneda ?: "(moneda ?)"} [${it.confianza}]" } ?: "—"
            val cantidad = o.cantidad?.let { "${"%.3f".format(it.valorBase)} ${it.unidadBase.abreviatura}" } ?: "—"
            val unitario = o.precioUnitario?.let { "%.2f".format(it) + "/" + o.cantidad!!.unidadBase.abreviatura } ?: "—"
            println("  → ${o.producto} | precio $precio | cantidad $cantidad | unitario $unitario | ${o.disponibilidad}")
            if (o.avisos.isNotEmpty()) println("    avisos: ${o.avisos.joinToString("; ")}")
        }
        println()
    }
}
