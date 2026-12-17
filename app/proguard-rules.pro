# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.omako.asmr.data.remote.dto.**$$serializer { *; }
-keepclassmembers class com.omako.asmr.data.remote.dto.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.omako.asmr.domain.model.**$$serializer { *; }
-keepclassmembers class com.omako.asmr.domain.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.omako.asmr.core.config.**$$serializer { *; }
-keepclassmembers class com.omako.asmr.core.config.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.omako.asmr.core.update.**$$serializer { *; }
-keepclassmembers class com.omako.asmr.core.update.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.omako.asmr.data.remote.**$$serializer { *; }
-keepclassmembers class com.omako.asmr.data.remote.** {
    *** Companion;
}

# libmpv JNI callbacks (called from C/C++ via JNI)
-keep class dev.jdtech.mpv.** { *; }
-keep interface dev.jdtech.mpv.MPVLib$EventObserver { *; }
-keep interface dev.jdtech.mpv.MPVLib$LogObserver { *; }
-keepclassmembers class * implements dev.jdtech.mpv.MPVLib$EventObserver { *; }
