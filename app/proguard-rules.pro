# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Preserve data models used by Firestore, Moshi, and Room serialization
-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# Preserve custom Android classes
-keep class com.example.XtreamGoApplication { *; }
-keep class com.example.MainActivity { *; }
