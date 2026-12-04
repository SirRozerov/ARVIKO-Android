package arviko.app.telegram

/** País para el número de Telegram: bandera, nombre y prefijo internacional. */
data class Pais(val bandera: String, val nombre: String, val prefijo: String)

object Paises {
    /** Cuba primero (la mayoría de los usuarios); después, por orden alfabético. */
    val todos = listOf(Pais("🇨🇺", "Cuba", "+53")) + listOf(
        Pais("🇩🇪", "Alemania", "+49"), Pais("🇦🇷", "Argentina", "+54"), Pais("🇧🇴", "Bolivia", "+591"),
        Pais("🇧🇷", "Brasil", "+55"), Pais("🇨🇦", "Canadá", "+1"), Pais("🇨🇱", "Chile", "+56"),
        Pais("🇨🇴", "Colombia", "+57"), Pais("🇨🇷", "Costa Rica", "+506"), Pais("🇪🇨", "Ecuador", "+593"),
        Pais("🇸🇻", "El Salvador", "+503"), Pais("🇪🇸", "España", "+34"), Pais("🇺🇸", "Estados Unidos", "+1"),
        Pais("🇫🇷", "Francia", "+33"), Pais("🇬🇹", "Guatemala", "+502"), Pais("🇭🇳", "Honduras", "+504"),
        Pais("🇮🇹", "Italia", "+39"), Pais("🇲🇽", "México", "+52"), Pais("🇳🇮", "Nicaragua", "+505"),
        Pais("🇵🇦", "Panamá", "+507"), Pais("🇵🇾", "Paraguay", "+595"), Pais("🇵🇪", "Perú", "+51"),
        Pais("🇵🇹", "Portugal", "+351"), Pais("🇵🇷", "Puerto Rico", "+1"), Pais("🇬🇧", "Reino Unido", "+44"),
        Pais("🇩🇴", "República Dominicana", "+1"), Pais("🇷🇺", "Rusia", "+7"), Pais("🇺🇾", "Uruguay", "+598"),
        Pais("🇻🇪", "Venezuela", "+58"),
    )
    val porDefecto = todos.first()

    /** Si la persona ya escribió el número con «+», se respeta tal cual; si no, se le pone el prefijo. */
    fun numeroCompleto(pais: Pais, escrito: String): String {
        val t = escrito.trim()
        if (t.startsWith("+")) return "+" + t.filter(Char::isDigit)
        val digitos = t.filter(Char::isDigit).removePrefix("00" + pais.prefijo.drop(1))
        return pais.prefijo + digitos
    }
}
