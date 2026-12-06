package dev.gio.androidfakerxposed.core;

import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Identifier formats, validation and random generation. */
public final class Fields {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static final class Spec {
        public final String key, title, group, kind, hint;
        public final boolean enabledByDefault;

        public Spec(String key, String title, String group, String kind, String hint, boolean enabled) {
            this.key = key;
            this.title = title;
            this.group = group;
            this.kind = kind;
            this.hint = hint;
            enabledByDefault = enabled;
        }
    }

    private static Spec id(String key, String title, String group, String kind, String hint) {
        return new Spec(key, title, group, kind, hint, true);
    }

    private static Spec build(String key, String title) {
        return new Spec(key, title, "Device", "text",
                "Reported inside selected app processes. Restart the app after changing Build fields.", false);
    }

    public static final List<Spec> ALL = List.of(
            id("android_id", "Android ID", "Identity", "hex16", "16 hexadecimal characters"),
            id("serial", "Hardware serial", "Identity", "serial", "1–32 letters, digits, dots, underscores or hyphens"),
            id("advertising_id", "Advertising ID", "Identity", "uuid", "A UUID; the all-zero UUID is also supported"),
            id("gsf", "Google Services Framework ID", "Identity", "gsf", "1–16 hexadecimal characters"),
            id("drm", "MediaDrm device ID", "Identity", "drm", "64 hexadecimal characters, decoded into 32 bytes"),
            id("imei", "IMEI · SIM 1", "Mobile", "imei", "15 digits with a valid check digit"),
            id("imei2", "IMEI · SIM 2", "Mobile", "imei", "15 digits with a valid check digit"),
            id("imsi", "Subscriber ID (IMSI)", "Mobile", "imsi", "5–15 digits; should start with your operator code"),
            id("iccid", "SIM serial (ICCID)", "Mobile", "iccid", "19–20 digits with a valid check digit"),
            id("phone", "Phone number", "Mobile", "phone", "7–15 digits, with an optional leading +"),
            id("eid", "eSIM EID", "Mobile", "eid", "32 digits; requires an eSIM API on the target device"),
            new Spec("operator", "Operator code", "Carrier", "operator", "MCC + MNC: 5 or 6 digits", true),
            new Spec("operator_name", "Operator name", "Carrier", "text", "The carrier name reported to the app", true),
            new Spec("country", "Country ISO", "Carrier", "country", "Two-letter country code, for example us", true),
            id("wifi_mac", "Wi-Fi MAC", "Network", "mac", "A locally administered unicast address is generated"),
            id("bssid", "Wi-Fi BSSID", "Network", "mac", "Six hexadecimal pairs separated by colons"),
            id("ssid", "Wi-Fi SSID", "Network", "ssid", "Up to 32 UTF-8 bytes; enter without surrounding quotes"),
            id("bluetooth", "Bluetooth MAC", "Network", "mac", "Six hexadecimal pairs separated by colons"),
            build("brand", "Brand"),
            build("manufacturer", "Manufacturer"),
            build("model", "Model"),
            build("device", "Device codename"),
            build("product", "Product"),
            build("board", "Board"),
            build("hardware", "Hardware"),
            build("bootloader", "Bootloader"),
            build("build_id", "Build ID"),
            build("display", "Build display"),
            build("fingerprint", "Build fingerprint"),
            build("radio", "Radio version"),
            build("tags", "Build tags"),
            build("type", "Build type"),
            build("host", "Build host"),
            build("user", "Build user"),
            build("incremental", "Incremental version"),
            build("release", "Android release"),
            new Spec("sdk", "Reported SDK level", "Device", "sdk",
                    "Advanced: changing this can break app compatibility. It does not install a different Android version.",
                    false)
    );

    public static Spec get(String key) {
        for (Spec spec : ALL) {
            if (spec.key.equals(key)) {
                return spec;
            }
        }
        throw new IllegalArgumentException("Unknown field");
    }

    /** Validates a user-entered value and returns it in canonical form, or throws with the field's hint. */
    public static String normalize(String key, String raw) {
        Spec spec = get(key);
        if (raw == null) {
            throw new IllegalArgumentException("Enter a value");
        }
        // SSIDs may legitimately start or end with spaces.
        String v = spec.kind.equals("ssid") ? raw : raw.trim();
        if (v.isEmpty() || v.length() > 256 || v.chars().anyMatch(c -> Character.isISOControl(c))) {
            throw new IllegalArgumentException("Use 1–256 characters without control characters");
        }
        boolean valid = true;
        switch (spec.kind) {
            case "hex16":
                valid = v.matches("[0-9a-fA-F]{16}");
                v = v.toLowerCase(Locale.ROOT);
                break;
            case "gsf":
                valid = v.matches("[0-9a-fA-F]{1,16}");
                v = v.toLowerCase(Locale.ROOT);
                break;
            case "drm":
                valid = v.matches("[0-9a-fA-F]{64}");
                v = v.toLowerCase(Locale.ROOT);
                break;
            case "mac":
                valid = v.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}");
                v = v.toUpperCase(Locale.ROOT);
                break;
            case "uuid":
                valid = v.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
                v = v.toLowerCase(Locale.ROOT);
                break;
            case "imei":
                valid = v.matches("[0-9]{15}") && luhn(v);
                break;
            case "iccid":
                valid = v.matches("[0-9]{19,20}") && luhn(v);
                break;
            case "imsi":
                valid = v.matches("[0-9]{5,15}");
                break;
            case "eid":
                valid = v.matches("[0-9]{32}");
                break;
            case "operator":
                valid = v.matches("[0-9]{5,6}");
                break;
            case "country":
                valid = v.matches("[a-zA-Z]{2}");
                v = v.toLowerCase(Locale.ROOT);
                break;
            case "phone":
                valid = v.matches("\\+?[0-9]{7,15}");
                break;
            case "serial":
                valid = v.matches("[A-Za-z0-9._-]{1,32}");
                break;
            case "ssid":
                valid = v.getBytes(StandardCharsets.UTF_8).length <= 32;
                break;
            case "sdk":
                valid = v.matches("[0-9]{2}") && Integer.parseInt(v) >= 21;
                break;
        }
        if (!valid) {
            throw new IllegalArgumentException(spec.hint);
        }
        return v;
    }

    /** Luhn checksum, used by IMEI and ICCID. Returns false for any non-digit. */
    public static boolean luhn(String s) {
        int sum = 0;
        boolean twice = false;
        for (int i = s.length() - 1; i >= 0; i--) {
            int n = s.charAt(i) - '0';
            if (n < 0 || n > 9) {
                return false;
            }
            if (twice) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            twice = !twice;
        }
        return sum % 10 == 0;
    }

    public static String withCheckDigit(String prefix) {
        for (int i = 0; i < 10; i++) {
            if (luhn(prefix + i)) {
                return prefix + i;
            }
        }
        throw new IllegalArgumentException("Not numeric");
    }

    private static String digits(int count) {
        StringBuilder out = new StringBuilder();
        while (count-- > 0) {
            out.append(RANDOM.nextInt(10));
        }
        return out.toString();
    }

    private static String hex(int count) {
        StringBuilder out = new StringBuilder();
        while (count-- > 0) {
            out.append("0123456789abcdef".charAt(RANDOM.nextInt(16)));
        }
        return out.toString();
    }

    /** A random value that passes {@link #normalize}; free-text and preset-only kinds throw. */
    public static String random(String key) {
        Spec spec = get(key);
        switch (spec.kind) {
            case "hex16":
            case "gsf":
                return hex(16);
            case "drm":
                return hex(64);
            case "uuid":
                return UUID.randomUUID().toString();
            case "imei":
                return withCheckDigit("004400" + digits(8));
            case "iccid":
                return withCheckDigit("8999" + digits(14));
            case "imsi":
                return "99901" + digits(10);
            case "eid":
                return "89" + digits(30);
            case "phone":
                return "+120255501" + String.format(Locale.ROOT, "%02d", RANDOM.nextInt(100));
            case "serial":
                return "P" + hex(13).toUpperCase(Locale.ROOT);
            case "mac": {
                byte[] bytes = new byte[6];
                RANDOM.nextBytes(bytes);
                // Clear the multicast bit and set the locally administered bit.
                bytes[0] = (byte) ((bytes[0] & 0xfc) | 2);
                StringJoiner joiner = new StringJoiner(":");
                for (byte b : bytes) {
                    joiner.add(String.format(Locale.ROOT, "%02X", b & 255));
                }
                return joiner.toString();
            }
            case "ssid":
                return "Home-" + hex(6);
            default:
                throw new IllegalArgumentException("Choose a device or carrier preset for this field");
        }
    }

    public static boolean canRandomize(String key) {
        String kind = get(key).kind;
        return !Set.of("text", "country", "operator", "sdk").contains(kind);
    }

    public static byte[] bytes(String hex) {
        if (hex == null || !hex.matches("(?i)([0-9a-f]{2})+")) {
            throw new IllegalArgumentException("Invalid hex");
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public static byte[] macBytes(String mac) {
        return bytes(normalize("wifi_mac", mac).replace(":", ""));
    }

    /** GSF IDs are stored as hex but the gservices provider reports them as unsigned decimal. */
    public static String gsfDecimal(String hex) {
        return Long.toUnsignedString(Long.parseUnsignedLong(normalize("gsf", hex), 16));
    }

    /** Slot index 1 maps to the second SIM; everything else to the first. */
    public static String imeiKey(Object[] args) {
        boolean secondSlot = args.length > 0 && args[0] instanceof Integer && (Integer) args[0] == 1;
        return secondSlot ? "imei2" : "imei";
    }

    public static boolean validPackage(String p) {
        return p != null
                && p.length() <= 200
                && p.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
                && !Set.of("android", "com.android.systemui", HookSnapshot.PACKAGE).contains(p);
    }

    private Fields() {
    }
}
