# Keep launcher models and DataStore classes
-keep class com.monettv.launcher.data.** { *; }

# Keep AndroidX Activity API 33/34 helpers separate so R8 does not inline them
# into OnBackPressedDispatcher (prevents NoClassDefFoundError crash on Android 5/6/7/8)
-keep class androidx.activity.OnBackPressedDispatcher$Api34Impl { *; }
-keep class androidx.activity.OnBackPressedDispatcher$Api33Impl { *; }

# Keep API-29+ RoleManager helper class separate for Android 5-9 ART safety
-keep class com.monettv.launcher.util.RoleHomeApi29 { *; }

# Keep manifest-declared services and receivers
-keep class com.monettv.launcher.BootAutostartReceiver { *; }
-keep class com.monettv.launcher.util.ArzMediaListenerService { *; }
-keep class com.monettv.launcher.util.ArzHomeAccessibilityService { *; }
