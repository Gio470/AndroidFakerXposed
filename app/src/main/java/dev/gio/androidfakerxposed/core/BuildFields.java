package dev.gio.androidfakerxposed.core;

import java.util.*;

/** Maps Build field keys to their android.os.Build / Build.VERSION field and system property. */
public final class BuildFields {
    public static final class Binding {
        public final String owner, name, property;

        Binding(String owner, String name, String property) {
            this.owner = owner;
            this.name = name;
            this.property = property;
        }
    }

    public static final Map<String, Binding> ALL;

    static {
        Map<String, Binding> m = new LinkedHashMap<>();
        add(m, "serial", "SERIAL", "ro.serialno");
        add(m, "brand", "BRAND", "ro.product.brand");
        add(m, "manufacturer", "MANUFACTURER", "ro.product.manufacturer");
        add(m, "model", "MODEL", "ro.product.model");
        add(m, "device", "DEVICE", "ro.product.device");
        add(m, "product", "PRODUCT", "ro.product.name");
        add(m, "board", "BOARD", "ro.product.board");
        add(m, "hardware", "HARDWARE", "ro.hardware");
        add(m, "bootloader", "BOOTLOADER", "ro.bootloader");
        add(m, "build_id", "ID", "ro.build.id");
        add(m, "display", "DISPLAY", "ro.build.display.id");
        add(m, "fingerprint", "FINGERPRINT", "ro.build.fingerprint");
        add(m, "radio", "RADIO", "gsm.version.baseband");
        add(m, "tags", "TAGS", "ro.build.tags");
        add(m, "type", "TYPE", "ro.build.type");
        add(m, "host", "HOST", "ro.build.host");
        add(m, "user", "USER", "ro.build.user");
        m.put("incremental", new Binding("version", "INCREMENTAL", "ro.build.version.incremental"));
        m.put("release", new Binding("version", "RELEASE", "ro.build.version.release"));
        m.put("sdk", new Binding("version", "SDK_INT", "ro.build.version.sdk"));
        ALL = Collections.unmodifiableMap(m);
    }

    private static void add(Map<String, Binding> m, String key, String name, String property) {
        m.put(key, new Binding("build", name, property));
    }

    public static String keyForProperty(String property) {
        for (var entry : ALL.entrySet()) {
            if (entry.getValue().property.equals(property)) {
                return entry.getKey();
            }
        }
        return null;
    }

    private BuildFields() {
    }
}
