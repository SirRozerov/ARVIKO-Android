package arviko.app

/** Enlaces que la app abre en el navegador (nunca envía datos). Se cambian solo aquí. */
object Enlaces {
    /** Para reportar fallos o pedir funciones: las incidencias del repositorio público. */
    const val CONTACTO = "https://github.com/SirRozerov/ARVIKO-Android/issues"
    /** Correo del proyecto para fallos e ideas (0.20, decisión de Roz): no hace falta cuenta de nada. */
    const val CORREO = "arviko.app@gmail.com"
    /** Web oficial del proyecto (decisión de Roz, 7 dic 2026). */
    const val WEB = "https://arviko-app.github.io/"
    /** Redes del proyecto (se abren en su app o en el navegador; ARVIKO no envía nada). */
    const val INSTAGRAM = "https://www.instagram.com/arviko.app"
    const val WHATSAPP = "https://whatsapp.com/channel/0029Vb9UwaRF6sn1kFGo6n2e"
    /** Repositorio público (código abierto, GPL-3.0). null oculta el botón. */
    val GITHUB_REPO: String? = "https://github.com/SirRozerov/ARVIKO-Android"
    /** Donaciones: null mientras no haya enlace (el botón «Apoyar ARVIKO» no se muestra). */
    val DONAR: String? = null
}
