# Las actividades, servicios y receptores del manifiesto ya se conservan solos.
# Quita los registros de depuración del código final.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# Shizuku: «newProcess» se llama por reflexión (ver Consola.kt); R8 no debe quitarlo ni cambiarle el nombre.
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
