package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.function.LongSupplier;

/** Keeps a minimum time between two requests to a source. The class is safe for many threads. */
final class RequestGate {
    /** Waits for a time. */
    @FunctionalInterface
    interface Sleeper {
        /** Waits for this number of nanoseconds. */
        void sleep(long nanos) throws InterruptedException;
    }

    private final long intervalNanos;
    private final LongSupplier nanoClock;
    private final Sleeper sleeper;
    private long next;
    private boolean first = true;

    RequestGate(long intervalNanos, LongSupplier nanoClock, Sleeper sleeper) {
        this.intervalNanos = intervalNanos;
        this.nanoClock = nanoClock;
        this.sleeper = sleeper;
    }

    /** Waits until the next request is allowed, then reserves the time of this request. */
    synchronized void await() throws InterruptedException {
        long now = nanoClock.getAsLong();
        if (!first && next - now > 0) {
            sleeper.sleep(next - now);
            now = next;
        }
        first = false;
        next = now + intervalNanos;
    }
}
