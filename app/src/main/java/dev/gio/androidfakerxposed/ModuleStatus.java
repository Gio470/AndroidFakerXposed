package dev.gio.androidfakerxposed;

/** Whether LSPosed loaded the module into AndroidFakerXposed itself. XposedEntry hooks this to return true. */
public final class ModuleStatus {
    public static boolean isActive() {
        return false;
    }

    private ModuleStatus() {
    }
}
