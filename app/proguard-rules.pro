-keep class net.zetetic.** { *; }
# SEC-COD-01: en release no queda ninguna llamada a android.util.Log (ni de librerías ni propia).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(...);
}
