package com.example.eventtracker;

/** A local sign-in stays valid only for the lifetime of the process or until sign-out. */
final class AccountSession {
    private volatile long accountId;

    void begin(long verifiedAccountId) {
        if (verifiedAccountId <= 0) {
            throw new IllegalArgumentException("Sign-in did not identify an account.");
        }
        accountId = verifiedAccountId;
    }

    long currentAccount() {
        return accountId;
    }

    void end() {
        accountId = 0;
    }
}
