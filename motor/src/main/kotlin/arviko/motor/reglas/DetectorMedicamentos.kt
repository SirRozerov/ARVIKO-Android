package arviko.motor.reglas

/**
 * Detección de medicamentos por reglas (sin IA ni aprendizaje automático).
 *
 * Decisión del proyecto (2 dic 2026): ARVIKO muestra todos los productos, también
 * medicamentos, pero estos llevan una marca, se pueden ocultar con un filtro y la app
 * muestra un aviso cuando aparecen. Este detector solo MARCA; no oculta ni borra nada.
 *
 * Reglas:
 * - Señal fuerte: nombre de un fármaco o palabra inequívoca (farmacia, medicamento,
 *   antibiótico, jarabe, ampolleta…).
 * - Señal débil: pastillas, tabletas, cápsulas o blíster. Cuenta si va con una dosis
 *   («10 mg») o si la publicación es de farmacia (cabecera con señal fuerte).
 *   «Pastillas de cloro» o «tabletas de jabón» no se marcan.
 * - Controlados: benzodiacepinas, opioides y similares, que normalmente exigen receta especial.
 */
object DetectorMedicamentos {
    data class Resultado(val esMedicamento: Boolean, val controlado: Boolean, val motivo: String?)

    private val CONTROLADOS = setOf(
        "clonazepam", "clonazepan", "alprazolam", "alprazolan", "diazepam", "lorazepam", "bromazepam", "nitrazepam",
        "midazolam", "zolpidem", "tramadol", "codeina", "morfina", "fentanilo", "metadona", "oxicodona", "ketamina",
        "metilfenidato", "fenobarbital", "clorazepato", "flunitrazepam", "diazepan", "clonacepan", "clorazepan",
    )

    private val FARMACOS = CONTROLADOS + setOf(
        "paracetamol", "acetaminofen", "ibuprofeno", "dipirona", "metamizol", "aspirina", "naproxeno", "diclofenaco",
        "meloxicam", "piroxicam", "ketoprofeno", "amoxicilina", "ampicilina", "azitromicina", "ciprofloxacino",
        "levofloxacino", "cefalexina", "ceftriaxona", "rosefin", "penicilina", "doxiciclina", "tetraciclina",
        "sulfaprim", "sulfaprin", "cotrimoxazol", "metronidazol", "nistatina", "fluconazol", "ketoconazol",
        "aciclovir", "omeprazol", "ranitidina", "captopril", "enalapril", "losartan", "amlodipino", "nifedipino",
        "hidroclorotiazida", "clortalidona", "furosemida", "atenolol", "propranolol", "carvedilol", "metformina",
        "glibenclamida", "insulina", "prednisona", "prednisolona", "dexametasona", "salbutamol", "loratadina",
        "cetirizina", "clorfeniramina", "difenhidramina", "ondansetron", "metoclopramida", "amitriptilina",
        "fluoxetina", "sertralina", "carbamazepina", "haloperidol", "levotiroxina", "warfarina", "sildenafil",
        "misoprostol", "levonorgestrel", "albendazol", "mebendazol", "ivermectina", "clotrimazol", "gentamicina",
        // Ampliación tras la prueba real (2 dic 2026): fármacos frecuentes que se escapaban.
        "clopidogrel", "hidrocortisona", "lisinopril", "domperidona", "cinarizina", "cinerizina", "ciproheptadina",
        "ciprohectadina", "miconazol", "duralgina", "benadrilina", "glibenclamida", "dexametasona", "sulfato",
        "ferroso", "nitroglicerina", "digoxina", "espironolactona", "valsartan", "simvastatina", "atorvastatina",
        "gemfibrozilo", "allopurinol", "alopurinol", "colchicina", "metildopa", "hidralazina", "verapamilo",
        "diltiazem", "isosorbide", "betametasona", "triamcinolona", "clindamicina", "eritromicina", "claritromicina",
        "cefuroxima", "cefixima", "norfloxacino", "nitrofurantoina", "fenitoina", "valproato", "levetiracetam",
        "risperidona", "quetiapina", "olanzapina", "clorpromazina", "trifluoperazina", "imipramina", "biperideno",
        "piracetam", "anticonceptivo", "anticonceptivos", "antialergico", "antiacido", "antiparasitario",
        "metocarbamol", "orfenadrina", "ketorolaco", "dimenhidrinato", "loperamida", "sales de rehidratacion",
    )

    private val PALABRAS_FUERTES = setOf(
        "farmacia", "farma", "medicamento", "medicamentos", "medicamntos", "medicina", "medicinas", "antibiotico",
        "antibioticos", "jarabe", "colirio", "supositorio", "supositorios", "ampolleta", "ampolletas", "ampula",
        "ampulas", "inyectable", "inyectables", "receta", "antihipertensivo", "ansiolitico", "ansioliticos",
    )
    private val PALABRAS_DEBILES = setOf("pastilla", "pastillas", "tableta", "tabletas", "capsula", "capsulas", "blister", "comprimidos",
        "tab", "tabs", "caps", "comp", "inyeccion", "gotas", "suspension", "ungüento", "unguento", "pomada", "frasco", "bulbo", "bulbos")
    private val DOSIS = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:mg|mcg|ui)\\b")
    private val PALABRA = Regex("[a-zñ]+")

    /**
     * @param segmento texto normalizado de la oferta.
     * @param publicacion texto normalizado de toda la publicación (para el contexto de farmacia).
     */
    fun analizar(segmento: String, publicacion: String = segmento): Resultado {
        val palabras = PALABRA.findAll(segmento).map { it.value }.toSet()
        val controlado = palabras.any { it in CONTROLADOS }
        palabras.firstOrNull { it in FARMACOS }?.let { return Resultado(true, controlado, "fármaco: $it") }
        palabras.firstOrNull { it in PALABRAS_FUERTES }?.let { return Resultado(true, false, "palabra: $it") }
        val debil = palabras.any { it in PALABRAS_DEBILES }
        val dosis = DOSIS.containsMatchIn(segmento)
        if (debil && dosis) return Resultado(true, false, "pastillas con dosis")
        val contextoFarmacia = PALABRA.findAll(publicacion).any { it.value in PALABRAS_FUERTES || it.value in FARMACOS }
        if (contextoFarmacia && (debil || dosis)) return Resultado(true, false, "publicación de farmacia")
        return Resultado(false, false, null)
    }

    /** ¿Es controlado este nombre canónico del léxico? */
    fun esControlado(canonico: String): Boolean = canonico in CONTROLADOS

    const val AVISO = "medicamento: vender medicamentos sin control puede ser ilegal; comprueba receta, origen y fecha de caducidad"
    const val AVISO_CONTROLADO = "medicamento controlado: normalmente exige receta especial"
}
