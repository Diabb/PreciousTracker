# ProGuard / R8 rules for PreciousTracker
# Les consumer rules de Hilt, Room, WorkManager et Compose sont embarquées
# dans leurs AAR respectifs ; on ne garde ici que les règles propres à l'app.

# --- Room : conserver uniquement la base, les entités, DAOs et convertisseurs ---
-keep class com.diabb.precioustracker.data.AppDatabase { *; }
-keep class com.diabb.precioustracker.data.Converters { *; }
-keep class com.diabb.precioustracker.data.*Dao* { *; }
-keep class com.diabb.precioustracker.data.TrackingSession { *; }
-keep class com.diabb.precioustracker.data.TrackingSegment { *; }
-keep class com.diabb.precioustracker.data.SessionWithSegments { *; }
-keep class com.diabb.precioustracker.data.SpermTestResult { *; }
-keep class com.diabb.precioustracker.data.SessionStatus { *; }
-dontwarn androidx.room.paging.**

# --- Compose / Annotations ---
-dontwarn androidx.compose.**
-dontwarn org.jetbrains.annotations.**
