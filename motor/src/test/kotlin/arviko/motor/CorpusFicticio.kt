package arviko.motor

import arviko.motor.modelo.Publicacion
import java.time.LocalDate

/**
 * Corpus de prueba basado en las 19 publicaciones ficticias de Buscador-Colón
 * (`datos_ficticios.py`). Ningún texto procede de grupos reales.
 */
object CorpusFicticio {
    val HOY: LocalDate = LocalDate.of(2026, 12, 2)

    private val filas = listOf(
        Triple("La Tiendita de Colón", "Vendo pollo entero 5 lb a 2500 cup, buen precio. Interesados al privado.", 0 to "LB-0001"),
        Triple("Mercadito Colón Plus", "Pollo entero disponible, 5 lb x 2500 CUP. Quedan pocos.", 0 to "SCP-0042"),
        Triple("Ofertas de Colón", "pehcuga de pollo 1 kg 1800 cup, hay disponibilidad.", 1 to "SRV-0110"),
        Triple("Ofertas de Colón", "Pechuga de pollo, 1 kg a 1750 CUP. Escribir al privado.", 0 to "SRV-0111"),
        Triple("Colón Matanzas", "Arroz 1 lb a 120 cup. Venta por libra, no menos.", 1 to "CM-2011"),
        Triple("La Tiendita de Colón", "Arroz 5 kg — 3000 cup, buen precio, disponible.", 2 to "LB-0012"),
        Triple("Mercadito Colón Plus", "arroz 1 libra 125 CUP, ultimas bolsas", 0 to "SCP-0044"),
        Triple("Colón Matanzas", "Aceite de soya 1 litro 950 cup. Hay existencia.", 2 to "CM-2015"),
        Triple("Ofertas de Colón", "Aseite 1 L a 980 cup, disponible en tienda.", 3 to "SRV-0121"),
        Triple("Mercadito Colón Plus", "Detergente en polvo 1 kg 900 cup. Disponible. No quedan de 500 g.", 1 to "SCP-0050"),
        Triple("La Tiendita de Colón", "detergen 1kg 850 CUP, oferta", 2 to "LB-0021"),
        Triple("Colón Matanzas", "Huevos, cartón de 30 a 1800 cup, disponible.", 2 to "CM-2030"),
        Triple("Mercadito Colón Plus", "Frijoles negros 1 lb 250 cup, hay.", 4 to "SCP-0061"),
        Triple("Ofertas de Colón", "Azucar 1 kg 320 cup. Disponible.", 5 to "SRV-0130"),
        Triple("Venta y compra de celulares en Colón Matanzas", "Vendo celular Samsung A15 128 GB en 180 USD, con cargador. Interesados MP.", 1 to "VC-9001"),
        Triple("Venta y compra de celulares en Colón Matanzas", "iPhone 11 64GB 250 usd, buena bateria, no cambio. Escribir privado.", 3 to "VC-9002"),
        Triple("Venta y compra de celulares en Colón Matanzas", "Telefono Xiaomi Redmi 12 en 150 USD. Disponible.", 0 to "VC-9003"),
        Triple("Colón Matanzas", "Vendo arroz 1 lb a 110 cup (oferta vieja).", 40 to "CM-1900"),
        Triple("La Tiendita de Colón", "No hay pollo hoy, se acabo. Mañana llega.", 0 to "LB-0031"),
    )

    val PUBLICACIONES: List<Publicacion> = filas.map { (grupo, texto, extra) ->
        Publicacion(id = extra.second, grupo = grupo, fecha = HOY.minusDays(extra.first.toLong()), texto = texto)
    }
}
