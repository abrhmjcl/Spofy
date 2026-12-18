# NewPipeExtractor Rhino JS deciphering rules
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**

# Room & Media3
-keep class * extends androidx.room.RoomDatabase
-dontwarn org.jsoup.**
