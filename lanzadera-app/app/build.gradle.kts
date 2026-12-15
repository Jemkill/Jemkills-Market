import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// En GitHub Actions el número de versión sube con cada compilación, así el APK
// nuevo se puede instalar encima del anterior.
val numeroCompilacion = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    // El Buscador es el mismo código que va dentro de Catapult (paquete com.atajosbotones.app.buscador,
    // que usa com.atajosbotones.app.R). Por eso el namespace coincide, pero el applicationId es otro.
    namespace = "com.atajosbotones.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.catapult.lanzadera"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion
        versionName = "1.0.$numeroCompilacion"
    }

    sourceSets {
        getByName("main") {
            // Sin copias: se compila directamente la carpeta del Buscador de Catapult.
            java.srcDir("../../atajos-botones-app/app/src/main/java/com/atajosbotones/app/buscador")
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
        // Se publica la «release»: con R8 (código optimizado y sin lo que no se usa) y sin depuración, que en
        // un móvil de 4 GB se nota mucho. Se firma con la misma clave que el resto de apps.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Los avisos de lint no paran la compilación en GitHub (los colores de Android 12+ ya van protegidos).
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    // Sin BuildConfig: menos código.
    buildFeatures {
        buildConfig = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // La lista del cajón de apps (solo pinta los iconos que se ven).
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    // Shizuku: órdenes con permisos de ADB (mosaicos de verdad, bloquear el panel del sistema y volver a
    // concederse los permisos que el sistema quite). Las mismas versiones que usa Catapult.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
