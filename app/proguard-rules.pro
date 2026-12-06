# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class org.nicknero.fobulous.** {
    *** Companion;
}
-keepclasseswithmembers class org.nicknero.fobulous.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.nicknero.fobulous.**$$serializer { *; }
