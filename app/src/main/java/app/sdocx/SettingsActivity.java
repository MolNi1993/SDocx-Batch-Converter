package app.sdocx;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;

/** Settings: UI language (list collapsed by default), debug log options and log actions, version info. */
public class SettingsActivity extends BaseActivity {

    private static final String TAG = "Settings";
    private static final String STATE_LANG_OPEN = "lang_open";
    private static final int REQ_SAVE_LOG = 20;

    private RadioGroup langGroup;
    private ImageView langChevron;
    private TextView debugStatus, debugSize;
    private Switch swManual;
    private CheckBox chkPermanent;
    private EditText editMinutes;
    private boolean binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable statusTicker = new Runnable() {
        @Override
        public void run() {
            renderDebugStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        applyInsets(findViewById(R.id.root), findViewById(R.id.header), findViewById(R.id.scrollContent), 6);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        // ---- language
        langGroup = findViewById(R.id.langGroup);
        langChevron = findViewById(R.id.langChevron);
        TextView langCurrent = findViewById(R.id.langCurrent);
        String currentCode = Lang.current(this);
        int currentIndex = Math.max(0, Lang.indexOf(currentCode));
        langCurrent.setText(Lang.nativeName(currentIndex));
        for (int i = 0; i < Lang.CODES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(Lang.label(i, uiLocale()));
            rb.setTag(Lang.CODES[i]);
            rb.setTextDirection(View.TEXT_DIRECTION_LOCALE); // keeps "العربية – Arabisch" in order
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            rb.setTextColor(getColor(R.color.on_surface));
            rb.setButtonTintList(getColorStateList(R.color.primary));
            rb.setMinHeight(dp(44));
            langGroup.addView(rb);
            if (i == currentIndex) rb.setChecked(true);
        }
        langGroup.setOnCheckedChangeListener((group, id) -> {
            RadioButton rb = group.findViewById(id);
            if (rb == null) return;
            String code = (String) rb.getTag();
            if (code.equals(Lang.current(this))) return;
            DebugLog.i(TAG, "UI language changed to " + code);
            Lang.set(this, code);
            recreate();
        });
        boolean open = savedInstanceState != null && savedInstanceState.getBoolean(STATE_LANG_OPEN, false);
        setLanguageListOpen(open);
        findViewById(R.id.langHeader).setOnClickListener(v -> setLanguageListOpen(langGroup.getVisibility() != View.VISIBLE));

        // ---- debug log
        debugStatus = findViewById(R.id.debugStatus);
        debugSize = findViewById(R.id.debugSize);
        swManual = findViewById(R.id.swManual);
        chkPermanent = findViewById(R.id.chkPermanent);
        editMinutes = findViewById(R.id.editMinutes);
        binding = true;
        swManual.setChecked(DebugLog.manual());
        chkPermanent.setChecked(DebugLog.permanent());
        editMinutes.setText(String.valueOf(DebugLog.minutes()));
        editMinutes.setEnabled(!DebugLog.permanent());
        binding = false;
        swManual.setOnCheckedChangeListener((b, on) -> {
            if (binding) return;
            DebugLog.setManual(on);
            renderDebugStatus();
        });
        chkPermanent.setOnCheckedChangeListener((b, on) -> {
            if (binding) return;
            DebugLog.setPermanent(on);
            editMinutes.setEnabled(!on);
            renderDebugStatus();
        });
        editMinutes.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override
            public void afterTextChanged(Editable s) {
                if (binding) return;
                try {
                    int m = Integer.parseInt(s.toString().trim());
                    if (m >= 1) DebugLog.setMinutes(m);
                } catch (NumberFormatException ignored) {
                    // incomplete input
                }
                renderDebugStatus();
            }
        });
        findViewById(R.id.btnLogShow).setOnClickListener(v -> LogActions.show(this));
        findViewById(R.id.btnLogShare).setOnClickListener(v -> LogActions.share(this));
        findViewById(R.id.btnLogSave).setOnClickListener(v -> LogActions.startSave(this, REQ_SAVE_LOG));
        findViewById(R.id.btnLogDelete).setOnClickListener(v -> LogActions.confirmDelete(this, this::renderDebugStatus));

        // ---- about
        TextView version = findViewById(R.id.aboutVersion);
        version.setText(getString(R.string.about_version, BuildConfig.VERSION_NAME));
    }

    private void setLanguageListOpen(boolean open) {
        langGroup.setVisibility(open ? View.VISIBLE : View.GONE);
        langChevron.setRotation(open ? 180f : 0f);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_LANG_OPEN, langGroup != null && langGroup.getVisibility() == View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(statusTicker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(statusTicker);
        super.onPause();
    }

    private void renderDebugStatus() {
        String text;
        switch (DebugLog.reason()) {
            case MANUAL:
                text = getString(R.string.debug_status_manual);
                break;
            case PERMANENT:
                text = getString(R.string.debug_status_permanent);
                break;
            case INSTALL:
                String until = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, uiLocale())
                        .format(new Date(DebugLog.installWindowEnd()));
                text = getString(R.string.debug_status_install, until);
                break;
            case WINDOW:
                text = getString(R.string.debug_status_window, Durations.format(DebugLog.windowRemainingMs()));
                break;
            default:
                text = getString(R.string.debug_status_inactive, getString(R.string.minutes_short, DebugLog.minutes()));
        }
        debugStatus.setText(text);
        debugStatus.setTextColor(getColor(DebugLog.isActive() ? R.color.success : R.color.muted));
        debugSize.setText(getString(R.string.debug_size, Formatter.formatShortFileSize(this, DebugLog.sizeBytes())));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SAVE_LOG && resultCode == RESULT_OK && data != null) {
            LogActions.finishSave(this, data.getData());
        }
    }
}
