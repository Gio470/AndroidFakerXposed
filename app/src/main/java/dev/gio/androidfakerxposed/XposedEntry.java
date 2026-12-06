package dev.gio.androidfakerxposed;

import android.os.Process;
import dev.gio.androidfakerxposed.core.HookSnapshot;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.concurrent.atomic.AtomicBoolean;

/** LSPosed entry point: starts one HookEngine per hooked app process. */
public final class XposedEntry implements IXposedHookLoadPackage {
    private static final AtomicBoolean STARTED = new AtomicBoolean();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (HookSnapshot.PACKAGE.equals(lp.packageName)) {
            markActive(lp.classLoader);
            return;
        }
        // Skip system UIDs (app id below 10000) and System UI; only start once per process.
        if (Process.myUid() % 100000 < 10000
                || "com.android.systemui".equals(lp.packageName)
                || !STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            new HookEngine(lp.classLoader, lp.packageName).start();
        } catch (Throwable error) {
            XposedBridge.log("AndroidFakerXposed/start: " + error.getClass().getSimpleName());
        }
    }

    /** Lets AndroidFakerXposed's own Home tab see that LSPosed loaded the module. */
    private static void markActive(ClassLoader loader) {
        try {
            Class<?> status = XposedHelpers.findClass(ModuleStatus.class.getName(), loader);
            XposedBridge.hookMethod(status.getDeclaredMethod("isActive"), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    p.setResult(true);
                }
            });
        } catch (Throwable error) {
            XposedBridge.log("AndroidFakerXposed/status: " + error.getClass().getSimpleName());
        }
    }
}
