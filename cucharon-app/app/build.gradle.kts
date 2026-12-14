import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// En GitHub Actions el número de versión sube con cada compilación, así el APK
// nuevo se puede instalar encima del anterior.
val numeroCompilacion = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.catapult.cucharon"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.catapult.cucharon"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion
        versionName = "1.0.$numeroCompilacion"

        // yt-dlp (Python) y Vosk llevan librerías nativas por arquitectura: solo la de 64 bits,
        // que es la de los móviles del usuario, para no triplicar el tamaño del APK.
        ndk {
            abiFilters += listOf("arm64-v8a")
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

    // youtubedl-android ejecuta Python y ffmpeg desde la carpeta de librerías nativas:
    // tienen que quedar descomprimidas en el móvil.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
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
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // yt-dlp dentro de la app: lee TikTok, YouTube, Instagram... (descripción, subtítulos y audio)
    // y se puede actualizar desde Ajustes cuando una web cambia.
    implementation("io.github.junkfood02.youtubedl-android:library:0.17.4")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.17.4")

    // Vosk: reconocimiento de voz sin conexión y gratis, para los vídeos que solo dicen la receta.
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    implementation("com.alphacephei:vosk-android:0.3.47@aar")

    // OCR sin conexión (modelo dentro de la app): texto que sale escrito en el vídeo o en capturas.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Traducción sin conexión al español de recetas en otros idiomas (ML Kit, gratis).
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.mlkit:translate:17.0.3")

    // Fotos de las recetas.
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Pruebas del extractor (Kotlin puro), se ejecutan en GitHub Actions.
    testImplementation("junit:junit:4.13.2")
}
