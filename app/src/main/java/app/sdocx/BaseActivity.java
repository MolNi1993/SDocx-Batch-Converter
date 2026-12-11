package app.sdocx;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Toast;

import java.util.Locale;

/** Common base: applies the chosen UI language and handles the system bars (edge-to-edge). */
public abstract class BaseActivity extends Activity {

    private String languageAtCreate;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Lang.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        languageAtCreate = Lang.current(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The language was changed in another screen: rebuild this one in the new language.
        if (languageAtCreate != null && !languageAtCreate.equals(Lang.current(this))) recreate();
    }

    protected Locale uiLocale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    protected int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    protected void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_LONG).show();
    }

    protected void toast(CharSequence text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    /** Pads header and bottom bar so that nothing hides behind the status bar, cut-out or navigation bar. */
    protected void applyInsets(View root, View header, View bottom, int extraTopDp) {
        final int headerTop = header == null ? 0 : header.getPaddingTop();
        final int bottomPad = bottom == null ? 0 : bottom.getPaddingBottom();
        final int extraTop = dp(extraTopDp);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bot, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = i.top; bot = i.bottom; left = i.left; right = i.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bot = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            if (header != null) {
                header.setPadding(header.getPaddingLeft(), headerTop + top + extraTop,
                        header.getPaddingRight(), header.getPaddingBottom());
            }
            if (bottom != null) {
                bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(),
                        bottom.getPaddingRight(), bottomPad + bot);
            }
            v.setPadding(left, 0, right, 0);
            return insets;
        });
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }
}
