# Focus Lock ProGuard Rules

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class com.focuslock.**Hilt_* { *; }

# Keep Room entities and DAOs
-keep class com.focuslock.data.local.entities.** { *; }
-keep class com.focuslock.data.local.dao.** { *; }

# Keep ViewModels
-keep class com.focuslock.presentation.viewmodel.** { *; }

# Keep serialization
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}

# Keep Timber for debug builds
-keep class com.jakewharton.timber.** { *; }

# Keep Accompanist permissions
-keep class com.google.accompanist.permissions.** { *; }

# Keep Material 3
-keep class androidx.compose.material3.** { *; }

# Keep Navigation
-keep class androidx.navigation.** { *; }
-keep class androidx.hilt.navigation.** { *; }

# Keep WorkManager
-keep class androidx.work.** { *; }

# Keep DataStore
-keep class androidx.datastore.** { *; }

# Keep Coroutines
-keep class kotlinx.coroutines.** { *; }

# Keep Lifecycle
-keep class androidx.lifecycle.** { *; }

# Keep Compose runtime
-keep class androidx.compose.runtime.** { *; }