import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// En GitHub Actions el número de versión sube con cada compilación, así el APK
// nuevo se puede instalar encima del anterior.
val numeroCompilacion = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    // Mismo paquete que el Buscador original.
    namespace = "es.buscador.rapido"
    compileSdk = 36

    defaultConfig {
        applicationId = "es.buscador.rapido"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion + 1
        versionName = "2.0.$numeroCompilacion"
    }

    // En GitHub Actions se firma siempre con la misma clave (secreto ANDROID_DEBUG_KEYSTORE), para
    // poder instalar cada APK nuevo encima del anterior sin desinstalar.
    System.getenv("CLAVE_FIRMA_DEBUG")?.takeIf { file(it).exists() }?.let { ruta ->
        signingConfigs {
            getByName("debug") {
                storeFile = file(ruta)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Sin dependencias de AndroidX a propósito: la app tiene que abrirse al instante.
