# Las actividades, servicios y receptores del manifiesto ya se conservan solos.
# Quita los registros de depuración del código final.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
