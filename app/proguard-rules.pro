# Keep line numbers & source files for readable crash traces
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Strip verbose/debug logging overhead on hot paths in Release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# Firebase Firestore POJO models (toObject / reflection serialization)
-keep class com.example.data.model.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId *;
    @com.google.firebase.firestore.ServerTimestamp *;
    @com.google.firebase.firestore.PropertyName *;
}

# Room entities, DAOs & database
-keep class com.example.data.local.room.** { *; }

# WorkManager workers, Services, AppWidget & BroadcastReceivers
-keep class com.example.system.DDLReminderGuardianWorker { *; }
-keep class com.example.system.MemoAlarmReceiver { *; }
-keep class com.example.system.PomodoroForegroundService { *; }
-keep class com.example.widget.DDLAppWidgetProvider { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends android.app.Service { *; }
-keep class * extends androidx.work.ListenableWorker { *; }

# Jetpack Credential Manager + Google Sign-In (prevent R8 from stripping Play Services provider reflection)
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.common.GoogleApiAvailability { *; }
