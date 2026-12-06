package dev.gio.androidfakerxposed.core;

import java.util.Map;

/** Holds the latest snapshot for one app. A missing or invalid file turns every override off. */
public final class RuntimeConfig {
    public interface Source {
        Map<String, ?> read() throws Exception;
    }

    private final Source source;
    private final String pkg;
    private volatile HookSnapshot.Selection selection = HookSnapshot.Selection.EMPTY;
    private volatile boolean loaded;
    private String lastText;

    public RuntimeConfig(String pkg, Source source) {
        this.pkg = pkg;
        this.source = source;
    }

    /** Re-reads the source; the snapshot is only re-parsed when its text changed. */
    public synchronized void refresh() {
        try {
            Object value = source.read().get(HookSnapshot.KEY);
            if (!(value instanceof String)) {
                throw new IllegalStateException("Settings have not been published");
            }
            String text = (String) value;
            if (!loaded || !text.equals(lastText)) {
                selection = HookSnapshot.parse(text).select(pkg);
            }
            loaded = true;
            lastText = text;
        } catch (Throwable ignored) {
            selection = HookSnapshot.Selection.EMPTY;
            loaded = false;
            lastText = null;
        }
    }

    public HookSnapshot.Selection snapshot() {
        return selection;
    }

    public boolean loaded() {
        return loaded;
    }

    public String value(String key) {
        return selection.value(key);
    }

    public long revision() {
        return selection.revision;
    }
}
