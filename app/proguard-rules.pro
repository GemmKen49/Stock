# --- kotlinx.serialization (save files) ---
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.avesdrop.stocks.**$$serializer { *; }
-keepclassmembers class com.avesdrop.stocks.** {
    *** Companion;
}
-keepclasseswithmembers class com.avesdrop.stocks.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# The simulation engine is small and is what gets written to the save file: keep it as is.
-keep class com.avesdrop.stocks.engine.** { *; }

# WorkManager instantiates the worker by name.
-keep class com.avesdrop.stocks.data.TickWorker { *; }
