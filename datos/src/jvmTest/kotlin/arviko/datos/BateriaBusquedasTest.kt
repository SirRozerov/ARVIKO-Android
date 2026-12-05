package arviko.datos

import arviko.datos.Exportaciones.M
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Batería de búsquedas esperadas (0.18.1, 5 dic 2026): cada búsqueda dice qué TIENE que salir y qué
 * NO puede salir. Los anuncios imitan los de grupos reales sin copiarlos. Si una regla nueva rompe
 * una búsqueda, esta prueba lo dice. Se amplía con cada fallo que encuentre alguien al probar.
 */
class BateriaBusquedasTest {
    private val hoy = LocalDate.of(2026, 12, 5)
    private lateinit var db: ArvikoDatabase
    private lateinit var dir: File
    private lateinit var repo: RepositorioOfertas

    private val anuncios = listOf(
        // Catálogo sin precios (como el de la prueba real de la 0.18).
        """
        se vende
        nevera
        espejo
        juego de muebles acolchonado en rojo
        ventilador
        lavadora
        planta electrica
        bicicleta electrica
        televisor de 32 pulgadas
        cover para los telefonos
        play station 2 piratiado
        telefonos nuevos en sus cajas
        """.trimIndent(),
        // Anuncio con «playa» y culeros: no tiene nada que ver con «play».
        """
        Ofertas para la playa!!
        culeros desechables talla 4 a 210
        toallas de playa 1500
        """.trimIndent(),
        "Mando de play 4 original 25 usd",
        "Vendo PS4 slim con 2 mandos 300 usd",
        "Xbox series s 280 usd con juegos",
        """
        -paquete de pollo sellado que trae entre 9 y 10 muslos en 4500
        -paquete sellado de contramuslos de 4 lb en 4300
        -paquete de pollo sellado de 10 lb de muslos en 9500
        -picadillo de pollo en 800 la libra
        -pomo de aceite de 900 ml en 2850
        -domicilio gratis
        """.trimIndent(),
        "Jaba de pollo 10 lb de muslos 9200",
        "Pechuga de pollo 4 lb 4800",
        "Aceite de girasol 1 litro 1100",
        "Arroz 1 lb 280, frijoles negros 1 lb 300",
        "Laptop Dell i5 8gb 450 usd",
        "Celular Samsung A15 nuevo 160 usd",
        "Cargador de celular tipo C 1500",
        "Bicicleta 26 en buen estado 120 usd",
        "Split 1 tonelada 380 usd",
        "Malta guajira caja 6000",
        "Cerveza Cristal 250 la lata",
        // Vistos con datos reales (5 dic 2026), reescritos: la palabra tras el precio es del producto siguiente,
        // «colgador» no es «cargador», «motos de gasolina» es una moto y «100ah» no es un precio.
        "Fogon de 2 hornillas para todo tipo de gas 7 litros 27mil olla electrica multifuncional",
        "Olla arrocera de 1.8 l 24000",
        "Colgador para ropa con pellizcos 300",
        "Motos de gasolina 125cc 1800 usd",
        "Bateria de litio 24v 100ah 900 usd",
        "Bateria de 12v 200 ah 470 usd",
        // Ampliación hacia 100 búsquedas (0.19): comida, aseo, hogar, energía, ropa, teléfonos y divisas.
        """
        Combo de aseo:
        - champu 1 litro 1200
        - pasta dental colgate 450
        - desodorante rexona 900
        - jabon de baño 180
        """.trimIndent(),
        "Detergente en polvo 1 kg 850",
        "Cloro 1 litro 300",
        "Papel higienico paquete de 4 rollos 600",
        "Azucar blanca 1 kg 650",
        "Cafe molido 250 g 1300",
        "Leche en polvo 1 kg 3200",
        "Huevos carton de 30 a 3300",
        "Salchichas paquete de 10 a 700",
        "Jamon de pierna 1 lb 900",
        "Queso gouda 1 lb 1400",
        "Mortadela 500 g 750",
        "Pan de molde 400",
        "Harina de trigo 1 kg 500",
        "Espaguetis 500 g 380",
        "Refresco de lata 220",
        "Ron Havana Club añejo 7 años 2500",
        "Carne de cerdo 1 lb 950",
        "Picadillo de res 1 lb 700",
        "Pure de tomate 400 g 550",
        "Mayonesa 1 pomo 900",
        "Galletas de soda paquete 250",
        "Helado de chocolate 1 litro 1100",
        "Atun en lata 600",
        "Cigarros H. Upmann cajetilla 350",
        "Ventilador de pie 28 usd",
        "Freidora de aire 4 litros 75 usd",
        "Aire acondicionado 1 tonelada 400 usd",
        "Televisor Samsung 43 pulgadas 350 usd",
        "Panel solar 450w 120 usd",
        "Inversor 3000w 24v 250 usd",
        "Planta electrica de gasolina 3500w 450 usd",
        "Power bank 20000 mah 25 usd",
        "Lampara recargable 2500",
        "Bombillo led 12w 250",
        "Zapatillas Nike talla 42 45 usd",
        "Zapatos de mujer talla 38 30 usd",
        "Pantalones de mezclilla 2500",
        "Vestidos de verano 2000",
        "Chancletas 800",
        "Mochila escolar 3000",
        "Audifonos inalambricos 15 usd",
        "Tablet Samsung tab a8 120 usd",
        "iPhone 13 pro max 256gb 550 usd",
        "Redmi Note 12 nuevo 170 usd",
        "Moto g play 2023",
        "Samsung j5 2015",
        "Monitor de 24 pulgadas 90 usd",
        "Router wifi tp-link 25 usd",
        "Memoria usb 32gb 1500",
        "Disco duro externo 1tb 50 usd",
        "Recarga movil 120 por 350 cup",
        "Compro usd a 470",
        "Vendo euros a 510",
        "Paracetamol 500 mg blister 300",
        "Ibuprofeno 400 mg 350",
        "Gasolina 1 litro 1 usd",
        "Colcha de cama 3500",
        "Termo de 1 litro 1500",
        "Cuchillos de cocina juego 2000",
        "Gorra champ 2022 gris 2000",
        "Motor de 3000w con sus accesorios nuevo 0 milla 2026",
        // Preguntas y propaganda: no son ofertas (captura de la 0.18, 5 dic 2026).
        "precious de los frijoles negros",
        "¿A como el pollo?",
        "Nasty pack is exposed\nTap here to binge without limits",
    )

    @BeforeTest fun preparar() = runBlocking {
        db = BaseJvm.enMemoria()
        dir = Files.createTempDirectory("arviko-bateria").toFile()
        val servicio = ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-05T15:00:00Z") })
        repo = RepositorioOfertas(db, arviko.motor.busqueda.InterpreteConsulta(hoy = { hoy }))
        servicio.importar(Exportaciones.escribir(dir, "a.json",
            Exportaciones.json("Grupo de prueba", anuncios.mapIndexed { i, t -> M(i + 1L, hoy, t) }, "private_supergroup", 4242)))
        Unit
    }

    @AfterTest fun cerrar() { db.close(); dir.deleteRecursively() }

    /** Búsqueda → (palabras que tiene que tener alguna oferta, palabras que ninguna puede tener). */
    private data class Caso(val busqueda: String, val tiene: List<String>, val noTiene: List<String> = emptyList())

    private val casos = listOf(
        Caso("play", tiene = listOf("play station 2", "mando", "ps4"), noTiene = listOf("culeros", "televisor", "toallas", "nevera")),
        Caso("playstation", tiene = listOf("play station 2", "ps4")),
        Caso("ps4", tiene = listOf("ps4")),
        Caso("televisor", tiene = listOf("televisor"), noTiene = listOf("play", "cover")),
        Caso("tv", tiene = listOf("televisor")),
        Caso("nevera", tiene = listOf("nevera"), noTiene = listOf("lavadora")),
        Caso("lavadora", tiene = listOf("lavadora"), noTiene = listOf("nevera")),
        Caso("cover", tiene = listOf("cover"), noTiene = listOf("televisor")),
        Caso("espejo", tiene = listOf("espejo"), noTiene = listOf("nevera")),
        Caso("contramuslo", tiene = listOf("contramuslo"), noTiene = listOf("pechuga")),
        Caso("muslo", tiene = listOf("muslo de pollo"), noTiene = listOf("pechuga", "contramuslo")),
        Caso("pollo", tiene = listOf("muslo de pollo", "pechuga de pollo", "contramuslo de pollo"), noTiene = listOf("a como")),
        Caso("pechuga", tiene = listOf("pechuga"), noTiene = listOf("muslo")),
        Caso("aceite", tiene = listOf("aceite"), noTiene = listOf("pollo")),
        Caso("arroz", tiene = listOf("arroz"), noTiene = listOf("frijol")),
        Caso("frijoles", tiene = listOf("frijoles negros 1 lb 300"), noTiene = listOf("precious")),
        Caso("laptop", tiene = listOf("laptop")),
        Caso("compu", tiene = listOf("laptop")),
        Caso("celular", tiene = listOf("celular"), noTiene = listOf("laptop")),
        Caso("bicicleta", tiene = listOf("bicicleta")),
        Caso("malta", tiene = listOf("malta"), noTiene = listOf("cerveza")),
        Caso("cerveza", tiene = listOf("cerveza"), noTiene = listOf("malta")),
        Caso("culeros", tiene = listOf("culeros"), noTiene = listOf("toallas", "play station")),
        Caso("toallas", tiene = listOf("toalla"), noTiene = listOf("culeros")),
        Caso("olla", tiene = listOf("olla arrocera"), noTiene = listOf("fogon")),
        Caso("colgador", tiene = listOf("colgador"), noTiene = listOf("cargador |")),
        Caso("cargador", tiene = listOf("cargador"), noTiene = listOf("colgador")),
        Caso("moto", tiene = listOf("moto |"), noTiene = listOf("gasolina |")),
        Caso("bateria", tiene = listOf("bateria"), noTiene = listOf("fogon")),
        Caso("champu", tiene = listOf("champu"), noTiene = listOf("desodorante")),
        Caso("pasta dental", tiene = listOf("pasta dental"), noTiene = listOf("espagueti", "champu")),
        Caso("desodorante", tiene = listOf("desodorante"), noTiene = listOf("champu")),
        Caso("jabon", tiene = listOf("jabon"), noTiene = listOf("champu", "detergente")),
        Caso("detergente", tiene = listOf("detergente"), noTiene = listOf("cloro")),
        Caso("cloro", tiene = listOf("cloro"), noTiene = listOf("detergente")),
        Caso("papel higienico", tiene = listOf("papel higienico")),
        Caso("azucar", tiene = listOf("azucar"), noTiene = listOf("cafe")),
        Caso("cafe", tiene = listOf("cafe"), noTiene = listOf("azucar")),
        Caso("leche", tiene = listOf("leche en polvo")),
        Caso("huevos", tiene = listOf("huevos")),
        Caso("salchichas", tiene = listOf("salchicha"), noTiene = listOf("jamon")),
        Caso("jamon", tiene = listOf("jamon"), noTiene = listOf("salchicha", "queso")),
        Caso("queso", tiene = listOf("queso"), noTiene = listOf("jamon")),
        Caso("mortadela", tiene = listOf("mortadela")),
        Caso("pan", tiene = listOf("pan de molde"), noTiene = listOf("pantalones", "panel")),
        Caso("harina", tiene = listOf("harina")),
        Caso("espaguetis", tiene = listOf("espagueti"), noTiene = listOf("pasta dental")),
        Caso("refresco", tiene = listOf("refresco"), noTiene = listOf("cerveza")),
        Caso("ron", tiene = listOf("ron havana"), noTiene = listOf("router", "colonia")),
        Caso("cerdo", tiene = listOf("cerdo"), noTiene = listOf("picadillo")),
        Caso("picadillo", tiene = listOf("picadillo")),
        Caso("pure de tomate", tiene = listOf("pure de tomate")),
        Caso("mayonesa", tiene = listOf("mayonesa")),
        Caso("galletas", tiene = listOf("galletas")),
        Caso("helado", tiene = listOf("helado")),
        Caso("atun", tiene = listOf("atun")),
        Caso("cigarros", tiene = listOf("cigarros")),
        Caso("ventilador", tiene = listOf("ventilador")),
        Caso("freidora", tiene = listOf("freidora")),
        Caso("aire acondicionado", tiene = listOf("aire acondicionado")),
        Caso("split", tiene = listOf("split")),
        Caso("panel solar", tiene = listOf("panel solar"), noTiene = listOf("pan de molde")),
        Caso("inversor", tiene = listOf("inversor")),
        Caso("planta electrica", tiene = listOf("planta electrica")),
        Caso("power bank", tiene = listOf("power bank")),
        Caso("lampara", tiene = listOf("lampara")),
        Caso("bombillo", tiene = listOf("bombillo")),
        Caso("zapatillas", tiene = listOf("zapatillas"), noTiene = listOf("zapatos de mujer")),
        Caso("zapatos", tiene = listOf("zapatos")),
        Caso("pantalones", tiene = listOf("pantalones"), noTiene = listOf("pan de molde")),
        Caso("vestidos", tiene = listOf("vestidos")),
        Caso("chancletas", tiene = listOf("chancletas")),
        Caso("mochila", tiene = listOf("mochila")),
        Caso("audifonos", tiene = listOf("audifonos")),
        Caso("tablet", tiene = listOf("tablet")),
        Caso("iphone", tiene = listOf("iphone 13 pro max"), noTiene = listOf("redmi")),
        Caso("redmi", tiene = listOf("redmi note 12"), noTiene = listOf("iphone")),
        Caso("samsung", tiene = listOf("samsung a15", "televisor samsung")),
        Caso("motorola", tiene = listOf("moto g play")),
        Caso("telefono", tiene = listOf("iphone", "redmi", "samsung a15"), noTiene = listOf("laptop")),
        Caso("monitor", tiene = listOf("monitor")),
        Caso("router", tiene = listOf("router")),
        Caso("memoria usb", tiene = listOf("memoria usb")),
        Caso("disco duro", tiene = listOf("disco duro")),
        Caso("recarga", tiene = listOf("recarga movil")),
        Caso("dolar", tiene = listOf("dolar")),
        Caso("euro", tiene = listOf("euro")),
        Caso("paracetamol", tiene = listOf("paracetamol"), noTiene = listOf("ibuprofeno")),
        Caso("ibuprofeno", tiene = listOf("ibuprofeno")),
        Caso("gasolina", tiene = listOf("gasolina 1 litro")),
        Caso("colcha", tiene = listOf("colcha")),
        Caso("termo", tiene = listOf("termo")),
        Caso("cuchillos", tiene = listOf("cuchillos")),
        Caso("gorra", tiene = listOf("gorra")),
    )

    @Test fun `bateria de busquedas`() = runBlocking {
        val fallos = mutableListOf<String>()
        for (c in casos) {
            val filas = repo.buscar(c.busqueda, 200).filas
            val textos = filas.map { f -> (f.producto + " | " + linea(f)).lowercase() }
            for (t in c.tiene) if (textos.none { t in it }) fallos += "«${c.busqueda}» no trae «$t»: $textos"
            for (t in c.noTiene) textos.filter { t in it }.forEach { fallos += "«${c.busqueda}» no debería traer «$t»: $it" }
        }
        if (fallos.isNotEmpty()) fail("${fallos.size} de ${casos.size} búsquedas fallan:\n" + fallos.joinToString("\n"))
    }

    @Test fun `en un catalogo, play solo trae la linea del play station`() = runBlocking {
        val filas = repo.buscar("play", 200).filas
        assertTrue(filas.none { it.producto == "televisor" }, filas.map { it.producto }.toString())
    }

    @Test fun `bateria de 100ah cuesta 900 usd, no 100`() = runBlocking {
        val precios = repo.buscar("bateria", 200).filas.map { it.precioCentimos to it.moneda }
        assertTrue((90000L to "USD") in precios, precios.toString())
        assertTrue((47000L to "USD") in precios, precios.toString())
        assertTrue(precios.none { it.first == 10000L || it.first == 20000L }, precios.toString())
    }

    @Test fun `un anio no es un precio`() = runBlocking {
        val tel = repo.buscar("moto g", 200).filas.filter { "play" in it.producto }
        assertTrue(tel.isNotEmpty() && tel.all { it.precioCentimos == null }, tel.map { it.producto to it.precioCentimos }.toString())
        val gorra = repo.buscar("gorra", 200).filas.map { it.precioCentimos }
        assertTrue(gorra == listOf(200000L), gorra.toString())
    }

    @Test fun `el telefono lleva su modelo`() = runBlocking {
        val productos = repo.buscar("celular", 200).filas.map { it.producto }
        assertTrue("telefono samsung a15" in productos, productos.toString())
    }

    @Test fun `el mismo anuncio en varios grupos sale una sola vez`() = runBlocking {
        val servicio = ServicioImportacion(db, hoy = { hoy }, ahora = { Instant.parse("2026-12-05T15:00:00Z") })
        for ((n, nombre) in listOf("Otro grupo", "Tercer grupo").withIndex())
            servicio.importar(Exportaciones.escribir(dir, "g$n.json",
                Exportaciones.json(nombre, listOf(M(1L, hoy, "Pechuga de pollo 4 lb 4800")), "private_supergroup", 5000L + n)))
        val filas = repo.buscar("pechuga", 200).filas
        assertTrue(filas.size == 1, filas.map { it.grupo }.toString())
    }

    /** La línea de la oferta dentro de su anuncio (como «Esta oferta» en la app). */
    private suspend fun linea(f: FilaOferta): String {
        val texto = repo.textoDe(f) ?: return ""
        val o = arviko.motor.extraccion.ExtractorOfertas().extraer(arviko.motor.modelo.Publicacion("p", "g", null, texto)).ofertas
        return o.getOrNull(f.indice)?.textoSegmento ?: ""
    }
}
