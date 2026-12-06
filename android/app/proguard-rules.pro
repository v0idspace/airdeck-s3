-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep,allowobfuscation class * implements androidx.navigation3.runtime.NavKey
-keepclassmembers class * implements androidx.navigation3.runtime.NavKey {
    *;
}
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
