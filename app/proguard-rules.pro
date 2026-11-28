# ProGuard / R8 rules for PreciousTracker v2
# Les consumer rules de Hilt, Room, WorkManager, Serialization et Compose sont embarquées
# dans leurs AAR respectifs ; seules les règles propres à l'app figurent ici.

-keep class com.diabb.precioustracker.core.data.PreciousDatabase { *; }
-keep class com.diabb.precioustracker.core.data.Converters { *; }
-keep class com.diabb.precioustracker.core.data.*Dao* { *; }
-keep class com.diabb.precioustracker.core.data.*Entity { *; }
-keep class com.diabb.precioustracker.core.data.SessionWithSegments { *; }
-keep class com.diabb.precioustracker.core.data.SessionState { *; }
-dontwarn androidx.room.paging.**
-dontwarn androidx.compose.**
-dontwarn org.jetbrains.annotations.**
