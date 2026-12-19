package com.example.eventtracker;

import org.junit.Test;
import static org.junit.Assert.*;

public class AgendaRangeTest {
    @Test public void startIncludedAndEndExcluded() {
        AgendaRange range = new AgendaRange(-10, 10);
        assertFalse(range.includes(-11));
        assertTrue(range.includes(-10));
        assertTrue(range.includes(9));
        assertFalse(range.includes(10));
    }
    @Test public void rejectsEmptyAndReversedRanges() {
        assertThrows(IllegalArgumentException.class, () -> new AgendaRange(1, 1));
        assertThrows(IllegalArgumentException.class, () -> new AgendaRange(2, 1));
    }
    @Test public void sevenDaysIsElapsedTimeAndDoesNotDependOnDst() {
        AgendaRange range = AgendaRange.nextSevenDays(123);
        assertEquals(604800000L, range.to - range.from);
    }
    @Test public void rejectsTimestampOverflow() {
        assertThrows(ArithmeticException.class, () -> AgendaRange.nextSevenDays(Long.MAX_VALUE));
    }
}
