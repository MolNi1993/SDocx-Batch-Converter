package app.sdocx;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

/** Renders the main screens to PNG files in app/build/screens for a visual check. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xhdpi")
public class ScreenshotTest {

    private Application app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        MainActivity.killProcessOnExit = false;
        app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().clear().commit();
        AppState.get().resetAll(app);
        ShadowLooper.idleMainLooper(5, TimeUnit.MINUTES);
    }

    private void lang(String code) {
        Lang.set(app, code);
        Lang.markChosen(app);
    }

    private static void save(Activity a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        int w = root.getWidth(), h = root.getHeight();
        if (w == 0 || h == 0) {
            w = a.getResources().getDisplayMetrics().widthPixels;
            h = a.getResources().getDisplayMetrics().heightPixels;
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(dir, BuildConfig.FLAVOR + "-" + name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
    }

    @Test
    public void mainScreens() throws Exception {
        for (String code : new String[]{"de", "en", "ar", "zh"}) {
            lang(code);
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
            save(a, "main-" + code);
        }
    }

    @Test
    public void runningConversion() throws Exception {
        lang("de");
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        final long now = SystemClock.elapsedRealtime();
        AppState.get().update(p -> {
            p.running = true; p.startedAt = now - 65_000; p.processingStartedAt = now - 60_000;
            p.total = 10; p.done = 2; p.ok = 2; p.current = "Notizen/Einkauf.txt";
        });
        ShadowLooper.idleMainLooper();
        a.findViewById(R.id.scroll).scrollTo(0, 10_000);
        save(a, "progress-de");
    }

    @Test
    public void settingsScreen() throws Exception {
        lang("de");
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        save(a, "settings-de-closed");
        a.findViewById(R.id.langHeader).performClick();
        save(a, "settings-de-open");
    }

    @Test
    public void languagePicker() throws Exception {
        app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().clear().commit();
        LanguageActivity a = Robolectric.buildActivity(LanguageActivity.class).setup().get();
        save(a, "language-picker");
    }
}
