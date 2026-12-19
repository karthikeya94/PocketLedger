# Keep Room database subclasses, generated implementations, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase$Callback { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class **_Impl { *; }

# Keep SQLite framework support classes used reflectively by Room
-keep class androidx.sqlite.db.** { *; }

# Keep Kotlin metadata/coroutines safety for Room & Compose
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn androidx.room.**
-dontwarn org.jetbrains.annotations.**
