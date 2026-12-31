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
