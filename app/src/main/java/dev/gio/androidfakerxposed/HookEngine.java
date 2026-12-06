package dev.gio.androidfakerxposed;

import android.database.MatrixCursor;
import android.net.Uri;
import android.os.*;
import dev.gio.androidfakerxposed.core.*;
import de.robv.android.xposed.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** Java API overrides inside a target app. Hardware, native code and system files are untouched. */
final class HookEngine {
    private final RuntimeConfig config;
    private final ClassLoader loader;
    /** Build field values as they were before any override, keyed like {@link #buildFields}. */
    private final Map<String, Object> originals = new HashMap<>();
    /** Static Build / Build.VERSION fields; "#sdk" is the legacy String Build.VERSION.SDK. */
    private final Map<String, Field> buildFields = new HashMap<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "AndroidFakerXposed-refresh");
        thread.setDaemon(true);
        return thread;
    });
    private long revision = Long.MIN_VALUE;

    HookEngine(ClassLoader loader, String pkg) {
        this.loader = loader;
        XSharedPreferences prefs = new XSharedPreferences(HookSnapshot.PACKAGE, HookSnapshot.FILE);
        config = new RuntimeConfig(pkg, () -> {
            prefs.reload();
            return prefs.getAll();
        });
    }

    void start() {
        install();
        config.refresh();
        sync();
        // Poll for newly published settings.
        worker.scheduleWithFixedDelay(() -> {
            try {
                config.refresh();
                sync();
            } catch (Throwable e) {
                XposedBridge.log("AndroidFakerXposed/refresh: " + e.getClass().getSimpleName());
            }
        }, 2, 2, TimeUnit.SECONDS);
    }

    /** Writes the current values into the static Build fields, restoring originals for unset ones. */
    private void sync() {
        long next = config.revision();
        if (next == revision) {
            return;
        }
        revision = next;
        for (var entry : buildFields.entrySet()) {
            try {
                String key = entry.getKey().replace("#sdk", "sdk");
                String value = config.value(key);
                Field field = entry.getValue();
                Object replacement;
                if (value == null) {
                    replacement = originals.get(entry.getKey());
                } else if (field.getType() == int.class) {
                    replacement = Integer.valueOf(value);
                } else {
                    replacement = value;
                }
                field.set(null, replacement);
            } catch (Throwable error) {
                XposedBridge.log("AndroidFakerXposed/build: " + error.getClass().getSimpleName());
            }
        }
    }

    private interface Action {
        void run(XC_MethodHook.MethodHookParam p) throws Throwable;
    }

    /**
     * Hooks every concrete method of {@code cls} whose name is in {@code names}. Errors from hooking
     * and from the callbacks are swallowed so a bad override never crashes the app.
     */
    private void hook(Class<?> cls, Set<String> names, Action before, Action after) {
        if (cls == null) {
            return;
        }
        for (Method method : cls.getDeclaredMethods()) {
            if (!names.contains(method.getName()) || Modifier.isAbstract(method.getModifiers())) {
                continue;
            }
            try {
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                        if (before != null) {
                            try {
                                before.run(p);
                            } catch (Throwable ignored) {
                            }
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                        if (after != null) {
                            try {
                                after.run(p);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private Class<?> cls(String name) {
        try {
            return XposedHelpers.findClass(name, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Class<?> returnType(XC_MethodHook.MethodHookParam p) {
        return ((Method) p.method).getReturnType();
    }

    /** Replaces the result of String / CharSequence getters with the value for {@code key}. */
    private void string(String key, String className, String... names) {
        hook(cls(className), Set.of(names), p -> {
            String value = config.value(key);
            if (value != null) {
                Class<?> type = returnType(p);
                if (type == String.class || type == CharSequence.class) {
                    p.setResult(value);
                }
            }
        }, null);
    }

    private void install() {
        String tele = "android.telephony.TelephonyManager";
        String sub = "android.telephony.SubscriptionInfo";

        hook(cls(tele), Set.of("getDeviceId", "getImei"), p -> {
            String key = Fields.imeiKey(p.args);
            String value = config.value(key);
            if (value != null) {
                p.setResult(value);
            }
        }, null);

        string("imsi", tele, "getSubscriberId");
        string("iccid", tele, "getSimSerialNumber");
        string("phone", tele, "getLine1Number", "getMsisdn");
        string("phone", "android.telephony.SubscriptionManager", "getPhoneNumber");
        string("iccid", sub, "getIccId");
        string("phone", sub, "getNumber");
        string("eid", "android.telephony.euicc.EuiccManager", "getEid");
        string("operator", tele, "getSimOperator", "getNetworkOperator",
                "getSimOperatorNumericForPhone", "getNetworkOperatorForPhone");
        string("operator_name", tele, "getSimOperatorName", "getNetworkOperatorName");
        string("operator_name", sub, "getCarrierName");
        string("country", tele, "getSimCountryIso", "getNetworkCountryIso");
        string("country", sub, "getCountryIso");

        // The operator code is MCC (first 3 digits) + MNC (the rest).
        hook(cls(sub), Set.of("getMcc", "getMnc", "getMccString", "getMncString"), p -> {
            String operator = config.value("operator");
            if (operator == null) {
                return;
            }
            String part = p.method.getName().startsWith("getMcc") ? operator.substring(0, 3) : operator.substring(3);
            if (returnType(p) == int.class) {
                p.setResult(Integer.parseInt(part));
            } else {
                p.setResult(part);
            }
        }, null);

        string("serial", "android.os.Build", "getSerial");
        string("radio", "android.os.Build", "getRadioVersion");

        hook(cls("android.provider.Settings$Secure"), Set.of("getString", "getStringForUser"), p -> {
            if (p.args.length < 2) {
                return;
            }
            String key = null;
            if ("android_id".equals(p.args[1])) {
                key = "android_id";
            } else if ("bluetooth_address".equals(p.args[1])) {
                key = "bluetooth";
            }
            String value = key == null ? null : config.value(key);
            if (value != null) {
                p.setResult(value);
            }
        }, null);

        string("wifi_mac", "android.net.wifi.WifiInfo", "getMacAddress");
        string("bssid", "android.net.wifi.WifiInfo", "getBSSID");
        hook(cls("android.net.wifi.WifiInfo"), Set.of("getSSID"), p -> {
            String ssid = config.value("ssid");
            if (ssid != null) {
                // WifiInfo.getSSID() returns UTF-8 SSIDs wrapped in double quotes.
                p.setResult("\"" + ssid + "\"");
            }
        }, null);
        string("bluetooth", "android.bluetooth.BluetoothAdapter", "getAddress");

        hook(cls("java.net.NetworkInterface"), Set.of("getHardwareAddress"), p -> {
            String mac = config.value("wifi_mac");
            if (mac != null && ((java.net.NetworkInterface) p.thisObject).getName().matches("wlan[0-9]+")) {
                p.setResult(Fields.macBytes(mac));
            }
        }, null);

        hook(cls("android.media.MediaDrm"), Set.of("getPropertyByteArray"), p -> {
            String drm = config.value("drm");
            if (drm != null && p.args.length == 1 && "deviceUniqueId".equals(p.args[0])) {
                p.setResult(Fields.bytes(drm));
            }
        }, null);

        hook(cls("android.content.ContentResolver"), Set.of("query"), p -> answerGsfQuery(p), null);

        advertising();
        build();
        properties();
    }

    /** Answers the gservices provider lookup for "android_id" (the GSF ID) with a one-row cursor. */
    private void answerGsfQuery(XC_MethodHook.MethodHookParam p) {
        String gsf = config.value("gsf");
        if (gsf == null || p.args.length < 3 || !(p.args[0] instanceof Uri)) {
            return;
        }
        Uri uri = (Uri) p.args[0];
        if (!"com.google.android.gsf.gservices".equals(uri.getAuthority())) {
            return;
        }
        boolean rootPath = uri.getPath() == null || uri.getPath().isEmpty() || uri.getPath().equals("/");
        if (!rootPath) {
            return;
        }
        // query(uri, projection, selection, selectionArgs, ...) or query(uri, projection, Bundle, ...).
        String[] selection = null;
        if (p.args.length > 3 && p.args[3] instanceof String[]) {
            selection = (String[]) p.args[3];
        } else if (p.args[2] instanceof Bundle) {
            selection = ((Bundle) p.args[2]).getStringArray("android:query-arg-sql-selection-args");
        }
        if (selection == null || selection.length != 1 || !"android_id".equals(selection[0])) {
            return;
        }
        String[] projection = (String[]) p.args[1];
        if (projection != null && !Arrays.equals(projection, new String[]{"name", "value"})) {
            return;
        }
        MatrixCursor cursor = new MatrixCursor(new String[]{"name", "value"}, 1);
        cursor.addRow(new Object[]{"android_id", Fields.gsfDecimal(gsf)});
        p.setResult(cursor);
    }

    /**
     * Covers both the Play services client class and the raw binder call (transaction 1 on
     * IAdvertisingIdService), whose reply parcel is rewritten after the real call succeeds.
     */
    private void advertising() {
        string("advertising_id", "com.google.android.gms.ads.identifier.AdvertisingIdClient$Info", "getId");
        // Caches whether each binder is the advertising ID service, to avoid repeated descriptor lookups.
        Map<IBinder, Boolean> known = Collections.synchronizedMap(new WeakHashMap<>());
        hook(cls("android.os.BinderProxy"), Set.of("transact"), p -> {
            String value = config.value("advertising_id");
            if (value == null || p.args.length < 3 || !(p.args[0] instanceof Integer) || (Integer) p.args[0] != 1) {
                return;
            }
            IBinder binder = (IBinder) p.thisObject;
            Boolean match = known.get(binder);
            if (match == null) {
                match = "com.google.android.gms.ads.identifier.internal.IAdvertisingIdService"
                        .equals(binder.getInterfaceDescriptor());
                known.put(binder, match);
            }
            if (match) {
                p.setObjectExtra("advertising_id", value);
            }
        }, p -> {
            Object value = p.getObjectExtra("advertising_id");
            if (value == null || p.hasThrowable() || !Boolean.TRUE.equals(p.getResult())
                    || !(p.args[2] instanceof Parcel)) {
                return;
            }
            Parcel reply = (Parcel) p.args[2];
            reply.setDataPosition(0);
            reply.setDataSize(0);
            reply.writeNoException();
            reply.writeString((String) value);
            reply.setDataPosition(0);
        });
    }

    /** Records the Build fields and their original values; sync() writes to them later. */
    private void build() {
        for (var entry : BuildFields.ALL.entrySet()) {
            try {
                Class<?> owner = entry.getValue().owner.equals("version") ? Build.VERSION.class : Build.class;
                Field field = owner.getDeclaredField(entry.getValue().name);
                field.setAccessible(true);
                originals.put(entry.getKey(), field.get(null));
                buildFields.put(entry.getKey(), field);
            } catch (Throwable ignored) {
            }
        }
        try {
            Field field = Build.VERSION.class.getDeclaredField("SDK");
            field.setAccessible(true);
            originals.put("#sdk", field.get(null));
            buildFields.put("#sdk", field);
        } catch (Throwable ignored) {
        }
    }

    /** Keeps SystemProperties reads consistent with the overridden Build fields. */
    private void properties() {
        hook(cls("android.os.SystemProperties"), Set.of("get", "getInt", "getLong"), p -> {
            if (p.args.length == 0 || !(p.args[0] instanceof String)) {
                return;
            }
            String key = BuildFields.keyForProperty((String) p.args[0]);
            String value = key == null ? null : config.value(key);
            if (value == null) {
                return;
            }
            Class<?> type = returnType(p);
            if (type == String.class) {
                p.setResult(value);
            } else if (type == int.class) {
                p.setResult(Integer.valueOf(value));
            } else if (type == long.class) {
                p.setResult(Long.valueOf(value));
            }
        }, null);
    }
}
