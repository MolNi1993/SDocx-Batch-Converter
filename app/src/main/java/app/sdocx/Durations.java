package app.sdocx;

import java.util.Locale;

/** Time formatting and the remaining-time estimate shown in the progress area. */
public final class Durations {
    private Durations() {}

    /** Formats milliseconds as "m:ss" or, from one hour on, "h:mm:ss". */
    public static String format(long ms) {
        if (ms < 0) ms = 0;
        long s = (ms + 500) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /**
     * Estimated remaining time from the average time per finished file.
     *
     * @return milliseconds, 0 when everything is done, or -1 while no estimate is possible yet
     */
    public static long remaining(long processingMs, int done, int total) {
        if (total <= 0 || done <= 0 || processingMs < 0) return -1;
        if (done >= total) return 0;
        return processingMs * (total - done) / done;
    }
}
