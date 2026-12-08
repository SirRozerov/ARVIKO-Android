import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    // Hoy solo JVM (ordenador). Cuando se decida lo del Android SDK se añadirá androidTarget()
    // y este mismo código de Room servirá en la app.
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // Destino Android: el mismo código de Room sirve en la app.
    android {
        namespace = "arviko.datos"
        compileSdk = 37
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":motor"))
            api(libs.room.runtime)
            api(libs.coroutines.core)
        }
        // SQLite incluido solo en la computadora (pruebas y herramientas). En Android la app usa SQLCipher:
        // así el APK no lleva dos motores SQLite (auditoría de seguridad, C-2).
        jvmMain.dependencies {
            api(libs.sqlite.bundled)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}

dependencies {
    add("kspJvm", libs.room.compiler)
    add("kspAndroid", libs.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    maxHeapSize = "512m"
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = false
    }
}
