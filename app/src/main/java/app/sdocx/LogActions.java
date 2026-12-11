package app.sdocx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Show, share, save and delete the debug log – used by the main menu and the settings screen. */
final class LogActions {
    private static final String TAG = "LogActions";
    private static final int SHOW_MAX_BYTES = 256 * 1024;

    private LogActions() {}

    static void show(Activity a) {
        String text;
        boolean[] truncated = new boolean[1];
        try {
            text = DebugLog.tail(SHOW_MAX_BYTES, truncated);
        } catch (Exception e) {
            text = "";
        }
        if (text.trim().isEmpty()) {
            Toast.makeText(a, R.string.log_empty, Toast.LENGTH_LONG).show();
            return;
        }
        int pad = px(a, 16);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, px(a, 8), pad, 0);
        if (truncated[0]) {
            TextView note = new TextView(a);
            note.setText(R.string.log_truncated);
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            note.setTextColor(a.getColor(R.color.muted));
            note.setPadding(0, 0, 0, px(a, 6));
            box.addView(note);
        }
        final ScrollView scroll = new ScrollView(a);
        TextView body = new TextView(a);
        body.setText(text);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        body.setTextIsSelectable(true);
        body.setTextDirection(View.TEXT_DIRECTION_LTR);
        body.setTextColor(a.getColor(R.color.on_surface));
        scroll.addView(body);
        box.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(R.string.menu_log)
                .setView(box)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.log_share, (d, w) -> share(a))
                .create();
        dialog.show();
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    static void share(Activity a) {
        File f;
        try {
            f = DebugLog.export();
        } catch (Exception e) {
            f = null;
        }
        if (f == null || f.length() == 0) {
            Toast.makeText(a, R.string.log_empty, Toast.LENGTH_LONG).show();
            return;
        }
        Uri uri = LogProvider.uri(a);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, uri.getLastPathSegment())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(uri.getLastPathSegment(), uri));
        DebugLog.i(TAG, "Sharing debug log (" + f.length() + " bytes)");
        try {
            a.startActivity(Intent.createChooser(send, a.getString(R.string.log_share)));
        } catch (RuntimeException e) {
            Toast.makeText(a, a.getString(R.string.log_save_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
        }
    }

    static void startSave(Activity a, int requestCode) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, DebugLog.exportName());
        try {
            a.startActivityForResult(i, requestCode);
        } catch (RuntimeException e) {
            Toast.makeText(a, a.getString(R.string.log_save_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
        }
    }

    /** Copies the log into the document the user created (in the background). */
    static void finishSave(Activity a, Uri target) {
        if (target == null) return;
        new Thread(() -> {
            String error = null;
            try {
                File f = DebugLog.export();
                try (InputStream in = new FileInputStream(f);
                     OutputStream os = a.getContentResolver().openOutputStream(target, "wt")) {
                    if (os == null) throw new java.io.IOException("no output stream");
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                DebugLog.i(TAG, "Debug log saved (" + f.length() + " bytes)");
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                DebugLog.e(TAG, "Saving the debug log failed", e);
            }
            final String err = error;
            a.runOnUiThread(() -> Toast.makeText(a, err == null ? a.getString(R.string.log_saved)
                    : a.getString(R.string.log_save_failed, err), Toast.LENGTH_LONG).show());
        }, "save-log").start();
    }

    static void confirmDelete(Activity a, Runnable after) {
        new AlertDialog.Builder(a)
                .setMessage(R.string.log_delete_confirm)
                .setPositiveButton(R.string.log_delete, (d, w) -> {
                    DebugLog.clear();
                    Toast.makeText(a, R.string.log_deleted, Toast.LENGTH_LONG).show();
                    if (after != null) after.run();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static int px(Activity a, int dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, a.getResources().getDisplayMetrics()));
    }
}
