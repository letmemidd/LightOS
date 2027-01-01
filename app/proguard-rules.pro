# LightOS-specific R8/ProGuard rules.
# The default Android optimize rules are applied from build.gradle.kts.
# Keep this file intentionally small: most AndroidX/Compose rules ship with
# their libraries, and broad keep rules would defeat minification.

# The notification listener service is instantiated by the system by the
# class name declared in the manifest; keep it and its store unobfuscated
# so the service survives release shrinking/minification.
-keep class com.letmemidd.lightos.LightOSNotificationListenerService { *; }
-keep class com.letmemidd.lightos.NotificationStore { *; }
-keep class com.letmemidd.lightos.ModelDownloadService { *; }
-keep class com.letmemidd.lightos.ModelDownloadState { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }

# v1.2.60: WorkManager workers are instantiated by name; JavaMail is
# loaded reflectively by the javax.mail providers.
-keep class com.letmemidd.lightos.MorningBriefingWorker { *; }
-keep class com.letmemidd.lightos.WebWatchWorker { *; }
-keep class javax.mail.** { *; }
-keepclassmembers class javax.mail.** { *; }
-dontwarn javax.activation.**
-dontwarn java.awt.**
-dontwarn com.sun.mail.**

# v1.2.61: ML Kit text recognition loads models reflectively.
-keep class com.google.mlkit.vision.** { *; }
-keep class com.google.android.gms.internal.mlkit.** { *; }

# v1.2.64: system IME service is created by the OS from the manifest.
-keep class com.letmemidd.lightos.ui.LightKeyboardService { *; }
