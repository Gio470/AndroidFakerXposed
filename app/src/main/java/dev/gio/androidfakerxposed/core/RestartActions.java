package dev.gio.androidfakerxposed.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Force-stops selected apps with root. Only validated package names reach the shell. */
public final class RestartActions {
    public enum Status { APPS_CLOSED, PARTIAL, ROOT_UNAVAILABLE, ROOT_DENIED, TIMED_OUT, FAILED, NO_APPS }

    public static final class Result {
        public final Status status;
        public final int completed, total;

        public Result(Status status, int completed, int total) {
            this.status = status;
            this.completed = completed;
            this.total = total;
        }
    }

    public static final class Output {
        public final int exit;
        public final boolean timedOut;
        public final String text;

        public Output(int exit, boolean timedOut, String text) {
            this.exit = exit;
            this.timedOut = timedOut;
            this.text = text;
        }
    }

    public interface Runner {
        Output run(List<String> command, long timeoutMillis) throws IOException, InterruptedException;
    }

    static final String ROOT = "ROOT_OK";
    /** Exits with 77 unless the shell really is uid 0, then prints the ROOT marker. */
    static final String ROOT_CHECK = "[ \"$(id -u)\" = \"0\" ] || exit 77\nprintf 'ROOT_OK\\n'\n";

    public enum Root { GRANTED, DENIED, MISSING }

    /** Asks su for a root shell, the same way Fast Reboot does. */
    public static Root checkRoot(Runner runner) {
        Output output = execute(ROOT_CHECK, 15000L, runner);
        if (output == null) {
            return Root.MISSING;
        }
        boolean rootConfirmed = !output.timedOut
                && Arrays.asList(output.text.split("\\r?\\n")).contains(ROOT);
        return rootConfirmed ? Root.GRANTED : Root.DENIED;
    }

    public static Result closeApps(List<String> packages, int user, Runner runner) {
        if (user < 0 || user > 21474) {
            throw new IllegalArgumentException("Invalid Android user");
        }
        if (packages.size() > 150) {
            throw new IllegalArgumentException("Too many apps");
        }
        List<String> targets = new ArrayList<>(new LinkedHashSet<>(packages));
        for (String pkg : targets) {
            if (!Fields.validPackage(pkg)) {
                throw new IllegalArgumentException("Invalid restart target");
            }
        }
        if (targets.isEmpty()) {
            return new Result(Status.NO_APPS, 0, 0);
        }

        // One script: the root check, then a force-stop per app that prints DONE_<index> on success.
        StringBuilder script = new StringBuilder(ROOT_CHECK);
        for (int i = 0; i < targets.size(); i++) {
            script.append("if am force-stop --user ").append(user).append(' ').append(targets.get(i))
                    .append("; then printf 'DONE_").append(i).append("\\n'; fi\n");
        }
        Output output = execute(script.toString(), Math.min(180000L, 45000L + targets.size() * 1000L), runner);
        if (output == null) {
            return new Result(Status.ROOT_UNAVAILABLE, 0, targets.size());
        }

        Set<String> lines = new HashSet<>(Arrays.asList(output.text.split("\\r?\\n")));
        int done = 0;
        for (int i = 0; i < targets.size(); i++) {
            if (lines.contains("DONE_" + i)) {
                done++;
            }
        }
        Status status = output.timedOut ? Status.TIMED_OUT
                : !lines.contains(ROOT) ? Status.ROOT_DENIED
                : done == targets.size() ? Status.APPS_CLOSED
                : done > 0 ? Status.PARTIAL
                : Status.FAILED;
        return new Result(status, done, targets.size());
    }

    /** Runs the script through su. Returns null when su cannot be started at all. */
    static Output execute(String script, long timeout, Runner runner) {
        try {
            return runner.run(Arrays.asList("su", "-c", script), timeout);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Output(-1, true, "");
        } catch (IOException e) {
            return null;
        }
    }

    public static final class ProcessRunner implements Runner {
        @Override
        public Output run(List<String> command, long timeout) throws IOException, InterruptedException {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            ByteArrayOutputStream capture = new ByteArrayOutputStream();
            // Drain output on a separate thread so a chatty process cannot block; keep at most 64 KiB.
            Thread reader = new Thread(() -> {
                try (InputStream in = process.getInputStream()) {
                    byte[] buffer = new byte[1024];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        synchronized (capture) {
                            int keep = Math.min(n, 65536 - capture.size());
                            if (keep > 0) {
                                capture.write(buffer, 0, keep);
                            }
                        }
                    }
                } catch (IOException ignored) {
                }
            }, "AndroidFakerXposed-root");
            reader.setDaemon(true);
            reader.start();
            try {
                boolean finished = process.waitFor(timeout, TimeUnit.MILLISECONDS);
                if (!finished) {
                    process.destroyForcibly();
                }
                reader.join(1000);
                String text;
                synchronized (capture) {
                    text = new String(capture.toByteArray(), StandardCharsets.UTF_8);
                }
                return new Output(finished ? process.exitValue() : -1, !finished, text);
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        }
    }

    private RestartActions() {
    }
}
