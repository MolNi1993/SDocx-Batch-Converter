package app.sdocx;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipException;

import app.sdocx.core.SdocxReader;
import app.sdocx.core.SdocxWriter;
import app.sdocx.core.TextCodec;

/**
 * Foreground service that performs the conversion, so it keeps running while the app is in the background
 * (within Android's limit of 6 hours for this kind of work on Android 15 and newer).
 */
public class ConversionService extends Service {

    private static final String TAG = "Service";
    static final String ACTION_START = "app.sdocx.START";
    static final String ACTION_CANCEL = "app.sdocx.CANCEL";

    private static final String CH_PROGRESS = "progress";
    private static final String CH_DONE = "done";
    private static final int NOTIF_PROGRESS = 1;
    private static final int NOTIF_DONE = 2;
    private static final long MAX_TXT_BYTES = 200L * 1024 * 1024;
    private static final long WAKE_LOCK_MS = 6L * 60 * 60 * 1000;

    private static volatile boolean running;
    private static volatile ConversionService active;
    private volatile boolean cancel;
    private volatile boolean timedOut;
    private PowerManager.WakeLock wakeLock;
    private long lastNotify;
    private long startWall;

    static boolean isRunning() { return running; }

    /** Localized error shown to the user as is. */
    private static final class UserError extends IOException {
        UserError(String message) { super(message); }
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_CANCEL.equals(action)) {
            DebugLog.i(TAG, "Cancel requested");
            ConversionService svc = active;
            if (svc != null) svc.cancel = true;
            cancel = true;
            if (!running) stopSelf();
            return START_NOT_STICKY;
        }
        createChannels();
        if (running) {
            // A job is still finishing; satisfy the foreground contract and let that job end normally.
            DebugLog.w(TAG, "Start ignored: a conversion is already running");
            startForegroundCompat(progressNotification(getString(R.string.notif_preparing), 0, 0, true, -1));
            active = this;
            return START_NOT_STICKY;
        }
        cancel = false;
        timedOut = false;
        startWall = System.currentTimeMillis();
        try {
            startForegroundCompat(progressNotification(getString(R.string.notif_preparing), 0, 0, true, -1));
        } catch (RuntimeException e) {
            // Android 12+: not allowed right now, e.g. because the daily time limit is used up.
            DebugLog.e(TAG, "Foreground service could not be started", e);
            final String msg = getString(R.string.err_background_blocked);
            AppState.get().update(p -> {
                p.running = false; p.finished = true; p.errors.add(msg);
            });
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        active = this;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SDocx:convert");
        wakeLock.acquire(WAKE_LOCK_MS);

        AppState s = AppState.get();
        final Job job = new Job(new ArrayList<>(s.inputs), s.mode, s.includeSubfolders,
                s.overwrite, s.keepStructure, s.includeTitle, s.outputTree);
        new Thread(() -> runJob(job), "converter").start();
        return START_NOT_STICKY;
    }

    private void startForegroundCompat(Notification n) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_PROGRESS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_PROGRESS, n);
        }
    }

    /** Android 15+: the time limit for "data sync" foreground services is used up. */
    @Override
    public void onTimeout(int startId, int fgsType) {
        handleTimeout();
    }

    /** Android 14: same callback for short services (not used, handled defensively). */
    @Override
    public void onTimeout(int startId) {
        handleTimeout();
    }

    private void handleTimeout() {
        DebugLog.w(TAG, "Android time limit for background work reached – stopping");
        timedOut = true;
        cancel = true;
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (RuntimeException ignored) {
            // already stopped
        }
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running) {
            cancel = true;
            DebugLog.i(TAG, "Service destroyed while running – cancelling");
        }
        super.onDestroy();
    }

    private static final class Job {
        final List<AppState.InputItem> inputs;
        final int mode;
        final boolean recursive, overwrite, structure, title;
        final Uri output;

        Job(List<AppState.InputItem> inputs, int mode, boolean recursive, boolean overwrite,
            boolean structure, boolean title, Uri output) {
            this.inputs = inputs; this.mode = mode; this.recursive = recursive;
            this.overwrite = overwrite; this.structure = structure; this.title = title; this.output = output;
        }
    }

    private void runJob(Job job) {
        AppState state = AppState.get();
        state.resetProgress();
        final long t0 = SystemClock.elapsedRealtime();
        state.update(p -> { p.running = true; p.scanning = true; p.startedAt = t0; p.current = ""; });
        ContentResolver cr = getContentResolver();
        boolean toSdocx = job.mode == AppState.MODE_TXT_TO_SDOCX;
        String inExt = toSdocx ? ".txt" : ".sdocx";
        String outExt = toSdocx ? ".sdocx" : ".txt";
        String outMime = toSdocx ? "application/octet-stream" : "text/plain";
        DebugLog.i(TAG, "Job started: " + (toSdocx ? "TXT -> SDOCX" : "SDOCX -> TXT")
                + ", inputs=" + job.inputs.size() + ", subfolders=" + job.recursive + ", overwrite=" + job.overwrite
                + ", keepStructure=" + job.structure + ", titleLine=" + job.title
                + ", output=" + (job.output == null ? "none" : Saf.describeTree(this, job.output)));
        try {
            if (job.output == null) throw new UserError(getString(R.string.toast_need_output));
            // Phase 1: expand folders into files (before writing, so new outputs are never read again).
            List<Saf.Found> files = new ArrayList<>();
            for (AppState.InputItem item : job.inputs) {
                if (cancel) break;
                if (item.folder) {
                    int before = files.size();
                    try {
                        String root = DocumentsContract.getTreeDocumentId(item.uri);
                        Saf.scan(cr, item.uri, root, "", inExt, job.recursive, files, () -> cancel, 0);
                        DebugLog.i(TAG, "Folder '" + item.name + "': " + (files.size() - before) + " " + inExt + " file(s)");
                    } catch (RuntimeException e) {
                        DebugLog.e(TAG, "Folder '" + item.name + "' could not be read", e);
                        final String msg = getString(R.string.err_folder_unreadable, item.name);
                        state.update(p -> p.errors.add(msg));
                    }
                } else {
                    files.add(new Saf.Found(item.uri, item.name, ""));
                }
            }
            final int total = files.size();
            final long t1 = SystemClock.elapsedRealtime();
            state.update(p -> { p.scanning = false; p.total = total; p.processingStartedAt = t1; p.current = ""; });
            DebugLog.i(TAG, "Scan finished after " + (t1 - t0) + " ms: " + total + " file(s) to convert");
            notifyProgress(0, total, "", -1, true);

            Output out = new Output(cr, job.output, job.overwrite);
            for (int i = 0; i < files.size() && !cancel; i++) {
                Saf.Found f = files.get(i);
                final String label = f.relDir.isEmpty() ? f.name : f.relDir + "/" + f.name;
                state.update(p -> p.current = label);
                long elapsed = SystemClock.elapsedRealtime() - t1;
                notifyProgress(i, total, f.name, Durations.remaining(elapsed, i, total), false);
                long fileStart = SystemClock.elapsedRealtime();
                String error = null;
                try {
                    String base = baseName(f.name);
                    String rel = job.structure ? f.relDir : "";
                    if (toSdocx) {
                        byte[] raw = readAll(cr, f.uri);
                        String text = TextCodec.decode(raw);
                        try (OutputStream os = out.open(rel, base + outExt, outMime)) {
                            SdocxWriter.write(base, text, os);
                        }
                        DebugLog.i(TAG, "OK " + label + " (" + raw.length + " bytes, "
                                + (SystemClock.elapsedRealtime() - fileStart) + " ms)");
                    } else {
                        SdocxReader.Note note;
                        try (InputStream in = cr.openInputStream(f.uri)) {
                            if (in == null) throw new FileNotFoundException("no input stream");
                            note = SdocxReader.read(in);
                        }
                        byte[] txt = TextCodec.encode(note.toPlainText(job.title));
                        try (OutputStream os = out.open(rel, base + outExt, outMime)) {
                            os.write(txt);
                        }
                        DebugLog.i(TAG, "OK " + label + " (" + txt.length + " bytes text, "
                                + (SystemClock.elapsedRealtime() - fileStart) + " ms)");
                    }
                } catch (Exception e) {
                    error = label + ": " + describe(e);
                    DebugLog.e(TAG, "FAILED " + label, e);
                }
                final String err = error;
                state.update(p -> {
                    p.done++;
                    if (err == null) p.ok++; else { p.failed++; p.errors.add(err); }
                });
            }
        } catch (Exception e) {
            DebugLog.e(TAG, "Job aborted", e);
            final String msg = getString(R.string.err_abort, describe(e));
            state.update(p -> p.errors.add(msg));
        } finally {
            final boolean wasCancelled = cancel && !timedOut;
            final boolean wasTimedOut = timedOut;
            final long end = SystemClock.elapsedRealtime();
            state.update(p -> {
                p.running = false; p.finished = true; p.cancelled = wasCancelled; p.timedOut = wasTimedOut;
                p.current = ""; p.endedAt = end;
            });
            AppState.Progress p = state.snapshot();
            DebugLog.i(TAG, "Job finished after " + Durations.format(end - t0) + ": ok=" + p.ok + ", failed="
                    + p.failed + ", total=" + p.total + ", cancelled=" + wasCancelled + ", timedOut=" + wasTimedOut);
            finish(p);
        }
    }

    /** Short, translated reason for a failed file. Technical details go to the debug log. */
    private String describe(Exception e) {
        if (e instanceof UserError) return e.getMessage();
        if (e instanceof SdocxReader.FormatException || e instanceof ZipException) return getString(R.string.err_not_sdocx);
        if (e instanceof IllegalStateException || e instanceof IndexOutOfBoundsException) return getString(R.string.err_damaged);
        if (e instanceof FileNotFoundException) return getString(R.string.err_unreadable);
        if (e instanceof SecurityException) return getString(R.string.err_no_access);
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }

    private void finish(AppState.Progress p) {
        running = false;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        ConversionService target = active != null ? active : this;
        active = null;
        try {
            target.stopForeground(STOP_FOREGROUND_REMOVE);
            if (target != this) stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (RuntimeException ignored) {
            // already stopped
        }
        String title = getString(p.timedOut ? R.string.notif_timeout_title
                : p.cancelled ? R.string.notif_cancelled_title : R.string.channel_done);
        String text = p.total == 0 && p.errors.isEmpty() ? getString(R.string.status_none_found)
                : getString(R.string.notif_summary, p.ok, p.failed);
        if (p.endedAt > 0 && p.startedAt > 0) {
            text += " · " + getString(R.string.time_total, Durations.format(p.endedAt - p.startedAt));
        }
        Notification n = new Notification.Builder(this, CH_DONE)
                .setSmallIcon(R.drawable.ic_stat_convert)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .build();
        NotificationManager nm = getSystemService(NotificationManager.class);
        try {
            nm.notify(NOTIF_DONE, n);
        } catch (SecurityException ignored) {
            // notifications not permitted
        }
        target.stopSelf();
        if (target != this) stopSelf();
    }

    // ---------------------------------------------------------------- output handling

    /** Writes into the chosen output tree, creating sub-folders and resolving name clashes. */
    private final class Output {
        final ContentResolver cr;
        final Uri tree;
        final boolean overwrite;
        final Map<String, String> dirIds = new HashMap<>();
        final Map<String, Map<String, Saf.Child>> listings = new HashMap<>();

        Output(ContentResolver cr, Uri tree, boolean overwrite) {
            this.cr = cr;
            this.tree = tree;
            this.overwrite = overwrite;
            dirIds.put("", DocumentsContract.getTreeDocumentId(tree));
        }

        private Map<String, Saf.Child> listing(String dirId) {
            Map<String, Saf.Child> m = listings.get(dirId);
            if (m == null) {
                m = Saf.children(cr, tree, dirId);
                listings.put(dirId, m);
            }
            return m;
        }

        private String dir(String rel) throws IOException {
            String id = dirIds.get(rel);
            if (id != null) return id;
            int slash = rel.lastIndexOf('/');
            String parentRel = slash >= 0 ? rel.substring(0, slash) : "";
            String name = slash >= 0 ? rel.substring(slash + 1) : rel;
            String parentId = dir(parentRel);
            Map<String, Saf.Child> kids = listing(parentId);
            Saf.Child existing = kids.get(name);
            if (existing != null && existing.dir) {
                id = existing.docId;
            } else {
                Uri created = DocumentsContract.createDocument(cr,
                        DocumentsContract.buildDocumentUriUsingTree(tree, parentId), Document.MIME_TYPE_DIR, name);
                if (created == null) throw new UserError(getString(R.string.err_create_folder, rel));
                id = DocumentsContract.getDocumentId(created);
                kids.put(name, new Saf.Child(id, name, true));
            }
            dirIds.put(rel, id);
            return id;
        }

        OutputStream open(String rel, String fileName, String mime) throws IOException {
            String dirId = dir(rel);
            Map<String, Saf.Child> kids = listing(dirId);
            Saf.Child existing = kids.get(fileName);
            Uri target;
            if (existing != null && !existing.dir && overwrite) {
                target = DocumentsContract.buildDocumentUriUsingTree(tree, existing.docId);
            } else {
                String name = fileName;
                if (existing != null) name = uniqueName(kids, fileName);
                target = DocumentsContract.createDocument(cr,
                        DocumentsContract.buildDocumentUriUsingTree(tree, dirId), mime, name);
                if (target == null) throw new UserError(getString(R.string.err_create_file));
                String id = DocumentsContract.getDocumentId(target);
                String actual = name;
                try {
                    actual = Saf.displayNameOf(cr, target, name);
                } catch (RuntimeException ignored) {
                    // keep requested name
                }
                kids.put(actual, new Saf.Child(id, actual, false));
            }
            OutputStream os = cr.openOutputStream(target, "wt");
            if (os == null) throw new UserError(getString(R.string.err_output_not_writable));
            return os;
        }
    }

    static String uniqueName(Map<String, ?> existing, String fileName) {
        int dot = fileName.lastIndexOf('.');
        String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        for (int i = 1; i < 10000; i++) {
            String candidate = stem + " (" + i + ")" + ext;
            if (!existing.containsKey(candidate)) return candidate;
        }
        return stem + " (" + System.currentTimeMillis() + ")" + ext;
    }

    // ---------------------------------------------------------------- helpers

    static String baseName(String name) {
        int dot = name.lastIndexOf('.');
        String lower = name.toLowerCase(Locale.ROOT);
        if (dot > 0 && (lower.endsWith(".txt") || lower.endsWith(".sdocx"))) return name.substring(0, dot);
        return name;
    }

    private byte[] readAll(ContentResolver cr, Uri uri) throws IOException {
        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) throw new FileNotFoundException("no input stream");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_TXT_BYTES) throw new UserError(getString(R.string.err_too_large));
                bo.write(buf, 0, n);
            }
            return bo.toByteArray();
        }
    }

    private void createChannels() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel progress = new NotificationChannel(CH_PROGRESS,
                getString(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW);
        progress.setShowBadge(false);
        nm.createNotificationChannel(progress);
        nm.createNotificationChannel(new NotificationChannel(CH_DONE,
                getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT));
    }

    private PendingIntent openAppIntent() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification progressNotification(String text, int done, int total, boolean indeterminate, long remainingMs) {
        Intent cancelIntent = new Intent(this, ConversionService.class).setAction(ACTION_CANCEL);
        PendingIntent cancelPi = PendingIntent.getService(this, 1, cancelIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        int percent = total > 0 ? (int) (100L * done / total) : 0;
        Notification.Builder b = new Notification.Builder(this, CH_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_convert)
                .setContentTitle(total > 0 ? getString(R.string.notif_progress_title, done, total, percent)
                        : getString(R.string.app_name))
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(startWall > 0 ? startWall : System.currentTimeMillis())
                .setUsesChronometer(true)
                .setContentIntent(openAppIntent())
                .setProgress(Math.max(total, 1), done, indeterminate)
                .addAction(new Notification.Action.Builder(null, getString(R.string.cancel), cancelPi).build());
        if (remainingMs >= 0) b.setSubText(getString(R.string.time_remaining, Durations.format(remainingMs)));
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    private void notifyProgress(int done, int total, String name, long remainingMs, boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastNotify < 400 && done != 0 && done != total) return;
        lastNotify = now;
        NotificationManager nm = getSystemService(NotificationManager.class);
        try {
            nm.notify(NOTIF_PROGRESS, progressNotification(name, done, total, total == 0, remainingMs));
        } catch (SecurityException ignored) {
            // notifications not permitted
        }
    }

    static void start(Context ctx) {
        Intent i = new Intent(ctx, ConversionService.class).setAction(ACTION_START);
        ctx.startForegroundService(i);
    }

    static void requestCancel(Context ctx) {
        Intent i = new Intent(ctx, ConversionService.class).setAction(ACTION_CANCEL);
        try {
            ctx.startService(i);
        } catch (RuntimeException e) {
            DebugLog.e(TAG, "Cancel request could not be delivered", e);
        }
    }
}
