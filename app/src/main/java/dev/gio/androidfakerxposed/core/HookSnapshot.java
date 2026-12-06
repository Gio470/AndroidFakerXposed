package dev.gio.androidfakerxposed.core;

import java.util.*;
import org.json.*;

/** Values shared with hooked apps. Profile names and disabled values are never included. */
public final class HookSnapshot {
    public static final String PACKAGE = "dev.gio.androidfakerxposed", FILE = "hook_runtime", KEY = "snapshot";
    public static final int SCHEMA = 2;

    private final long revision;
    private final boolean enabled;
    private final Map<String, String> assignments;
    private final Map<String, Map<String, String>> profiles;

    private HookSnapshot(long revision, boolean enabled, Map<String, String> assignments,
            Map<String, Map<String, String>> profiles) {
        this.revision = revision;
        this.enabled = enabled;
        this.assignments = assignments;
        this.profiles = profiles;
    }

    /** Parses and fully re-validates a published snapshot; any bad entry rejects the whole snapshot. */
    public static HookSnapshot parse(String text) throws JSONException {
        if (text == null || text.length() > 1_048_576) {
            throw new IllegalArgumentException("Invalid runtime snapshot size");
        }
        JSONObject json = new JSONObject(text);
        if (!"androidfakerxposed.hooks".equals(json.getString("format")) || json.getInt("schema") != SCHEMA) {
            throw new IllegalArgumentException("Unsupported runtime snapshot");
        }
        long revision = json.getLong("revision");
        if (revision < 0) {
            throw new IllegalArgumentException("Invalid revision");
        }
        boolean enabled = json.getBoolean("enabled");

        JSONObject entries = json.getJSONObject("profiles");
        if (entries.length() > 150) {
            throw new IllegalArgumentException("Invalid profile count");
        }
        Map<String, Map<String, String>> profiles = new HashMap<>();
        for (Iterator<String> keys = entries.keys(); keys.hasNext(); ) {
            String id = keys.next();
            UUID.fromString(id); // throws if the profile id is not a UUID
            JSONObject values = entries.getJSONObject(id);
            if (values.length() > Fields.ALL.size()) {
                throw new IllegalArgumentException("Too many fields");
            }
            Map<String, String> normalized = new HashMap<>();
            for (Iterator<String> fields = values.keys(); fields.hasNext(); ) {
                String key = fields.next();
                Object value = values.get(key);
                if (!(value instanceof String)) {
                    throw new IllegalArgumentException("Runtime values must be strings");
                }
                normalized.put(key, Fields.normalize(key, (String) value));
            }
            profiles.put(id, Collections.unmodifiableMap(normalized));
        }

        JSONObject apps = json.getJSONObject("apps");
        if (apps.length() > 150) {
            throw new IllegalArgumentException("Too many assignments");
        }
        Map<String, String> assignments = new HashMap<>();
        for (Iterator<String> keys = apps.keys(); keys.hasNext(); ) {
            String pkg = keys.next();
            String id = apps.getString(pkg);
            if (!Fields.validPackage(pkg) || !profiles.containsKey(id)) {
                throw new IllegalArgumentException("Invalid assignment");
            }
            assignments.put(pkg, id);
        }
        return new HookSnapshot(revision, enabled,
                Collections.unmodifiableMap(assignments), Collections.unmodifiableMap(profiles));
    }

    public Selection select(String pkg) {
        String id = assignments.get(pkg);
        boolean assigned = id != null;
        return new Selection(revision, enabled && assigned,
                assigned ? id : "", assigned ? profiles.get(id) : Collections.emptyMap());
    }

    public static final class Selection {
        public static final Selection EMPTY = new Selection(-1, false, "", Collections.emptyMap());

        public final long revision;
        public final boolean active;
        public final String profile;
        public final Map<String, String> values;

        private Selection(long revision, boolean active, String profile, Map<String, String> values) {
            this.revision = revision;
            this.active = active;
            this.profile = profile;
            this.values = values;
        }

        /** The override for {@code key}, or null when this app has no active profile. */
        public String value(String key) {
            return active ? values.get(key) : null;
        }
    }
}
