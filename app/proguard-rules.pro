# ProGuard / R8 rules for PreciousTracker

# --- Hilt (generated code) ---
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.Hilt_AndroidApp { *; }
-keep,allowobfuscation @dagger.hilt.android.HiltAndroidApp class *
-keep,allowobfuscation @dagger.hilt.android.lifecycle.HiltViewModel class *

# --- Room (entities, DAOs, database) ---
-keep class com.example.precioustracker.data.** { *; }
-keep class androidx.room.** { *; }
-dontwarn androidx.room.paging.**

# --- Compose ---
-dontwarn androidx.compose.**

# --- Kotlin metadata ---
-keep class kotlin.Metadata { *; }
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# --- Timber ---
-dontwarn org.jetbrains.annotations.**

# --- Keep enum values (used via reflection by Room/Converters) ---
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
