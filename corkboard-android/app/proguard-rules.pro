# Strip verbose/debug logging in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# Keep Firebase Firestore entity models
-keepclassmembers class com.corkboard.app.data.model.** {
    <fields>;
    <init>(...);
}
-keep class com.corkboard.app.data.model.** { *; }

# Coil image loader
-keep class coil.** { *; }
-dontwarn coil.**

# Coroutines
-dontwarn kotlinx.coroutines.**

# WorkManager & Room Database
-keep class androidx.work.** { *; }
-keep class androidx.work.impl.** { *; }
-dontwarn androidx.work.impl.**
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep class * extends androidx.work.ListenableWorker {
    <init>(...);
}
-keep class com.corkboard.app.worker.** { *; }

# Google Play In-App Billing
-keep class com.android.billingclient.api.** { *; }

# Haze backdrop blur
-dontwarn dev.chrisbanes.haze.**

