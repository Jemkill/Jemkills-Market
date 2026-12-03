import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// En GitHub Actions el número de versión sube con cada compilación, así el APK
// nuevo se puede instalar encima del anterior.
val numeroCompilacion = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    // El código de Escudo es el mismo que va dentro de Catapult (paquete com.atajosbotones.app.escudo,
    // que usa com.atajosbotones.app.R). Por eso el namespace coincide, pero el applicationId es otro:
    // las dos apps se pueden tener instaladas a la vez.
    namespace = "com.atajosbotones.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.catapult.calladito"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion
        versionName = "1.0.$numeroCompilacion"
    }

    sourceSets {
        getByName("main") {
            // Sin copias: se compila directamente la carpeta de Escudo de Catapult.
            java.srcDir("../../atajos-botones-app/app/src/main/java/com/atajosbotones/app/escudo")
        }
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
