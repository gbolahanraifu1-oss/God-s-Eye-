# Keep WebSocket client intact
-keep class org.java_websocket.** { *; }
-dontwarn org.java_websocket.**

# Keep all RAT classes
-keep class com.godseye.rat.** { *; }
-keepclassmembers class com.godseye.rat.** { *; }

# Keep JSON
-keep class org.json.** { *; }

# Suppress missing class warnings from optional dependencies
-dontwarn javax.net.ssl.**
-dontwarn java.nio.channels.**
-dontwarn org.slf4j.**

# Keep accessibility service
-keep public class com.godseye.rat.KeylogService extends android.accessibilityservice.AccessibilityService

# Keep broadcast receivers declared in manifest
-keep public class com.godseye.rat.BootReceiver extends android.content.BroadcastReceiver
-keep public class com.godseye.rat.SmsReceiver  extends android.content.BroadcastReceiver

# Rename everything else aggressively
-repackageclasses 'g'
-allowaccessmodification
-optimizationpasses 5
-dontusemixedcaseclassnames
