package app.sdocx;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Rules of the debug log: 24 h after installation, then the first minutes after each start. */
public class DebugLogPolicyTest {

    private static final long HOUR = 3_600_000L;
    private static final long INSTALL = 1_000_000_000_000L;

    private static DebugLog.Reason r(long now, long sinceStart, int minutes, boolean permanent, boolean manual) {
        return DebugLog.reason(now, INSTALL, sinceStart, minutes, permanent, manual);
    }

    @Test
    public void activeDuringFirst24HoursAfterInstallation() {
        assertEquals(DebugLog.Reason.INSTALL, r(INSTALL + 10, 999 * HOUR, 1, false, false));
        assertEquals(DebugLog.Reason.INSTALL, r(INSTALL + 24 * HOUR - 1, 5 * HOUR, 1, false, false));
    }

    @Test
    public void afterwardsOnlyInTheFirstMinuteAfterStart() {
        long later = INSTALL + 25 * HOUR;
        assertEquals(DebugLog.Reason.WINDOW, r(later, 0, 1, false, false));
        assertEquals(DebugLog.Reason.WINDOW, r(later, 59_999, 1, false, false));
        assertEquals(DebugLog.Reason.INACTIVE, r(later, 60_000, 1, false, false));
    }

    @Test
    public void adjustableMinutes() {
        long later = INSTALL + 48 * HOUR;
        assertEquals(DebugLog.Reason.WINDOW, r(later, 9 * 60_000, 10, false, false));
        assertEquals(DebugLog.Reason.INACTIVE, r(later, 10 * 60_000, 10, false, false));
    }

    @Test
    public void permanentAndManualAlwaysWin() {
        long later = INSTALL + 72 * HOUR;
        assertEquals(DebugLog.Reason.PERMANENT, r(later, 5 * HOUR, 1, true, false));
        assertEquals(DebugLog.Reason.MANUAL, r(later, 5 * HOUR, 1, false, true));
        assertEquals(DebugLog.Reason.MANUAL, r(later, 5 * HOUR, 1, true, true));
    }

    @Test
    public void clockSetBackBeforeInstallationIsNotTheInstallWindow() {
        assertEquals(DebugLog.Reason.INACTIVE, r(INSTALL - HOUR, 2 * 60_000, 1, false, false));
    }
}
