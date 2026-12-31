# FoldPush: rules for the minified release build
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.caverock.androidsvg.**
-dontwarn com.google.crypto.tink.**
-keep class com.google.crypto.tink.** { *; }
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class com.krish.pushhub.FoldPushWidget { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Remove debug/verbose logging from release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
