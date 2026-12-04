import java.util.Properties
// Módulo Android de la app de prueba. Requiere el Android SDK con sus licencias aceptadas.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "arviko.app"
    // Compose (BOM 2026.12) exige compilar contra Android 17 (API 37.1).
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        // Provisional: el applicationId definitivo depende del dominio o nombre que se elija.
        applicationId = "arviko.app.prueba"
        minSdk = 24
        targetSdk = 36
        versionCode = 33
        versionName = "0.17.7-prueba"
    }

    buildFeatures { compose = true; buildConfig = true }

    // Dos apps: «ARVIKO» (normal) y «ARVIKO + Telegram» (prototipo privado). La segunda lleva TDLib,
    // compilada en GitHub Actions y descomprimida en tdlib/ (fuera de Git), y las claves de Telegram
    // de local.properties (nunca en el repositorio).
    flavorDimensions += "canal"
    productFlavors {
        create("normal") { dimension = "canal" }
        create("telegram") {
            dimension = "canal"
            // Misma app que la normal (mismo applicationId y firma): se instala encima. Es la versión
            // con Telegram (TDLib); el APK que se publica es este, compilado sin claves.
            // TDLib solo está compilada para arm64 (la mayoría de teléfonos actuales).
            ndk { abiFilters += "arm64-v8a" }
            // Las claves de local.properties solo entran con -Parviko.clavesLocales=true (APK personal de
            // pruebas, nunca se publica). Sin esa opción el APK no lleva claves: cada persona pone las suyas.
            val locales = Properties().apply {
                if (providers.gradleProperty("arviko.clavesLocales").orNull == "true")
                    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.orNull?.let { load(it.reader()) }
            }
            buildConfigField("int", "TG_API_ID", (locales.getProperty("telegram.api_id") ?: "0").trim())
            buildConfigField("String", "TG_API_HASH", "\"" + (locales.getProperty("telegram.api_hash") ?: "").trim() + "\"")
        }
    }
    sourceSets {
        getByName("telegram") {
            java.srcDir(rootProject.file("tdlib/java"))
            jniLibs.srcDir(rootProject.file("tdlib/libs"))
        }
    }

    // Firma propia de ARVIKO: la llave y su contraseña están fuera del repositorio, en
    // ~/.config/arviko/firma.properties (solo legible por su dueña). Si no existe, se usa la de depuración.
    // Se lee con «providers» para que la caché de configuración note si el archivo aparece o cambia.
    val firma = Properties().apply {
        val archivo = File(System.getProperty("user.home"), ".config/arviko/firma.properties")
        providers.fileContents(objects.fileProperty().fileValue(archivo)).asText.orNull?.let { load(it.reader()) }
    }
    signingConfigs {
        if (!firma.isEmpty) create("arviko") {
            storeFile = File(firma.getProperty("storeFile"))
            storePassword = firma.getProperty("storePassword")
            keyAlias = firma.getProperty("keyAlias")
            keyPassword = firma.getProperty("keyPassword")
        }
    }

    buildTypes {
        // Versión «release»: optimizada con R8 y firmada con la llave propia de ARVIKO (desde la
        // 0.13, 3 dic 2026). Sin firma.properties se firma con la de depuración (solo para pruebas).
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (!firma.isEmpty) signingConfigs.getByName("arviko") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (LocalDate, Instant) solo existe desde Android 8: en Android 7 lo aporta la desugarización.
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

// El archivo de correspondencias de Compose (solo para informes de fallos ofuscados) necesitaría
// descargar otra herramienta; no hace falta para la app.
composeCompiler { includeComposeMappingFile = false }

dependencies {
    implementation(project(":datos"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    // Revisión de alertas con la app cerrada (opcional, apagada de fábrica). Decisión del proyecto (3 dic 2026).
    implementation(libs.work.runtime)
    // Etapa 3 de seguridad (3 dic 2026): huella para desbloquear y base cifrada (SQLCipher, licencia BSD).
    implementation(libs.biometric)
    implementation(libs.sqlcipher)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
