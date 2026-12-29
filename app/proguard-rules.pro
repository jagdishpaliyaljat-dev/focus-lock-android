# Focus Lock ProGuard Rules
# AndroidX, Compose, Coroutines, Lifecycle, Navigation, WorkManager, DataStore,
# Room, and Hilt all ship their own precise consumer ProGuard rules.
# Blanket -keep rules previously disabled R8 optimization and bloated APK size & startup time.

# Keep kotlinx.serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.focuslock.**$$serializer { *; }
-keepclassmembers class com.focuslock.** {
    *** Companion;
}
-keepclasseswithmembers class com.focuslock.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities & converters referenced via reflection/serialization
-keep class com.focuslock.data.local.entities.** { *; }

# Keep crash report activity & readable stack trace line numbers
-keep class com.focuslock.presentation.ui.CrashReportActivity { *; }
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose Timber debug logs in release builds
-assumenosideeffects class timber.log.Timber {
    public static *** v(...);
    public static *** d(...);
}

# Silence benign optional warnings from osmdroid
-dontwarn org.osmdroid.**