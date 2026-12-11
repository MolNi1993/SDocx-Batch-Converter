package app.sdocx;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.LocaleList;

import java.util.Locale;

/** Language of the user interface. The app keeps its own setting instead of following the system language. */
public final class Lang {

    /** The 11 selectable languages, in the order shown in the settings. */
    public static final String[] CODES = {"de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"};
    private static final String[] NATIVE_NAMES = {"Deutsch", "English", "中文（普通话）", "हिन्दी", "Español",
            "Français", "العربية", "বাংলা", "Português", "Русский", "اردو"};

    private static final String PREFS = "ui";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_CHOSEN = "language_chosen";

    private Lang() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Code of the current UI language (default depends on the edition). */
    public static String current(Context c) {
        String code = prefs(c).getString(KEY_LANGUAGE, null);
        return code != null && indexOf(code) >= 0 ? code : BuildConfig.DEFAULT_LANGUAGE;
    }

    public static void set(Context c, String code) {
        if (indexOf(code) < 0) return;
        prefs(c).edit().putString(KEY_LANGUAGE, code).commit();
    }

    /** True only in the GitHub edition until the user has confirmed a language on the first start. */
    public static boolean needsFirstRunPicker(Context c) {
        return BuildConfig.FIRST_RUN_LANGUAGE_PICKER && !prefs(c).getBoolean(KEY_CHOSEN, false);
    }

    public static void markChosen(Context c) {
        prefs(c).edit().putBoolean(KEY_CHOSEN, true).commit();
    }

    public static int indexOf(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return -1;
    }

    public static Locale locale(String code) {
        return Locale.forLanguageTag("zh".equals(code) ? "zh-CN" : code);
    }

    /** Wraps a context so that its resources use the chosen UI language (and its writing direction). */
    public static Context wrap(Context base) {
        Locale locale = locale(current(base));
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocales(new LocaleList(locale));
        conf.setLayoutDirection(locale);
        return base.createConfigurationContext(conf);
    }

    public static String nativeName(int index) {
        return NATIVE_NAMES[index];
    }

    /** Native name plus, if different, the name in the current UI language, e.g. "Français – Französisch". */
    public static String label(int index, Locale ui) {
        String nativeName = NATIVE_NAMES[index];
        String shown = locale(CODES[index]).getDisplayLanguage(ui);
        if (shown == null || shown.isEmpty()) return nativeName;
        shown = shown.substring(0, 1).toUpperCase(ui) + shown.substring(1);
        return nativeName.startsWith(shown) ? nativeName : nativeName + " – " + shown;
    }
}
