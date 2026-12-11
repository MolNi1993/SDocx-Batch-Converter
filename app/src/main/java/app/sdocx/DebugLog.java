package app.sdocx;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.RandomAccessFile;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Detailed debug log written to a text file inside the app's private storage.
 *
 * <p>When it records:
 * <ul>
 *   <li>during the first 24 hours after the first installation,</li>
 *   <li>afterwards during the first minutes after each start of the app (default 1 minute, adjustable),</li>
 *   <li>always when "log permanently" is set, or after a manual "switch on now" until the app is closed.</li>
 * </ul>
 * The file never leaves the device unless the user shares or saves it.
 */
public final class DebugLog {

    public static final long INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000;
    public static final int DEFAULT_MINUTES = 1;
    public static final int MAX_MINUTES = 525_600; // one year
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private static final String PREFS = "debug_log";
    private static final String KEY_MINUTES = "minutes";
    private static final String KEY_PERMANENT = "permanent";
    private static final String KEY_FIRST_START = "first_start";
    private static final String DIR = "logs";
    private static final String FILE = "debug-log.txt";
    private static final String FILE_OLD = "debug-log.old.txt";
    private static final String EXPORT = "debug-log-export.txt";

    /** Why the log is currently recording (or not). */
    public enum Reason { MANUAL, PERMANENT, INSTALL, WINDOW, INACTIVE }

    private static final Object LOCK = new Object();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "debug-log");
        t.setDaemon(true);
        return t;
    });

    private static Context app;
    private static SharedPreferences prefs;
    private static long processStart;
    private static long firstInstall;
    private static volatile boolean manual;
    private static Writer writer;
    private static boolean headerWritten;

    private DebugLog() {}

    public static synchronized void init(Context ctx) {
        if (app != null) return;
        app = ctx.getApplicationContext();
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        processStart = SystemClock.elapsedRealtime();
        firstInstall = resolveFirstInstall();
    }

    private static long resolveFirstInstall() {
        long t = 0;
        try {
            PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            t = pi.firstInstallTime;
        } catch (Exception ignored) {
            // fall back to the first start below
        }
        if (t <= 0) {
            t = prefs.getLong(KEY_FIRST_START, 0);
            if (t <= 0) {
                t = System.currentTimeMillis();
                prefs.edit().putLong(KEY_FIRST_START, t).apply();
            }
        }
        return t;
    }

    // ------------------------------------------------------------------ policy (pure, unit-tested)

    static Reason reason(long nowWall, long firstInstallWall, long sinceStartMs, int minutes,
                         boolean permanent, boolean manualOn) {
        if (manualOn) return Reason.MANUAL;
        if (permanent) return Reason.PERMANENT;
        if (firstInstallWall > 0 && nowWall >= firstInstallWall && nowWall - firstInstallWall < INSTALL_WINDOW_MS) {
            return Reason.INSTALL;
        }
        if (sinceStartMs >= 0 && sinceStartMs < minutes * 60_000L) return Reason.WINDOW;
        return Reason.INACTIVE;
    }

    public static Reason reason() {
        if (app == null) return Reason.INACTIVE;
        return reason(System.currentTimeMillis(), firstInstall, SystemClock.elapsedRealtime() - processStart,
                minutes(), permanent(), manual);
    }

    public static boolean isActive() {
        return reason() != Reason.INACTIVE;
    }

    // ------------------------------------------------------------------ settings

    public static int minutes() {
        return prefs == null ? DEFAULT_MINUTES : prefs.getInt(KEY_MINUTES, DEFAULT_MINUTES);
    }

    public static void setMinutes(int minutes) {
        int m = Math.max(1, Math.min(MAX_MINUTES, minutes));
        if (m == minutes()) return;
        prefs.edit().putInt(KEY_MINUTES, m).apply();
        i("DebugLog", "Logging time after each start set to " + m + " min");
    }

    public static boolean permanent() {
        return prefs != null && prefs.getBoolean(KEY_PERMANENT, false);
    }

    public static void setPermanent(boolean on) {
        if (on == permanent()) return;
        if (!on) i("DebugLog", "Permanent logging switched off");
        prefs.edit().putBoolean(KEY_PERMANENT, on).apply();
        if (on) i("DebugLog", "Permanent logging switched on");
    }

    public static boolean manual() {
        return manual;
    }

    public static void setManual(boolean on) {
        if (on == manual) return;
        if (!on) i("DebugLog", "Manual logging switched off");
        manual = on;
        if (on) i("DebugLog", "Manual logging switched on");
    }

    /** End of the 24-hour window after the first installation (wall clock). */
    public static long installWindowEnd() {
        return firstInstall + INSTALL_WINDOW_MS;
    }

    /** Remaining time of the logging window after this start, never negative. */
    public static long windowRemainingMs() {
        long left = minutes() * 60_000L - (SystemClock.elapsedRealtime() - processStart);
        return Math.max(0, left);
    }

    // ------------------------------------------------------------------ writing

    public static void i(String tag, String msg) { log('I', tag, msg, null); }

    public static void w(String tag, String msg) { log('W', tag, msg, null); }

    public static void e(String tag, String msg, Throwable t) { log('E', tag, msg, t); }

    private static void log(char level, String tag, String msg, Throwable t) {
        if (app == null || !isActive()) return;
        final String line = stamp(System.currentTimeMillis()) + " " + level + "/" + tag + ": " + msg
                + (t == null ? "" : "\n" + Log.getStackTraceString(t).trim());
        try {
            IO.execute(() -> writeLine(line));
        } catch (RuntimeException ignored) {
            // executor gone while the process ends
        }
    }

    /** Records an uncaught exception synchronously, because the process is about to end. */
    static void crash(Thread thread, Throwable t) {
        if (app == null || !isActive()) return;
        writeLine(stamp(System.currentTimeMillis()) + " E/Crash: uncaught exception in thread \""
                + thread.getName() + "\"\n" + Log.getStackTraceString(t).trim());
    }

    private static void writeLine(String line) {
        synchronized (LOCK) {
            try {
                File file = new File(dir(), FILE);
                if (file.length() > MAX_FILE_BYTES) rotate(file);
                if (writer == null) {
                    writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file, true),
                            StandardCharsets.UTF_8));
                }
                if (!headerWritten) {
                    writer.write(header());
                    headerWritten = true;
                }
                writer.write(line);
                writer.write('\n');
                writer.flush();
            } catch (IOException ignored) {
                closeQuietly();
            }
        }
    }

    private static void rotate(File file) {
        closeQuietly();
        File old = new File(dir(), FILE_OLD);
        if (old.exists() && !old.delete()) return;
        if (!file.renameTo(old)) file.delete();
        headerWritten = false;
    }

    private static void closeQuietly() {
        if (writer != null) {
            try {
                writer.close();
            } catch (IOException ignored) {
                // nothing to do
            }
            writer = null;
        }
    }

    private static String header() {
        String version = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ", "
                + BuildConfig.FLAVOR + ", " + BuildConfig.BUILD_TYPE + ")";
        StringBuilder sb = new StringBuilder();
        sb.append('\n').append("===== ").append(app.getString(R.string.app_name)).append(' ').append(version)
                .append(" – session started ").append(stamp(System.currentTimeMillis())).append(" =====\n");
        sb.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append(") · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" · ABI ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?").append('\n');
        sb.append("UI language: ").append(Lang.current(app)).append(" · system locale: ")
                .append(Locale.getDefault().toLanguageTag()).append('\n');
        sb.append("Log policy: reason=").append(reason()).append(", minutes after start=").append(minutes())
                .append(", permanent=").append(permanent()).append(", manual=").append(manual)
                .append(", first install=").append(stamp(firstInstall)).append('\n');
        return sb.toString();
    }

    private static String stamp(long wall) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date(wall));
    }

    private static File dir() {
        File d = new File(app.getFilesDir(), DIR);
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    // ------------------------------------------------------------------ reading / export

    /** Waits (briefly) until all queued lines are on disk. */
    public static void flush() {
        try {
            IO.submit(() -> { }).get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // best effort
        }
    }

    public static long sizeBytes() {
        if (app == null) return 0;
        synchronized (LOCK) {
            return new File(dir(), FILE_OLD).length() + new File(dir(), FILE).length();
        }
    }

    /** Older part plus current part, joined into one export file in the cache folder. */
    public static File export() throws IOException {
        flush();
        File out = new File(exportDir(), EXPORT);
        synchronized (LOCK) {
            try (OutputStream os = new FileOutputStream(out, false)) {
                copyInto(new File(dir(), FILE_OLD), os);
                copyInto(new File(dir(), FILE), os);
            }
        }
        return out;
    }

    static File exportDir() {
        File d = new File(app.getCacheDir(), DIR);
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    static File exportFile() {
        return new File(exportDir(), EXPORT);
    }

    /** File name offered when saving or sharing, e.g. "SDocx-debug-log-20261211-1530.txt". */
    public static String exportName() {
        return "SDocx-debug-log-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date()) + ".txt";
    }

    private static void copyInto(File f, OutputStream os) throws IOException {
        if (!f.isFile()) return;
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
    }

    /** The last {@code maxBytes} of the log as text, or "" when empty. */
    public static String tail(int maxBytes, boolean[] truncated) throws IOException {
        File f = export();
        long len = f.length();
        if (len == 0) return "";
        int n = (int) Math.min(len, maxBytes);
        byte[] b = new byte[n];
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            raf.seek(len - n);
            raf.readFully(b);
        }
        if (truncated != null && truncated.length > 0) truncated[0] = len > n;
        String s = new String(b, StandardCharsets.UTF_8);
        if (len > n) {
            int nl = s.indexOf('\n');
            if (nl >= 0 && nl < s.length() - 1) s = s.substring(nl + 1);
        }
        return s;
    }

    public static void clear() {
        flush();
        synchronized (LOCK) {
            closeQuietly();
            new File(dir(), FILE).delete();
            new File(dir(), FILE_OLD).delete();
            exportFile().delete();
            headerWritten = false;
        }
    }
}
