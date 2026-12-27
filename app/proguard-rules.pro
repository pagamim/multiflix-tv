# Kotlinx Serialization keeps generated serializers through the plugin.
# Jsoup and OkHttp ship their own consumer rules.
-keepattributes *Annotation*, InnerClasses
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# Kotlinx Serialization: keep generated serializers for app models.
-keepclassmembers class com.application.multiflix.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.application.multiflix.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.application.multiflix.**$$serializer { *; }
