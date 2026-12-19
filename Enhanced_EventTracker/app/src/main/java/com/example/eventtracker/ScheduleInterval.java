package com.example.eventtracker;

/** Immutable numeric interval [start, end). Endpoints that touch do not overlap. */
final class ScheduleInterval {
    final long id;
    final long start;
    final long end;

    ScheduleInterval(long id, long start, long end) {
        if (end <= start) {
            throw new IllegalArgumentException("The event must end after it starts.");
        }
        this.id = id;
        this.start = start;
        this.end = end;
    }
}
