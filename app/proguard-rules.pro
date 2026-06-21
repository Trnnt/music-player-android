# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep OkHttp rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep org.json for reflection/parsing
-dontwarn org.json.**
-keep class org.json.** { *; }

# Keep Data Models to prevent JSON deserialization issues
-keep class com.example.data.Song { *; }
-keepclassmembers class com.example.data.Song { *; }

# Keep OnlineMusicService methods and fields
-keep class com.example.service.OnlineMusicService { *; }
-keepclassmembers class com.example.service.OnlineMusicService { *; }
