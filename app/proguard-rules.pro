# Keep Room entities/DAOs if minification is enabled later
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
