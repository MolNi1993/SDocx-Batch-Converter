package app.sdocx;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.SubMenu;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends BaseActivity implements AppState.Listener {

    private static final String TAG = "Main";
    private static final int REQ_FILES = 10;
    private static final int REQ_FOLDER = 11;
    private static final int REQ_OUTPUT = 12;
    private static final int REQ_SAVE_LOG = 13;
    private static final int MAX_ROWS = 60;
    private static final long EXIT_TIMEOUT_MS = 8000;

    private static final int MENU_SETTINGS = 1;
    private static final int MENU_LOG = 2;
    private static final int MENU_LOG_SHOW = 21;
    private static final int MENU_LOG_SHARE = 22;
    private static final int MENU_LOG_SAVE = 23;
    private static final int MENU_LOG_DELETE = 24;
    private static final int MENU_RESET = 3;
    private static final int MENU_EXIT = 4;

    /** Ends the process after "Exit" so that the next start is a real restart. Tests switch this off. */
    static boolean killProcessOnExit = true;

    private AppState state;
    private RadioGroup modeGroup;
    private LinearLayout inputList, timeRow;
    private TextView emptyHint, inputCount, outputPath, status, current, percent, log, titleHint, btnClear;
    private TextView timeElapsed, timeRemaining;
    private CheckBox chkSub, chkOverwrite, chkStructure, chkTitle;
    private ProgressBar progress;
    private Button btnStart, btnFiles, btnFolder, btnOutput, btnReset, btnExit;
    private ImageButton btnMenu;
    private boolean jobRunning, exitPending, exiting, redirected;
    private AppState.Progress last = new AppState.Progress();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            renderTimes(last);
            if (last.running) handler.postDelayed(this, 1000);
        }
    };
    private final Runnable forceExit = this::finishExit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Lang.needsFirstRunPicker(this)) {
            redirected = true;
            openLanguagePicker();
            return;
        }
        setContentView(R.layout.activity_main);
        state = AppState.get();
        state.load(this);
        bindViews();
        applyInsets(findViewById(R.id.root), findViewById(R.id.header), findViewById(R.id.bottomBar), 18);
        restoreUi();
        handleShareIntent(getIntent());
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        DebugLog.i(TAG, "Main screen created (language " + Lang.current(this) + ", job running "
                + ConversionService.isRunning() + ")");
    }

    /** GitHub edition, first start: ask for the language first. Shared files are passed on. */
    private void openLanguagePicker() {
        Intent picker = new Intent(this, LanguageActivity.class);
        Intent original = getIntent();
        if (original != null && (Intent.ACTION_SEND.equals(original.getAction())
                || Intent.ACTION_SEND_MULTIPLE.equals(original.getAction()))) {
            picker.putExtra(LanguageActivity.EXTRA_FORWARD, original);
            if (original.getClipData() != null) {
                picker.setClipData(original.getClipData());
                picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
        }
        DebugLog.i(TAG, "First start: showing language selection");
        startActivity(picker);
        finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!redirected) handleShareIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (redirected) return;
        state.addListener(this);
    }

    @Override
    protected void onStop() {
        if (!redirected) {
            state.removeListener(this);
            state.save(this);
            handler.removeCallbacks(ticker);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void bindViews() {
        modeGroup = findViewById(R.id.modeGroup);
        inputList = findViewById(R.id.inputList);
        emptyHint = findViewById(R.id.emptyHint);
        inputCount = findViewById(R.id.inputCount);
        outputPath = findViewById(R.id.outputPath);
        status = findViewById(R.id.status);
        current = findViewById(R.id.current);
        percent = findViewById(R.id.percent);
        log = findViewById(R.id.log);
        titleHint = findViewById(R.id.titleHint);
        btnClear = findViewById(R.id.btnClear);
        timeRow = findViewById(R.id.timeRow);
        timeElapsed = findViewById(R.id.timeElapsed);
        timeRemaining = findViewById(R.id.timeRemaining);
        chkSub = findViewById(R.id.chkSub);
        chkOverwrite = findViewById(R.id.chkOverwrite);
        chkStructure = findViewById(R.id.chkStructure);
        chkTitle = findViewById(R.id.chkTitle);
        progress = findViewById(R.id.progress);
        btnStart = findViewById(R.id.btnStart);
        btnFiles = findViewById(R.id.btnFiles);
        btnFolder = findViewById(R.id.btnFolder);
        btnOutput = findViewById(R.id.btnOutput);
        btnReset = findViewById(R.id.btnReset);
        btnExit = findViewById(R.id.btnExit);
        btnMenu = findViewById(R.id.btnMenu);

        modeGroup.setOnCheckedChangeListener((g, id) -> {
            state.mode = id == R.id.modeSdocx ? AppState.MODE_SDOCX_TO_TXT : AppState.MODE_TXT_TO_SDOCX;
            updateModeUi();
        });
        chkSub.setOnCheckedChangeListener((b, v) -> { state.includeSubfolders = v; renderInputs(); });
        chkOverwrite.setOnCheckedChangeListener((b, v) -> state.overwrite = v);
        chkStructure.setOnCheckedChangeListener((b, v) -> state.keepStructure = v);
        chkTitle.setOnCheckedChangeListener((b, v) -> state.includeTitle = v);

        btnFiles.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, REQ_FILES);
        });
        btnFolder.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER));
        btnOutput.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_OUTPUT);
        });
        btnClear.setOnClickListener(v -> {
            state.inputs.clear();
            state.releaseUnusedGrants(this);
            DebugLog.i(TAG, "Input list cleared");
            renderInputs();
        });
        btnStart.setOnClickListener(v -> onStartClicked());
        btnReset.setOnClickListener(v -> confirmReset());
        btnExit.setOnClickListener(v -> confirmExit());
        btnMenu.setOnClickListener(this::showMenu);
    }

    private void restoreUi() {
        modeGroup.check(state.mode == AppState.MODE_SDOCX_TO_TXT ? R.id.modeSdocx : R.id.modeTxt);
        chkSub.setChecked(state.includeSubfolders);
        chkOverwrite.setChecked(state.overwrite);
        chkStructure.setChecked(state.keepStructure);
        chkTitle.setChecked(state.includeTitle);
        updateModeUi();
        renderOutput();
        renderInputs();
    }

    private void updateModeUi() {
        boolean toTxt = state.mode == AppState.MODE_SDOCX_TO_TXT;
        chkTitle.setVisibility(toTxt ? View.VISIBLE : View.GONE);
        titleHint.setVisibility(toTxt ? View.GONE : View.VISIBLE);
        renderInputs();
    }

    private void renderOutput() {
        if (state.outputTree == null) {
            outputPath.setText(R.string.no_output);
            outputPath.setTextColor(getColor(R.color.muted));
        } else {
            outputPath.setText(Saf.describeTree(this, state.outputTree));
            outputPath.setTextColor(getColor(R.color.on_surface));
        }
    }

    private void renderInputs() {
        inputList.removeAllViews();
        List<AppState.InputItem> items = state.inputs;
        emptyHint.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        btnClear.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        int files = 0, folders = 0;
        for (AppState.InputItem it : items) if (it.folder) folders++; else files++;
        List<String> parts = new ArrayList<>();
        if (files > 0) parts.add(getString(R.string.count_files, files));
        if (folders > 0) parts.add(getString(R.string.count_folders, folders));
        inputCount.setText(TextUtils.join(" · ", parts));

        String ext = state.mode == AppState.MODE_TXT_TO_SDOCX ? "*.txt" : "*.sdocx";
        for (int i = 0; i < items.size() && i < MAX_ROWS; i++) inputList.addView(row(items.get(i), ext));
        if (items.size() > MAX_ROWS) {
            TextView more = new TextView(this);
            more.setText(getString(R.string.more_items, items.size() - MAX_ROWS));
            more.setTextColor(getColor(R.color.muted));
            more.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
            inputList.addView(more);
        }
    }

    private View row(AppState.InputItem it, String ext) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.row_bg);
        row.setPaddingRelative(dp(12), dp(8), dp(4), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        row.setLayoutParams(lp);

        ImageView icon = new ImageView(this);
        icon.setImageResource(it.folder ? R.drawable.ic_folder : R.drawable.ic_file);
        row.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(10));
        TextView name = new TextView(this);
        name.setText(it.name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        name.setTextColor(getColor(R.color.on_surface));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        texts.addView(name);
        if (it.folder) {
            TextView sub = new TextView(this);
            sub.setText(getString(state.includeSubfolders ? R.string.folder_hint_sub : R.string.folder_hint, ext));
            sub.setTextColor(getColor(R.color.muted));
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            texts.addView(sub);
        }
        row.addView(texts, tlp);

        ImageView remove = new ImageView(this);
        remove.setImageResource(R.drawable.ic_close);
        remove.setPadding(dp(10), dp(10), dp(10), dp(10));
        remove.setBackgroundResource(android.R.drawable.list_selector_background);
        remove.setContentDescription(getString(R.string.remove));
        remove.setOnClickListener(v -> {
            if (jobRunning) return;
            state.inputs.remove(it);
            state.releaseUnusedGrants(this);
            renderInputs();
        });
        row.addView(remove, new LinearLayout.LayoutParams(dp(42), dp(42)));
        return row;
    }

    // ---------------------------------------------------------------- menu

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(Menu.NONE, MENU_SETTINGS, 0, R.string.menu_settings);
        SubMenu logMenu = m.addSubMenu(Menu.NONE, MENU_LOG, 1, R.string.menu_log);
        logMenu.add(Menu.NONE, MENU_LOG_SHOW, 0, R.string.log_show);
        logMenu.add(Menu.NONE, MENU_LOG_SHARE, 1, R.string.log_share);
        logMenu.add(Menu.NONE, MENU_LOG_SAVE, 2, R.string.log_save);
        logMenu.add(Menu.NONE, MENU_LOG_DELETE, 3, R.string.log_delete);
        m.add(Menu.NONE, MENU_RESET, 2, R.string.reset).setEnabled(!jobRunning && !exitPending);
        m.add(Menu.NONE, MENU_EXIT, 3, R.string.exit);
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case MENU_SETTINGS: startActivity(new Intent(this, SettingsActivity.class)); return true;
                case MENU_LOG_SHOW: LogActions.show(this); return true;
                case MENU_LOG_SHARE: LogActions.share(this); return true;
                case MENU_LOG_SAVE: LogActions.startSave(this, REQ_SAVE_LOG); return true;
                case MENU_LOG_DELETE: LogActions.confirmDelete(this, null); return true;
                case MENU_RESET: confirmReset(); return true;
                case MENU_EXIT: confirmExit(); return true;
                default: return false;
            }
        });
        pm.show();
    }

    // ---------------------------------------------------------------- reset / exit

    private void confirmReset() {
        if (jobRunning || exitPending) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.reset_title)
                .setMessage(R.string.reset_msg)
                .setPositiveButton(R.string.reset, (d, w) -> doReset())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    void doReset() {
        state.resetAll(this);
        restoreUi();
        onProgress(state.snapshot());
        toast(R.string.reset_done);
        DebugLog.i(TAG, "All inputs and options reset");
    }

    private void confirmExit() {
        if (exitPending) return;
        if (jobRunning) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.channel_progress)
                    .setMessage(R.string.exit_running_msg)
                    .setPositiveButton(R.string.exit, (d, w) -> beginExit())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        } else {
            beginExit();
        }
    }

    private void beginExit() {
        DebugLog.i(TAG, "Exit requested (conversion running: " + jobRunning + ")");
        if (jobRunning) {
            exitPending = true;
            ConversionService.requestCancel(this);
            onProgress(last);
            handler.postDelayed(forceExit, EXIT_TIMEOUT_MS);
        } else {
            finishExit();
        }
    }

    private void finishExit() {
        if (exiting) return;
        exiting = true;
        handler.removeCallbacks(forceExit);
        state.save(this);
        stopService(new Intent(this, ConversionService.class));
        DebugLog.i(TAG, "App closed with the Exit button");
        DebugLog.flush();
        finishAndRemoveTask();
        if (killProcessOnExit) {
            handler.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 300);
        }
    }

    // ---------------------------------------------------------------- picking

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_FILES) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            addFiles(uris);
        } else if (requestCode == REQ_FOLDER) {
            Uri tree = data.getData();
            if (tree == null) return;
            try {
                getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException e) {
                DebugLog.w(TAG, "Folder access could not be kept: " + e.getMessage());
            }
            for (AppState.InputItem it : state.inputs) if (it.uri.equals(tree)) return;
            state.inputs.add(new AppState.InputItem(tree, true, Saf.treeName(this, tree)));
            DebugLog.i(TAG, "Input folder added: " + Saf.describeTree(this, tree));
            renderInputs();
        } else if (requestCode == REQ_OUTPUT) {
            Uri tree = data.getData();
            if (tree == null) return;
            try {
                getContentResolver().takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException e) {
                DebugLog.w(TAG, "Output folder access could not be kept: " + e.getMessage());
            }
            state.outputTree = tree;
            state.releaseUnusedGrants(this);
            state.save(this);
            DebugLog.i(TAG, "Output folder set: " + Saf.describeTree(this, tree));
            renderOutput();
        } else if (requestCode == REQ_SAVE_LOG) {
            LogActions.finishSave(this, data.getData());
        }
    }

    private void addFiles(List<Uri> uris) {
        int txt = 0, sdocx = 0, added = 0;
        for (Uri u : uris) {
            if (u == null) continue;
            boolean dup = false;
            for (AppState.InputItem it : state.inputs) if (it.uri.equals(u)) { dup = true; break; }
            if (dup) continue;
            String name = Saf.displayName(this, u);
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".sdocx")) sdocx++; else if (lower.endsWith(".txt")) txt++;
            state.inputs.add(new AppState.InputItem(u, false, name));
            added++;
        }
        DebugLog.i(TAG, "Files added: " + added + " (txt " + txt + ", sdocx " + sdocx + ")");
        // Pick the direction automatically when the selection is unambiguous.
        if (added > 0 && sdocx > 0 && txt == 0) modeGroup.check(R.id.modeSdocx);
        else if (added > 0 && txt > 0 && sdocx == 0) modeGroup.check(R.id.modeTxt);
        renderInputs();
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        if (!uris.isEmpty()) {
            DebugLog.i(TAG, "Received " + uris.size() + " shared file(s)");
            addFiles(uris);
            intent.setAction(Intent.ACTION_MAIN);
        }
    }

    // ---------------------------------------------------------------- start / progress

    private void onStartClicked() {
        if (jobRunning) {
            DebugLog.i(TAG, "Cancel pressed");
            ConversionService.requestCancel(this);
            btnStart.setEnabled(false);
            btnStart.setText(R.string.cancelling);
            return;
        }
        if (state.inputs.isEmpty()) {
            toast(R.string.toast_need_input);
            return;
        }
        if (state.outputTree == null) {
            toast(R.string.toast_need_output);
            return;
        }
        state.save(this);
        log.setVisibility(View.GONE);
        DebugLog.i(TAG, "Start pressed");
        try {
            ConversionService.start(this);
        } catch (RuntimeException e) {
            DebugLog.e(TAG, "Service could not be started", e);
            toast(getString(R.string.err_background_blocked));
        }
    }

    @Override
    public void onProgress(AppState.Progress p) {
        last = p;
        jobRunning = p.running;
        if (exitPending && !p.running) {
            finishExit();
            return;
        }
        boolean editable = !p.running && !exitPending;
        btnFiles.setEnabled(editable);
        btnFolder.setEnabled(editable);
        btnOutput.setEnabled(editable);
        btnClear.setEnabled(editable);
        btnReset.setEnabled(editable);
        btnExit.setEnabled(!exitPending);
        chkSub.setEnabled(editable);
        chkOverwrite.setEnabled(editable);
        chkStructure.setEnabled(editable);
        chkTitle.setEnabled(editable);
        for (int i = 0; i < modeGroup.getChildCount(); i++) modeGroup.getChildAt(i).setEnabled(editable);

        if (exitPending) {
            btnStart.setEnabled(false);
            btnStart.setText(R.string.exiting);
            btnStart.setBackgroundResource(R.drawable.btn_danger);
        } else if (p.running) {
            btnStart.setEnabled(true);
            btnStart.setText(R.string.cancel);
            btnStart.setBackgroundResource(R.drawable.btn_danger);
        } else {
            btnStart.setEnabled(true);
            btnStart.setText(R.string.start);
            btnStart.setBackgroundResource(R.drawable.btn_primary);
        }

        int permille = p.total > 0 ? (int) (1000L * p.done / p.total) : (p.finished ? 1000 : 0);
        progress.setIndeterminate(p.running && p.scanning);
        if (!(p.running && p.scanning)) progress.setProgress(permille);
        percent.setText(String.format(uiLocale(), "%d %%", permille / 10));

        if (p.running && p.scanning) {
            status.setText(R.string.status_scanning);
            status.setTextColor(getColor(R.color.on_surface));
        } else if (p.running) {
            status.setText(getString(R.string.status_running, p.done, p.total));
            status.setTextColor(getColor(R.color.on_surface));
        } else if (p.finished) {
            String s;
            if (p.total == 0) s = getString(R.string.status_none_found);
            else if (p.timedOut) s = getString(R.string.status_timeout, p.ok, p.failed);
            else if (p.cancelled) s = getString(R.string.status_cancelled, p.ok, p.failed);
            else s = getString(R.string.status_done, p.ok, p.failed);
            status.setText(s);
            boolean bad = p.failed > 0 || p.total == 0 || p.timedOut || !p.errors.isEmpty();
            status.setTextColor(getColor(bad ? R.color.error : R.color.success));
        } else {
            status.setText(R.string.idle);
            status.setTextColor(getColor(R.color.on_surface));
        }
        current.setText(p.current);
        current.setVisibility(p.current.isEmpty() ? View.GONE : View.VISIBLE);

        renderTimes(p);
        handler.removeCallbacks(ticker);
        if (p.running) handler.postDelayed(ticker, 1000);

        if (!p.errors.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            int shown = Math.min(p.errors.size(), 100);
            for (int i = 0; i < shown; i++) {
                if (i > 0) sb.append('\n');
                sb.append("• ").append(p.errors.get(i));
            }
            if (p.errors.size() > shown) sb.append('\n').append(getString(R.string.errors_more, p.errors.size() - shown));
            log.setText(sb);
            log.setVisibility(View.VISIBLE);
        } else {
            log.setVisibility(View.GONE);
        }
    }

    /** Elapsed time and estimated remaining time (while running) or total duration (afterwards). */
    private void renderTimes(AppState.Progress p) {
        if (p.startedAt <= 0) {
            timeRow.setVisibility(View.GONE);
            return;
        }
        timeRow.setVisibility(View.VISIBLE);
        long now = SystemClock.elapsedRealtime();
        if (p.running) {
            timeElapsed.setText(getString(R.string.time_elapsed, Durations.format(now - p.startedAt)));
            long remaining = p.scanning || p.processingStartedAt <= 0 ? -1
                    : Durations.remaining(now - p.processingStartedAt, p.done, p.total);
            timeRemaining.setText(remaining < 0 ? getString(R.string.time_remaining_calc)
                    : getString(R.string.time_remaining, Durations.format(remaining)));
            timeRemaining.setVisibility(View.VISIBLE);
        } else {
            long end = p.endedAt > 0 ? p.endedAt : now;
            timeElapsed.setText(getString(R.string.time_total, Durations.format(end - p.startedAt)));
            timeRemaining.setVisibility(View.GONE);
        }
    }
}
