# Keep Kotlinx Serialization generated serializers for Gemini JSON
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.englishbuddy.app.data.remote.**$$serializer { *; }
-keepclassmembers class com.englishbuddy.app.data.remote.** {
    *** Companion;
}
-keepclasseswithmembers class com.englishbuddy.app.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}
