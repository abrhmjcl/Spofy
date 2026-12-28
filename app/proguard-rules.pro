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
-dontwarn org.schabi.newpipe.**
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn java.lang.management.**
-dontwarn com.google.common.util.concurrent.**
-dontwarn androidx.annotation.**

# Preserve data models used via reflection / serialization
-keep class com.spofy.app.data.db.** { *; }
