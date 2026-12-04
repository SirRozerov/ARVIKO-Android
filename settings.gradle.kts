pluginManagement {
    repositories {
        // google() solo aloja bibliotecas AndroidX (Apache-2.0), no el Android SDK.
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "arviko"

// Módulos puramente JVM: no requieren Android SDK ni TDLib.
include(":motor")
include(":almacenamiento-jvm")
include(":datos")   // Room (KMP, destino JVM por ahora)
include(":cli")     // orden «arviko» para importar y buscar en Debian
// Futuro (cuando se resuelvan licencias del SDK y bloqueos de Telegram):
include(":app")             // app de prueba Android + Jetpack Compose
// include(":datos-android") // Room + FTS
// include(":telegram")      // TDLib
