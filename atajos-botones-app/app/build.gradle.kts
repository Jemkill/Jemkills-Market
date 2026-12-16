import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// En GitHub Actions el número de versión sube con cada compilación, así el APK
// nuevo se puede instalar encima del anterior.
val numeroCompilacion = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.atajosbotones.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.atajosbotones.app"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion
        versionName = "1.0.$numeroCompilacion"
    }

    // Dos versiones del mismo código:
    //  - completa: Catapult de siempre (paquete com.atajosbotones.app).
    //  - poco: build personalizada para el POCO C95 Pro con solo Atajos, Rutinas, Iconos y Escudo.
    //    Paquete propio (com.atajosbotones.app.poco); el resto de funciones se ocultan y sus servicios
    //    se quitan del manifiesto (src/poco/AndroidManifest.xml). Ver logica/Funciones.kt.
    flavorDimensions += "version"
    productFlavors {
        create("completa") {
            dimension = "version"
            isDefault = true
        }
        create("poco") {
            dimension = "version"
            applicationIdSuffix = ".poco"
            versionNameSuffix = "-poco"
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
        // Se publica la «release» (sin depuración: en un móvil de 4 GB va bastante más fluida, sobre todo la
        // pantalla de inicio). Sin R8 para no arriesgar nada de lo que usa reflexión (Shizuku, Room…). Se firma
        // con la misma clave que las builds de debug, así se instala encima.
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Los avisos de lint no paran la compilación en GitHub.
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Tesela: actualización periódica del tiempo y de la agenda de sus widgets.
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    // Pantalla de inicio: la lista del cajón de apps (solo pinta los iconos que se ven).
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    // Geovallas (rutinas «llegar / salir de un lugar»): las vigila Google Play Services.
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // Efecto profundidad de la pantalla de bloqueo: recorte del sujeto en el móvil (modelo de Play Services).
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    // #ModoDiablo: órdenes de ADB (cerrar apps, quitarles el segundo plano) a través de Shizuku.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // Para llamar por Shizuku a IActivityTaskManager.removeTask (quitar tarjetas de la multitarea).
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
}
