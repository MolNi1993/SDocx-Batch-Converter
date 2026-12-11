package app.sdocx;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DurationsTest {

    @Test
    public void formatsMinutesAndHours() {
        assertEquals("0:00", Durations.format(0));
        assertEquals("0:00", Durations.format(-5000));
        assertEquals("0:01", Durations.format(1499));
        assertEquals("0:59", Durations.format(59_000));
        assertEquals("1:00", Durations.format(60_000));
        assertEquals("59:59", Durations.format(3_599_000));
        assertEquals("1:00:00", Durations.format(3_600_000));
        assertEquals("6:00:05", Durations.format(6 * 3_600_000L + 5_000));
    }

    @Test
    public void remainingUsesAverageTimePerFile() {
        assertEquals(-1, Durations.remaining(10_000, 0, 10));
        assertEquals(-1, Durations.remaining(10_000, 1, 0));
        assertEquals(90_000, Durations.remaining(10_000, 1, 10));
        assertEquals(10_000, Durations.remaining(40_000, 4, 5));
        assertEquals(0, Durations.remaining(40_000, 5, 5));
    }
}
