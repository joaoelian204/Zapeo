# Reglas ProGuard para Mi Mando LG
-keepattributes *Annotation*
-keep class com.remote.lg.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
