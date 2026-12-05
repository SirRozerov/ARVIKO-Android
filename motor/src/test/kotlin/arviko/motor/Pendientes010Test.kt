package arviko.motor

import arviko.motor.extraccion.ExtractorOfertas
import arviko.motor.modelo.Publicacion
import arviko.motor.modelo.UnidadBase
import arviko.motor.normalizacion.Texto
import arviko.motor.reglas.DetectorDetalles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Errores vistos en la 0.10.0 (docs/PENDIENTES.md). Textos que imitan los reales. */
class Pendientes010Test {
    private val ex = ExtractorOfertas()
    private fun os(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `1 - huevo suelto es el precio de una pieza`() {
        val o = os("Huevo suelto: 125 mn").single()
        assertEquals("huevos", o.producto)
        assertEquals(UnidadBase.UNIDAD, o.cantidad!!.unidadBase); assertEquals(1.0, o.cantidad!!.valorBase)
    }

    @Test fun `2 - mentol para los huesos no es huevos`() {
        assertTrue(os("Mentol fuerte para los huesos vaporu 620").none { it.producto == "huevos" })
    }

    @Test fun `6 - discos internos de laptop son discos, no laptops`() {
        assertEquals("disco duro", os("Discos internos de laptop de 1 tera 42 usd").single().producto)
        assertEquals("laptop", os("Laptop Dell 16 GB RAM 450 usd").single().producto)
    }

    @Test fun `7 - Power Delivery no es domicilio y el modelo de procesador no es cantidad`() {
        assertEquals(emptyList(), DetectorDetalles.analizar(Texto.normalizar("2x USB-C (DisplayPort y Power Delivery)")))
        val o = os("LAPTOP DELL: i5-1335U\nPantalla: 14 Full HD\nRAM 16 GB").first()
        assertNull(o.cantidad); assertNull(o.precio)
    }

    @Test fun `8 - movil solo en su linea es el contacto, no un telefono en venta`() {
        assertTrue(os("Arroz 5 kg 3000 cup\nmovil").none { it.producto == "telefono" })
        assertEquals("telefono", os("Vendo movil Samsung A15 180 usd").single().productoBase)
    }
}

/** Errores encontrados revisando los grupos reales (0.11). Textos que imitan los reales. */
class ErroresDatosRealesTest {
    private val ex = ExtractorOfertas()
    private fun os(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas
    private val can = arviko.motor.normalizacion.Canonizador()

    @Test fun `el corrector no cambia palabras corrientes por productos`() {
        for ((w, mal) in listOf("talla" to "toalla", "gasolina" to "gallina", "matanzas" to "malangas", "blanco" to "banco",
                "medidas" to "medias", "puerto" to "puerco", "gotas" to "gomas", "conectores" to "colectoras", "plata" to "planta"))
            assertTrue(can.corrector.corregir(w) != mal, "$w no debe pasar a $mal")
        assertEquals("motorina", os("Motorina eléctrica autonomía 30km 1500 usd").single().producto)
    }

    @Test fun `un dolar delante de cifras es del numero siguiente`() {
        assertEquals(150.0, os("Minas de lapicero 05 07 y 09 \$150").single().precio!!.valor)
        assertEquals(250.0, os("Guantes quirúrgicos 6.5 y 8 \$250").single().precio!!.valor)
    }

    @Test fun `numeros redondos delante de un envase son precio, no cantidad`() {
        val o = os("Cafetera de aluminio 3 tazas 4500").single()
        assertEquals(4500.0, o.precio!!.valor)
        assertEquals(300.0, os("Pomos de esencia de vainilla 300 xu").single().precio!!.valor)
    }

    @Test fun `medidas y modelos no son precios`() {
        assertNull(os("Refrigeradores de 6.5 pies hasta 20 pies").first().precio)
        assertNull(os("Batería para iPhone 11 Pro Max").single().precio)
    }

    @Test fun `sabor y cantidad pegada no crean combos`() {
        assertEquals("helado", os("Cajas de helado sabor chocolate a 9800").single().producto)
        assertEquals("salchichas", os("Salchicha de 10u de pollo en 1250").single().producto)
    }

    @Test fun `la nota de billetes no es una oferta`() {
        assertTrue(os("Arroz 5 kg 3000 cup\nNo acepto billete ni de 5 10 20 gracias").all { it.producto == "arroz" })
    }
}

/** Pendientes de la 0.11 (docs/PENDIENTES.md, sección 0.12). */
class Pendientes011Test {
    private val ex = ExtractorOfertas()
    private fun os(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `10 - una ficha tecnica sin precio no inventa uno`() {
        val o = os("LAPTOP DELL: i5-1335U\nRAM 16 GB DDR4\nSistema Operativo: Windows 11 Pro\nWi-Fi 6E + Bluetooth 5.3\n2x USB 3.2 Gen 1\n1x HDMI 2.1\n3-4 horas").first()
        assertNull(o.precio)
        assertEquals(450.0, os("Laptop Dell Windows 11 450 usd").single().precio!!.valor)
        assertEquals(2500.0, os("Batería de laptop 2500").single().precio!!.valor)
    }
}

class PrecioCadaUnoTest {
    private val ex = ExtractorOfertas()
    @Test fun `un numero pequeno seguido de cada uno es precio`() {
        assertEquals(40.0, ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, "Condón 40 cada uno")).ofertas.single().precio!!.valor)
    }
}

/** 0.12.2: lo que cuesta el domicilio y los precios por mayor no son el precio del producto. */
class RecargosYMayorTest {
    private val ex = ExtractorOfertas()
    private fun os(t: String) = ex.extraer(Publicacion("p", "g", CorpusFicticio.HOY, t)).ofertas

    @Test fun `el costo del domicilio no es el precio del producto`() {
        val o = os("Fili de huevo \$3700\nPicadillo \$880\ndomicilio incluido por mas de un producto de ser uno solo un costo de \$100 el fili de huevo si tiene el domicilio incluido totalmente gratis")
        assertEquals(listOf(3700.0), o.filter { it.producto == "huevos" }.map { it.precio!!.valor })
        assertEquals(950.0, os("Aceite 1L 950\nsi necesita domicilio lo hacemos por 100 pesos adicionales").single().precio!!.valor)
        assertEquals(3000.0, os("Pollo 5 lb 3000\ndomicilio 100 pesos").single().precio!!.valor)
        assertEquals(300.0, os("Malta 300\nhago domicilio por 50").single().precio!!.valor)
        assertEquals(750.0, os("Picadillo de pollo 750\nservicio a domicilio por un costo adicional de 50mn").single().precio!!.valor)
        assertEquals(2, os("picadillo 900\ndetergente 1 kg 2000\ndomicilio gratis a partir de dos, de ser uno \$100 pesos el domicilio").size)
        // «Mensajería incluida por 35 usd» sí es el precio.
        assertEquals(35.0, os("Cocina infrarroja con mensajeria incluida por solo 35 usd").single().precio!!.valor)
    }

    @Test fun `el precio por caja o saco no tapa el de una unidad`() {
        assertEquals(2500.0, os("aceite de girasol 700 ml \$2500 por caja \$2400").single().precio!!.valor)
        assertEquals(2000.0, os("detergente en polvo 1 kg \$2000 por saco de 12 \$1950 mas de tres sacos \$1900").single().precio!!.valor)
        assertEquals(2000.0, os("Detergente 1kg 2000, por saco 1900 c/u").single().precio!!.valor)
    }
}

/** 0.17: búsqueda tolerante a faltas y sinónimos frecuentes. */
class BusquedaTolerante017Test {
    private val i = arviko.motor.busqueda.InterpreteConsulta()
    @Test fun `faltas y sinonimos llevan al producto`() {
        for ((q, p) in listOf("arros" to "arroz", "poyo" to "pollo", "huebos" to "huevos", "detergnte" to "detergente",
                "gaseosa" to "refresco", "perro caliente" to "salchichas", "cafee" to "cafe", "panales" to "culeros", "guisantes" to "chicharos"))
            assertEquals(p, i.interpretar(q).producto, q)
        assertEquals("divisas", i.interpretar("fula").categoria)
    }
}

/** Prueba de calidad de búsqueda con datos reales (4 dic 2026). */
class CalidadBusqueda017Test {
    private val i = arviko.motor.busqueda.InterpreteConsulta()
    @Test fun `hasta N sin moneda filtra en CUP`() {
        val c = i.interpretar("pollo hasta 900")
        assertEquals(900.0, c.precioMax); assertEquals(arviko.motor.modelo.Moneda.CUP, c.moneda)
    }
    @Test fun `dolar sin tilde busca solo dolares, telefono y gasolina son productos`() {
        assertEquals("dolar (usd)", i.interpretar("dolar").producto)
        assertEquals("telefono", i.interpretar("telefono").producto)
        assertEquals("gasolina", i.interpretar("gasolina").producto)
    }
}
