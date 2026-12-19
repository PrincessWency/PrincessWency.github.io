package com.example.eventtracker;

/** Start-time window [from, to), expressed in UTC epoch milliseconds. */
final class AgendaRange {
    static final long SEVEN_DAYS_MILLIS = 7L * 24 * 60 * 60 * 1000;
    final long from;
    final long to;

    AgendaRange(long from, long to) {
        if (to <= from) throw new IllegalArgumentException("Choose a valid agenda range.");
        this.from = from;
        this.to = to;
    }

    static AgendaRange nextSevenDays(long now) {
        return new AgendaRange(now, Math.addExact(now, SEVEN_DAYS_MILLIS));
    }

    boolean includes(long start) {
        return start >= from && start < to;
    }
}
