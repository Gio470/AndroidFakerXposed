# The source is public, so names stay readable in crash reports.
-dontobfuscate

# LSPosed loads the module by the name in assets/xposed_init and runs it inside other apps, so nothing it uses may be left out or changed.
-keep class dev.gio.androidfakerxposed.XposedEntry** { *; }
-keep class dev.gio.androidfakerxposed.HookEngine** { *; }
-keep class dev.gio.androidfakerxposed.ModuleStatus { *; }
-keep class dev.gio.androidfakerxposed.core.** { *; }

# These come with LSPosed, not with the app.
-dontwarn de.robv.android.xposed.**
