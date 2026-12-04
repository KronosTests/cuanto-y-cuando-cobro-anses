# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.cuantocobro.anses.model.**$$serializer { *; }
-keepclassmembers class com.cuantocobro.anses.model.** {
    *** Companion;
}
