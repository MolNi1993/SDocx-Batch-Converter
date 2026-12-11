package app.sdocx;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class UiTest {

    private Application app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        MainActivity.killProcessOnExit = false;
        app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().clear().commit();
        AppState.get().resetAll(app);
        ShadowLooper.idleMainLooper(5, TimeUnit.MINUTES); // so that elapsedRealtime() is well above zero
    }

    private void useLanguage(String code) {
        Lang.set(app, code);
        Lang.markChosen(app);
    }

    private ActivityController<MainActivity> launchMain() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return c;
    }

    @Test
    public void mainScreenWorksInAllElevenLanguages() {
        for (String code : Lang.CODES) {
            useLanguage(code);
            ActivityController<MainActivity> c = launchMain();
            MainActivity a = c.get();
            assertEquals(code, a.getResources().getConfiguration().getLocales().get(0).getLanguage());
            Button start = a.findViewById(R.id.btnStart);
            assertEquals(a.getString(R.string.start), start.getText().toString());
            assertEquals(View.VISIBLE, a.findViewById(R.id.btnReset).getVisibility());
            assertEquals(View.VISIBLE, a.findViewById(R.id.btnExit).getVisibility());
            boolean rtl = code.equals("ar") || code.equals("ur");
            assertEquals(code, rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR,
                    a.getResources().getConfiguration().getLayoutDirection());
            c.pause().stop().destroy();
        }
    }

    @Test
    public void textsReallyChangeWithTheLanguage() {
        useLanguage("de");
        ActivityController<MainActivity> c = launchMain();
        assertEquals("Konvertierung starten", ((Button) c.get().findViewById(R.id.btnStart)).getText().toString());
        c.pause().stop().destroy();
        useLanguage("en");
        c = launchMain();
        assertEquals("Start conversion", ((Button) c.get().findViewById(R.id.btnStart)).getText().toString());
        c.pause().stop().destroy();
        useLanguage("ar");
        c = launchMain();
        assertEquals("بدء التحويل", ((Button) c.get().findViewById(R.id.btnStart)).getText().toString());
        c.pause().stop().destroy();
    }

    @Test
    public void firstStartDependsOnEdition() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        Intent next = shadowOf(a).getNextStartedActivity();
        if (BuildConfig.FIRST_RUN_LANGUAGE_PICKER) {
            // GitHub edition: English, and the language selection comes first.
            assertEquals("en", Lang.current(app));
            assertNotNull(next);
            assertEquals(LanguageActivity.class.getName(), next.getComponent().getClassName());
            assertTrue(a.isFinishing());
        } else {
            // Private edition: German, straight into the app.
            assertEquals("de", Lang.current(app));
            // At most the notification permission request is started, never the language selection.
            assertTrue(next == null || next.getComponent() == null
                    || !LanguageActivity.class.getName().equals(next.getComponent().getClassName()));
            assertFalse(a.isFinishing());
        }
    }

    @Test
    public void languagePickerSwitchesAndContinues() {
        Assume.assumeTrue(BuildConfig.FIRST_RUN_LANGUAGE_PICKER);
        ActivityController<LanguageActivity> c = Robolectric.buildActivity(LanguageActivity.class).setup();
        LanguageActivity a = c.get();
        RadioGroup group = a.findViewById(R.id.langGroup);
        assertEquals(11, group.getChildCount());
        a.findViewById(R.id.btnContinue).performClick();
        assertFalse(Lang.needsFirstRunPicker(app));
        Intent next = shadowOf(a).getNextStartedActivity();
        assertEquals(MainActivity.class.getName(), next.getComponent().getClassName());
    }

    @Test
    public void languageListInSettingsIsCollapsedByDefault() {
        useLanguage("de");
        ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity a = c.get();
        RadioGroup group = a.findViewById(R.id.langGroup);
        assertEquals(View.GONE, group.getVisibility());
        a.findViewById(R.id.langHeader).performClick();
        assertEquals(View.VISIBLE, group.getVisibility());
        assertEquals(11, group.getChildCount());
        // choose French
        for (int i = 0; i < group.getChildCount(); i++) {
            RadioButton rb = (RadioButton) group.getChildAt(i);
            if ("fr".equals(rb.getTag())) rb.performClick();
        }
        assertEquals("fr", Lang.current(app));
    }

    @Test
    public void debugSettingsAreStored() {
        useLanguage("de");
        ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity a = c.get();
        TextView minutes = a.findViewById(R.id.editMinutes);
        minutes.setText("15");
        assertEquals(15, DebugLog.minutes());
        ((CheckBox) a.findViewById(R.id.chkPermanent)).performClick();
        assertTrue(DebugLog.permanent());
        assertFalse(minutes.isEnabled());
        ((CheckBox) a.findViewById(R.id.chkPermanent)).performClick();
        assertFalse(DebugLog.permanent());
        a.findViewById(R.id.swManual).performClick();
        assertTrue(DebugLog.manual());
        assertEquals(DebugLog.Reason.MANUAL, DebugLog.reason());
        a.findViewById(R.id.swManual).performClick();
        assertFalse(DebugLog.manual());
        DebugLog.setMinutes(DebugLog.DEFAULT_MINUTES);
    }

    @Test
    public void resetRestoresTheInitialState() {
        useLanguage("de");
        AppState s = AppState.get();
        s.inputs.add(new AppState.InputItem(Uri.parse("content://test/doc/1"), false, "a.txt"));
        s.mode = AppState.MODE_SDOCX_TO_TXT;
        s.overwrite = true;
        s.keepStructure = false;
        s.outputTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments");
        ActivityController<MainActivity> c = launchMain();
        MainActivity a = c.get();
        assertTrue(((CheckBox) a.findViewById(R.id.chkOverwrite)).isChecked());

        a.findViewById(R.id.btnReset).performClick();
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(s.inputs.isEmpty());
        assertNull(s.outputTree);
        assertEquals(AppState.MODE_TXT_TO_SDOCX, s.mode);
        assertFalse(s.overwrite);
        assertTrue(s.keepStructure);
        assertFalse(((CheckBox) a.findViewById(R.id.chkOverwrite)).isChecked());
        assertEquals(a.getString(R.string.no_output), ((TextView) a.findViewById(R.id.outputPath)).getText().toString());
    }

    @Test
    public void exitClosesTheApp() {
        useLanguage("de");
        ActivityController<MainActivity> c = launchMain();
        c.get().findViewById(R.id.btnExit).performClick();
        assertTrue(c.get().isFinishing());
    }

    @Test
    public void progressShowsPercentElapsedAndRemainingTime() {
        useLanguage("de");
        ActivityController<MainActivity> c = launchMain();
        MainActivity a = c.get();
        final long now = SystemClock.elapsedRealtime();
        AppState.get().update(p -> {
            p.running = true;
            p.startedAt = now - 65_000;
            p.processingStartedAt = now - 60_000;
            p.total = 10;
            p.done = 2;
            p.ok = 2;
        });
        ShadowLooper.idleMainLooper();
        assertEquals("20 %", ((TextView) a.findViewById(R.id.percent)).getText().toString());
        assertEquals(View.VISIBLE, a.findViewById(R.id.timeRow).getVisibility());
        assertEquals("Vergangen: 1:05", ((TextView) a.findViewById(R.id.timeElapsed)).getText().toString());
        assertEquals("Restzeit: ca. 4:00", ((TextView) a.findViewById(R.id.timeRemaining)).getText().toString());
        assertEquals("Abbrechen", ((Button) a.findViewById(R.id.btnStart)).getText().toString());
        assertFalse(a.findViewById(R.id.btnReset).isEnabled());

        AppState.get().update(p -> {
            p.running = false;
            p.finished = true;
            p.done = 10;
            p.ok = 10;
            p.endedAt = now;
        });
        ShadowLooper.idleMainLooper();
        assertEquals("100 %", ((TextView) a.findViewById(R.id.percent)).getText().toString());
        assertEquals("Dauer: 1:05", ((TextView) a.findViewById(R.id.timeElapsed)).getText().toString());
        assertEquals(View.GONE, a.findViewById(R.id.timeRemaining).getVisibility());
        assertEquals("Fertig: 10 erfolgreich, 0 Fehler", ((TextView) a.findViewById(R.id.status)).getText().toString());
        assertTrue(a.findViewById(R.id.btnReset).isEnabled());
    }

    @Test
    public void debugLogRecordsAndCanBeCleared() throws Exception {
        DebugLog.setManual(true);
        DebugLog.i("Test", "hello log");
        DebugLog.flush();
        assertTrue(DebugLog.tail(10_000, null).contains("hello log"));
        assertTrue(DebugLog.sizeBytes() > 0);
        DebugLog.clear();
        assertEquals(0, DebugLog.sizeBytes());
        DebugLog.setManual(false);
    }
}
