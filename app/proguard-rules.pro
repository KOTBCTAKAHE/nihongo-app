# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.nihongo.app.**$$serializer { *; }
-keepclassmembers class com.nihongo.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.nihongo.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
