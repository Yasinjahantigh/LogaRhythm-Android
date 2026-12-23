-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keep public class * extends android.app.Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# Room entities, DAOs, and database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class * implements androidx.room.RoomDatabase$Callback
-dontwarn androidx.room.paging.**

# Data models and JSON/DataStore serialization
-keepclassmembers class com.yasinjahantigh.logarhythm.domain.model.** {
    <fields>;
    <init>(...);
}
-keepclassmembers class com.yasinjahantigh.logarhythm.data.** {
    <fields>;
    <init>(...);
}

# Hilt & Dependency Injection
-keep class **.Hilt_* { *; }
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.internal.GeneratedComponent
-keep class * implements dagger.hilt.internal.GeneratedComponent
-keep class * implements dagger.hilt.internal.UnstableApi
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
    @dagger.hilt.android.EarlyEntryPoint *;
}

# ViewModels
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Glance App Widget
-keep class * extends androidx.glance.appwidget.GlanceAppWidget
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver

# WorkManager
-keep class * extends androidx.work.ListenableWorker {
    <init>(...);
}

# Media3 Session & AudioSink / ExoPlayer custom components
-keep class * extends androidx.media3.session.MediaSessionService
-keep class * extends androidx.media3.session.MediaLibraryService
-keep class com.yasinjahantigh.logarhythm.playback.StereoBalanceAudioProcessor { *; }

# TinyASR JNI callback: tinyasr_jni.cpp resolves onProgress(F)V reflectively on the runtime
# class of the ProgressSink passed to nativeTranscribe. Without these rules R8 renames or
# merges the lambda method and the JNI lookup fails with NoSuchMethodError.
-keep interface com.yasinjahantigh.logarhythm.data.audio.AndroidTinyAsrBinding$ProgressSink { *; }
-keep class com.yasinjahantigh.logarhythm.data.audio.AndroidTinyAsrBinding$ProgressRelay { *; }
-keep class * implements com.yasinjahantigh.logarhythm.data.audio.AndroidTinyAsrBinding$ProgressSink { *; }

# Keep OkHttp / JSON / Parcelize / Coroutine reflection targets cleanly
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**

# youtubedl-android launches its Python/yt-dlp payload and deserializes GitHub JSON with Jackson.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.compress.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn java.beans.**
