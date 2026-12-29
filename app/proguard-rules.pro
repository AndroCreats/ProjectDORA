# Keep Room entities, DAOs and generated database classes
-keep class com.dora.companion.data.** { *; }

# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.dora.companion.**$$serializer { *; }
-keepclassmembers class com.dora.companion.** { *** Companion; }

# Keep JNI bridge methods for optional llama.cpp native engine
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class com.dora.companion.brain.LlamaCppBridge { *; }

# Keep AccessibilityService
-keep public class * extends android.accessibilityservice.AccessibilityService

# OkHttp / Jsoup
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
