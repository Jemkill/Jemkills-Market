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
    namespace = "com.catapult.espoti"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.catapult.espoti"
        minSdk = 29
        targetSdk = 36
        versionCode = numeroCompilacion
        versionName = "1.0.$numeroCompilacion"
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")

    // Reproducción: Media3 se encarga del servicio en primer plano y de la notificación,
    // que es justo lo que hace cerrarse a muchos reproductores si se hace a mano.
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-session:1.6.1")
    implementation("com.google.guava:guava:33.4.0-android")

    // Carátulas con caché limitada (evita quedarse sin memoria con bibliotecas grandes).
    implementation("io.coil-kt:coil-compose:2.7.0")
}
