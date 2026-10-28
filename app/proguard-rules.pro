# ProGuard / R8 rules for PreciousTracker

# --- Hilt : les règles sont fournies par les AAR via consumer rules ;
# ne garder que ce qui est réellement requis. ---
-keep class * extends dagger.hilt.android.Hilt_AndroidApp { *; }
-keep,allowobfuscation @dagger.hilt.android.HiltAndroidApp class *
-keep,allowobfuscation @dagger.hilt.android.lifecycle.HiltViewModel class *
-keepclasseswithmembernames class * {
    @dagger.* <methods>;
}

# --- Room : les entités et DAOs sont référencés par nom dans les schémas exportés.
# On garde data.** pour les entités/DAO (reflection Room), mais pas la bibliothèque
# androidx.room entière (ses consumer rules suffisent). ---
-keep class com.diabb.precioustracker.data.** { *; }
-dontwarn androidx.room.paging.**

# --- Compose ---
-dontwarn androidx.compose.**

# --- Keep attributes utilisés par Room/Hilt/Kotlin ---
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# --- Timber ---
-dontwarn org.jetbrains.annotations.**

# --- Keep enum values (used via reflection by Room/Converters) ---
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
