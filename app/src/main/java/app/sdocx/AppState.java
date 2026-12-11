package app.sdocx;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Process-wide state shared by the activity and the background service. */
public final class AppState {

    public static final int MODE_TXT_TO_SDOCX = 0;
    public static final int MODE_SDOCX_TO_TXT = 1;

    // Defaults, also used by "Reset".
    static final int DEFAULT_MODE = MODE_TXT_TO_SDOCX;
    static final boolean DEFAULT_SUBFOLDERS = true;
    static final boolean DEFAULT_OVERWRITE = false;
    static final boolean DEFAULT_STRUCTURE = true;
    static final boolean DEFAULT_TITLE = true;

    public static final class InputItem {
        public final Uri uri;
        public final boolean folder;
        public final String name;

        public InputItem(Uri uri, boolean folder, String name) {
            this.uri = uri;
            this.folder = folder;
            this.name = name;
        }
    }

    /** Snapshot of the running / finished job, published to listeners. Times use elapsedRealtime(). */
    public static final class Progress {
        public boolean running;
        public boolean finished;
        public boolean cancelled;
        public boolean timedOut;
        public boolean scanning;
        public int total;
        public int done;
        public int ok;
        public int failed;
        public long startedAt;
        public long processingStartedAt;
        public long endedAt;
        public String current = "";
        public final List<String> errors = new ArrayList<>();

        Progress copy() {
            Progress p = new Progress();
            p.running = running; p.finished = finished; p.cancelled = cancelled; p.timedOut = timedOut;
            p.scanning = scanning; p.total = total; p.done = done; p.ok = ok; p.failed = failed;
            p.startedAt = startedAt; p.processingStartedAt = processingStartedAt; p.endedAt = endedAt;
            p.current = current;
            p.errors.addAll(errors);
            return p;
        }
    }

    public interface Listener { void onProgress(Progress p); }

    private static final AppState INSTANCE = new AppState();

    public static AppState get() { return INSTANCE; }

    public final List<InputItem> inputs = new ArrayList<>();
    public int mode = DEFAULT_MODE;
    public boolean includeSubfolders = DEFAULT_SUBFOLDERS;
    public boolean overwrite = DEFAULT_OVERWRITE;
    public boolean keepStructure = DEFAULT_STRUCTURE;
    public boolean includeTitle = DEFAULT_TITLE;
    public Uri outputTree;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private Progress progress = new Progress();
    private boolean loaded;

    private AppState() {}

    public synchronized void load(Context ctx) {
        if (loaded) return;
        loaded = true;
        SharedPreferences sp = prefs(ctx);
        mode = sp.getInt("mode", DEFAULT_MODE);
        includeSubfolders = sp.getBoolean("sub", DEFAULT_SUBFOLDERS);
        overwrite = sp.getBoolean("overwrite", DEFAULT_OVERWRITE);
        keepStructure = sp.getBoolean("structure", DEFAULT_STRUCTURE);
        includeTitle = sp.getBoolean("title", DEFAULT_TITLE);
        String out = sp.getString("output", null);
        outputTree = out == null ? null : Uri.parse(out);
    }

    public void save(Context ctx) {
        prefs(ctx).edit()
                .putInt("mode", mode)
                .putBoolean("sub", includeSubfolders)
                .putBoolean("overwrite", overwrite)
                .putBoolean("structure", keepStructure)
                .putBoolean("title", includeTitle)
                .putString("output", outputTree == null ? null : outputTree.toString())
                .apply();
    }

    /** Back to the state right after installation: no inputs, no output folder, default options, no result. */
    public void resetAll(Context ctx) {
        inputs.clear();
        mode = DEFAULT_MODE;
        includeSubfolders = DEFAULT_SUBFOLDERS;
        overwrite = DEFAULT_OVERWRITE;
        keepStructure = DEFAULT_STRUCTURE;
        includeTitle = DEFAULT_TITLE;
        outputTree = null;
        synchronized (this) {
            progress = new Progress();
        }
        releaseUnusedGrants(ctx);
        save(ctx);
    }

    /** Gives back stored folder access that is no longer needed (not an input and not the output folder). */
    public void releaseUnusedGrants(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        List<UriPermission> held;
        try {
            held = cr.getPersistedUriPermissions();
        } catch (RuntimeException e) {
            return;
        }
        for (UriPermission p : held) {
            Uri uri = p.getUri();
            if (uri.equals(outputTree)) continue;
            boolean used = false;
            for (InputItem it : inputs) if (it.uri.equals(uri)) { used = true; break; }
            if (used) continue;
            int flags = (p.isReadPermission() ? Intent.FLAG_GRANT_READ_URI_PERMISSION : 0)
                    | (p.isWritePermission() ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0);
            try {
                cr.releasePersistableUriPermission(uri, flags);
            } catch (RuntimeException ignored) {
                // already gone
            }
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public void addListener(Listener l) {
        listeners.add(l);
        l.onProgress(snapshot());
    }

    public void removeListener(Listener l) { listeners.remove(l); }

    public synchronized Progress snapshot() { return progress.copy(); }

    /** Mutates the progress under lock and notifies listeners on the main thread. */
    public void update(Consumer<Progress> change) {
        final Progress snap;
        synchronized (this) {
            change.accept(progress);
            snap = progress.copy();
        }
        main.post(() -> {
            for (Listener l : listeners) l.onProgress(snap);
        });
    }

    public synchronized void resetProgress() { progress = new Progress(); }
}
