package app.sdocx;

import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;

/**
 * Language selection on the very first start (GitHub edition). Picking a language switches this screen
 * to it right away; "Continue" opens the app.
 */
public class LanguageActivity extends BaseActivity {

    static final String EXTRA_FORWARD = "forward";
    private static final String TAG = "Language";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_language);
        applyInsets(findViewById(R.id.root), findViewById(R.id.header), findViewById(R.id.bottomBar), 18);

        RadioGroup group = findViewById(R.id.langGroup);
        int current = Math.max(0, Lang.indexOf(Lang.current(this)));
        for (int i = 0; i < Lang.CODES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(Lang.label(i, uiLocale()));
            rb.setTag(Lang.CODES[i]);
            rb.setTextDirection(View.TEXT_DIRECTION_LOCALE); // keeps "العربية – Arabisch" in order
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            rb.setTextColor(getColor(R.color.on_surface));
            rb.setButtonTintList(getColorStateList(R.color.primary));
            rb.setMinHeight(dp(48));
            group.addView(rb);
            if (i == current) rb.setChecked(true);
        }
        group.setOnCheckedChangeListener((g, id) -> {
            RadioButton rb = g.findViewById(id);
            if (rb == null) return;
            String code = (String) rb.getTag();
            if (code.equals(Lang.current(this))) return;
            Lang.set(this, code);
            recreate();
        });

        findViewById(R.id.btnContinue).setOnClickListener(v -> {
            Lang.markChosen(this);
            DebugLog.i(TAG, "First-start language confirmed: " + Lang.current(this));
            Intent main = new Intent(this, MainActivity.class);
            Intent forward = getIntent().getParcelableExtra(EXTRA_FORWARD);
            if (forward != null) {
                main.setAction(forward.getAction());
                main.setType(forward.getType());
                if (forward.getExtras() != null) main.putExtras(forward.getExtras());
                if (getIntent().getClipData() != null) {
                    main.setClipData(getIntent().getClipData());
                    main.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
            startActivity(main);
            finish();
        });
    }
}
