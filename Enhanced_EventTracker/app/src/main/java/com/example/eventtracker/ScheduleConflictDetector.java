package com.example.eventtracker;

/**
 * Finds ONE overlapping pair, not every pair. Both methods validate before searching.
 * The reference takes O(n^2) worst-case time and O(1) auxiliary space.
 * Merge sort plus a scan takes O(n log n) worst-case time and O(n) auxiliary space.
 * Input order is never changed. No Android APIs or shared mutable state are used.
 */
final class ScheduleConflictDetector {
    private ScheduleConflictDetector() {}

    static final class Conflict {
        final ScheduleInterval first;
        final ScheduleInterval second;

        Conflict(ScheduleInterval first, ScheduleInterval second) {
            this.first = first;
            this.second = second;
        }
    }

    /** Simple independent oracle. With disjoint intervals, all n(n-1)/2 pairs are tested. */
    static Conflict reference(ScheduleInterval[] events) {
        validate(events);
        for (int i = 0; i < events.length; i++) {
            for (int j = i + 1; j < events.length; j++) {
                ScheduleInterval a = events[i];
                ScheduleInterval b = events[j];
                if (a.start < b.end && b.start < a.end) {
                    return new Conflict(a, b);
                }
            }
        }
        return null;
    }

    static Conflict findAny(ScheduleInterval[] events) {
        validate(events);
        if (events.length < 2) {
            return null;
        }
        ScheduleInterval[] ordered = events.clone();
        ScheduleInterval[] buffer = new ScheduleInterval[events.length];
        mergeSort(ordered, buffer, 0, ordered.length);
        ScheduleInterval active = ordered[0];
        for (int i = 1; i < ordered.length; i++) {
            ScheduleInterval current = ordered[i];
            // Start order guarantees active.start <= current.start. Positive durations
            // make current.start < active.end sufficient to prove an overlap.
            if (current.start < active.end) {
                return new Conflict(active, current);
            }
            if (current.end > active.end) {
                active = current;
            }
        }
        return null;
    }

    /**
     * Prepares a hypothetical edited schedule without retaining the old interval.
     * Replaces a matching ID, appends an unknown ID, and rejects ambiguous repeated IDs.
     * This helper is exercised by the edit tests; the app checks already-persisted edits.
     */
    static ScheduleInterval[] withReplacement(ScheduleInterval[] events, ScheduleInterval replacement) {
        validate(events);
        if (replacement == null) {
            throw new IllegalArgumentException("An edited event is required.");
        }
        int index = -1;
        for (int i = 0; i < events.length; i++) {
            if (events[i].id == replacement.id) {
                if (index != -1) {
                    throw new IllegalArgumentException("An event ID appears more than once.");
                }
                index = i;
            }
        }
        ScheduleInterval[] result = new ScheduleInterval[events.length + (index < 0 ? 1 : 0)];
        System.arraycopy(events, 0, result, 0, events.length);
        result[index < 0 ? events.length : index] = replacement;
        return result;
    }

    private static void validate(ScheduleInterval[] events) {
        if (events == null) {
            throw new IllegalArgumentException("A schedule is required.");
        }
        for (ScheduleInterval event : events) {
            if (event == null) {
                throw new IllegalArgumentException("A schedule cannot contain a missing event.");
            }
            // ScheduleInterval is immutable and validates end > start in its constructor.
        }
    }

    /** Top-down merge sort of the half-open array range [low, high). */
    private static void mergeSort(ScheduleInterval[] a, ScheduleInterval[] buffer, int low, int high) {
        if (high - low < 2) {
            return;
        }
        int middle = low + (high - low) / 2;
        mergeSort(a, buffer, low, middle);
        mergeSort(a, buffer, middle, high);
        System.arraycopy(a, low, buffer, low, high - low);
        int left = low;
        int right = middle;
        for (int output = low; output < high; output++) {
            if (left == middle) {
                a[output] = buffer[right++];
            } else if (right == high) {
                a[output] = buffer[left++];
            } else if (compare(buffer[left], buffer[right]) <= 0) {
                a[output] = buffer[left++];
            } else {
                a[output] = buffer[right++];
            }
        }
    }

    private static int compare(ScheduleInterval a, ScheduleInterval b) {
        // Long.compare avoids overflow from subtracting distant epoch timestamps or IDs.
        int starts = Long.compare(a.start, b.start);
        return starts != 0 ? starts : Long.compare(a.id, b.id);
    }
}
