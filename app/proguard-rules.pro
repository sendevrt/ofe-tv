# OFE TV ProGuard / R8 Rules
-keepattributes *Annotation*
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
