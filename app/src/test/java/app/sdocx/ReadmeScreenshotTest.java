package app.sdocx;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;

import org.junit.Assume;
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

/**
 * Creates the images of the README (GitHub edition): app icon and three screenshots per README language,
 * all of the same size. Output: app/build/readme-screens.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xhdpi")
public class ReadmeScreenshotTest {

    private static final String[] LANGS = {"en", "fr", "de", "ru", "zh", "hi"};
    private static final String[][] SAMPLES = {
            {"Notes", "Shopping list.txt", "Ideas.txt"},
            {"Notes", "Liste de courses.txt", "Idées.txt"},
            {"Notizen", "Einkaufsliste.txt", "Ideen.txt"},
            {"Заметки", "Список покупок.txt", "Идеи.txt"},
            {"笔记", "购物清单.txt", "想法.txt"},
            {"नोट्स", "खरीदारी सूची.txt", "विचार.txt"},
    };
    private static final File OUT = new File("build/readme-screens");

    private Application app;

    @Before
    public void setUp() {
        Assume.assumeTrue(BuildConfig.FIRST_RUN_LANGUAGE_PICKER); // GitHub edition only
        app = RuntimeEnvironment.getApplication();
        MainActivity.killProcessOnExit = false;
        ShadowLooper.idleMainLooper(5, TimeUnit.MINUTES);
    }

    private void prepare(int langIndex) {
        Lang.set(app, LANGS[langIndex]);
        Lang.markChosen(app);
        AppState s = AppState.get();
        s.load(app); // load saved settings once, so they cannot overwrite the sample data later
        s.resetAll(app);
        String[] names = SAMPLES[langIndex];
        s.inputs.add(new AppState.InputItem(
                Uri.parse("content://com.android.externalstorage.documents/tree/primary%3A" + Uri.encode(names[0])),
                true, names[0]));
        s.inputs.add(new AppState.InputItem(Uri.parse("content://media/doc/1"), false, names[1]));
        s.inputs.add(new AppState.InputItem(Uri.parse("content://media/doc/2"), false, names[2]));
        s.outputTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FSamsung%20Notes");
    }

    private static void save(Activity a, String lang, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        File dir = new File(OUT, lang);
        dir.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
    }

    @Test
    public void screenshots() throws Exception {
        for (int i = 0; i < LANGS.length; i++) {
            String lang = LANGS[i];

            prepare(i);
            MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
            save(main, lang, "1-main");

            final long now = SystemClock.elapsedRealtime();
            final String current = SAMPLES[i][0] + "/" + SAMPLES[i][1];
            AppState.get().update(p -> {
                p.running = true; p.startedAt = now - 95_000; p.processingStartedAt = now - 90_000;
                p.total = 24; p.done = 9; p.ok = 9; p.current = current;
            });
            ShadowLooper.idleMainLooper();
            main.findViewById(R.id.scroll).scrollTo(0, 10_000);
            save(main, lang, "2-progress");
            AppState.get().resetProgress();

            SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class).setup().get();
            settings.findViewById(R.id.langHeader).performClick();
            save(settings, lang, "3-settings");
        }
        AppState.get().resetAll(app);
    }

    /** App icon as a 384 × 384 px rounded square with transparent corners. */
    @Test
    public void icon() throws Exception {
        final int size = 384;
        final int layer = size * 108 / 72; // adaptive icon layers are 108 dp, 72 dp of them are visible
        final int offset = (size - layer) / 2;
        Bitmap layers = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas lc = new Canvas(layers);
        Context c = app;
        for (int res : new int[]{R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground}) {
            Drawable d = c.getDrawable(res);
            d.setBounds(offset, offset, offset + layer, offset + layer);
            d.draw(lc);
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawRoundRect(new RectF(0, 0, size, size), size * 0.225f, size * 0.225f, paint);
        OUT.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(OUT, "icon.png"))) {
            out.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
    }
}
