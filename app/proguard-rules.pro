# WallCrawl R8 release minification rules.
# AndroidX libraries (Room, WorkManager, Glance, Health Connect, AppCompat, Compose,
# SplashScreen, Coil) bundle consumer ProGuard rules inside their AARs. The rules below
# protect WallCrawl's own reflection, persistence, and system entry points under R8 full mode.

# Keep source file and line numbers for actionable release stack traces.
-keepattributes SourceFile,LineNumberTable

# Preserve WallCrawl enum classes and constant names (`Enum.name`, `values()`, `valueOf(String)`).
# Room TypeConverters, local backup/restore archive codecs, template transfer JSON,
# SharedPreferences, and SavedStateHandle persist and parse enums by constant name.
-keep enum wallcrawl.elopenmike.com.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# Room database generated implementation is instantiated reflectively by Room.databaseBuilder.
-keep class * extends androidx.room.RoomDatabase
-keep class wallcrawl.elopenmike.com.core.database.WallCrawlDatabase_Impl { *; }

# WorkManager instantiates CoroutineWorker / ListenableWorker subclasses reflectively via
# (Context, WorkerParameters).
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Jetpack Glance home screen widget and AppWidgetReceiver entry points.
-keep class wallcrawl.elopenmike.com.feature.widget.** { *; }

# Manifest-declared application, activity, service, and broadcast receiver entry points.
-keep class wallcrawl.elopenmike.com.WallCrawlApplication { public <init>(); }
-keep class wallcrawl.elopenmike.com.MainActivity { public <init>(); }
-keep class wallcrawl.elopenmike.com.feature.workout.RestTimerForegroundService { public <init>(); }
-keep class wallcrawl.elopenmike.com.feature.health.HealthConnectPrivacyRationaleActivity { public <init>(); }
-keep class wallcrawl.elopenmike.com.core.reminders.ReminderRescheduleReceiver { public <init>(); }
