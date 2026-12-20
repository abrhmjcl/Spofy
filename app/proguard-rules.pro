# NewPipeExtractor Rhino JS deciphering rules
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter { *; }
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**

# NewPipeExtractor protobuf-javalite models
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}

# Room & Media3
-keep class * extends androidx.room.RoomDatabase { void <init>(); }
-dontwarn org.jsoup.**
