package io.github.nicolasgoyon.schematicbrowser.client;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** The worker threads of the mod. The network requests and the file writes run on them, never on the render thread. */
public final class Workers {
    /** The thread of the requests to the sources. One thread keeps the requests in order. */
    public static final ExecutorService REQUESTS = create("schematicbrowser-request", 1);

    /** The thread of the downloads. */
    public static final ExecutorService DOWNLOADS = create("schematicbrowser-download", 1);

    /** The threads of the pictures. */
    public static final ExecutorService PICTURES = create("schematicbrowser-picture", 2);

    private Workers() {
    }

    private static ExecutorService create(String name, int threads) {
        AtomicInteger count = new AtomicInteger();
        return Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, name + "-" + count.incrementAndGet());
            // A daemon thread does not keep the game open after the player quits.
            thread.setDaemon(true);
            return thread;
        });
    }
}
