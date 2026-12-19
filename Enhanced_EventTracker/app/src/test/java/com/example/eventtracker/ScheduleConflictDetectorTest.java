package com.example.eventtracker;

import org.junit.Test;
import java.time.Instant;
import java.util.Random;
import static org.junit.Assert.*;

public class ScheduleConflictDetectorTest {
    @Test public void emptyAndSingleSchedulesHaveNoConflict() {
        agree(new ScheduleInterval[0], false);
        agree(new ScheduleInterval[]{event(1, 3, 4)}, false);
    }

    @Test public void touchingEndpointsAreAllowedInEitherOrder() {
        agree(new ScheduleInterval[]{event(1, 10, 20), event(2, 0, 10)}, false);
    }

    @Test public void oneUnitOverlapIsAConflict() {
        agree(new ScheduleInterval[]{event(1, 0, 11), event(2, 10, 20)}, true);
    }

    @Test public void equalStartsConflictAndIdsBreakTheTie() {
        ScheduleConflictDetector.Conflict result = ScheduleConflictDetector.findAny(
                new ScheduleInterval[]{event(9, 5, 9), event(2, 5, 6)});
        assertEquals(2, result.first.id);
        assertEquals(9, result.second.id);
    }

    @Test public void nestedIntervalsConflict() {
        agree(new ScheduleInterval[]{event(1, 0, 100), event(2, 20, 30), event(3, 40, 50)}, true);
    }

    @Test public void duplicateTimesWithDistinctIdsConflict() {
        agree(new ScheduleInterval[]{event(1, 5, 10), event(2, 5, 10)}, true);
    }

    @Test public void conflictNearTheEndOfAnUnorderedScheduleIsFound() {
        agree(new ScheduleInterval[]{event(1, 100, 110), event(2, 0, 10),
                event(3, 30, 40), event(4, 109, 120)}, true);
    }

    @Test public void overnightUsesAbsoluteTimes() {
        long start = Instant.parse("2026-11-21T23:30:00Z").toEpochMilli();
        long end = Instant.parse("2026-11-22T01:00:00Z").toEpochMilli();
        agree(new ScheduleInterval[]{event(1, start, end), event(2, end - 1, end + 1000)}, true);
    }

    @Test public void extremeLongEndpointsAndIdsDoNotOverflowComparison() {
        agree(new ScheduleInterval[]{event(Long.MAX_VALUE, Long.MAX_VALUE - 2, Long.MAX_VALUE),
                event(Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE + 2), event(0, 0, 1)}, false);
    }

    @Test public void invalidDurationsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> event(1, 5, 5));
        assertThrows(IllegalArgumentException.class, () -> event(1, 9, 5));
    }

    @Test public void missingSchedulesAndEntriesAreRejectedBeforeSearching() {
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.reference(null));
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.findAny(null));
        ScheduleInterval[] missing = {null};
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.reference(missing));
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.findAny(missing));
    }

    @Test public void anEarlyConflictDoesNotHideInvalidTrailingInput() {
        ScheduleInterval[] missing = {event(1, 0, 4), event(2, 1, 3), null};
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.reference(missing));
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.findAny(missing));
    }

    @Test public void inputOrderAndObjectsArePreserved() {
        ScheduleInterval[] original = {event(3, 30, 40), event(1, 0, 10), event(2, 15, 20)};
        ScheduleInterval[] before = original.clone();
        ScheduleConflictDetector.findAny(original);
        assertArrayEquals(before, original);
        for (int i = 0; i < before.length; i++) assertSame(before[i], original[i]);
    }

    @Test public void editingReplacesTheOriginalAndCanCreateOrResolveAConflict() {
        ScheduleInterval[] original = {event(1, 0, 10), event(2, 10, 20)};
        ScheduleInterval[] overlapping = ScheduleConflictDetector.withReplacement(original, event(2, 9, 20));
        assertEquals(2, overlapping.length);
        agree(overlapping, true);
        ScheduleInterval[] resolved = ScheduleConflictDetector.withReplacement(overlapping, event(2, 10, 25));
        agree(resolved, false);
        assertEquals(10, original[1].start);
    }

    @Test public void editingTheOnlyEventDoesNotConflictWithItsOldVersion() {
        ScheduleInterval[] updated = ScheduleConflictDetector.withReplacement(
                new ScheduleInterval[]{event(1, 0, 10)}, event(1, 2, 12));
        assertEquals(1, updated.length);
        agree(updated, false);
    }

    @Test public void addingAnUnknownIdAppendsWithoutChangingTheOriginal() {
        ScheduleInterval[] original = {event(1, 0, 10)};
        ScheduleInterval[] added = ScheduleConflictDetector.withReplacement(original, event(2, 10, 20));
        assertEquals(1, original.length);
        assertEquals(2, added.length);
        agree(added, false);
    }

    @Test public void ambiguousReplacementAndMissingReplacementAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ScheduleConflictDetector.withReplacement(
                new ScheduleInterval[]{event(1, 0, 10), event(1, 20, 30)}, event(1, 5, 6)));
        assertThrows(IllegalArgumentException.class,
                () -> ScheduleConflictDetector.withReplacement(new ScheduleInterval[0], null));
    }

    @Test public void methodsMayReturnDifferentValidPairs() {
        ScheduleInterval[] schedule = {event(1, 100, 110), event(2, 105, 115),
                event(3, 0, 10), event(4, 5, 15)};
        ScheduleConflictDetector.Conflict reference = ScheduleConflictDetector.reference(schedule);
        ScheduleConflictDetector.Conflict sorted = ScheduleConflictDetector.findAny(schedule);
        assertEquals(1, reference.first.id);
        assertEquals(3, sorted.first.id);
        validPair(schedule, reference);
        validPair(schedule, sorted);
    }

    @Test public void exhaustiveSmallSchedulesMatchTheReference() {
        // All 10 positive intervals over endpoints 0..4, in all 1000 ordered triples.
        long[][] intervals = new long[10][2];
        int k = 0;
        for (int start = 0; start < 4; start++) {
            for (int end = start + 1; end <= 4; end++) intervals[k++] = new long[]{start, end};
        }
        for (long[] a : intervals) for (long[] b : intervals) for (long[] c : intervals) {
            compare(new ScheduleInterval[]{event(1, a[0], a[1]), event(2, b[0], b[1]), event(3, c[0], c[1])});
        }
    }

    @Test public void seededRandomSchedulesAndPermutationsAgree() {
        Random random = new Random(499_003L);
        for (int trial = 0; trial < 1000; trial++) {
            ScheduleInterval[] schedule = new ScheduleInterval[random.nextInt(81)];
            for (int i = 0; i < schedule.length; i++) {
                long start = trial % 2 == 0 ? i * 20L : random.nextInt(300) - 150;
                long length = trial % 2 == 0 ? 10 : random.nextInt(50) + 1;
                schedule[i] = event(i, start, start + length);
            }
            for (int i = schedule.length - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                ScheduleInterval swap = schedule[i]; schedule[i] = schedule[j]; schedule[j] = swap;
            }
            compare(schedule);
        }
    }

    private static ScheduleInterval event(long id, long start, long end) {
        return new ScheduleInterval(id, start, end);
    }

    private static void agree(ScheduleInterval[] schedule, boolean expected) {
        assertEquals(expected, ScheduleConflictDetector.reference(schedule) != null);
        assertEquals(expected, ScheduleConflictDetector.findAny(schedule) != null);
        compare(schedule);
    }

    private static void compare(ScheduleInterval[] schedule) {
        ScheduleConflictDetector.Conflict expected = ScheduleConflictDetector.reference(schedule);
        ScheduleConflictDetector.Conflict actual = ScheduleConflictDetector.findAny(schedule);
        assertEquals(expected != null, actual != null);
        if (expected != null) validPair(schedule, expected);
        if (actual != null) validPair(schedule, actual);
    }

    private static void validPair(ScheduleInterval[] schedule, ScheduleConflictDetector.Conflict pair) {
        assertNotSame(pair.first, pair.second);
        assertTrue(pair.first.start < pair.second.end && pair.second.start < pair.first.end);
        boolean firstPresent = false, secondPresent = false;
        for (ScheduleInterval item : schedule) {
            firstPresent |= item == pair.first;
            secondPresent |= item == pair.second;
        }
        assertTrue(firstPresent && secondPresent);
    }
}
