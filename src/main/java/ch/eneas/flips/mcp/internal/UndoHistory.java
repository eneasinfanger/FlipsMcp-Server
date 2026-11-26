package ch.eneas.flips.mcp.internal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * The most recent edits of all tools, newest first.
 */
final class UndoHistory {
    private final int capacity;
    private final Deque<Entry> entries = new ArrayDeque<>();

    UndoHistory(int capacity) {
        this.capacity = capacity;
    }

    synchronized void push(Entry entry) {
        entries.push(entry);
        while (entries.size() > capacity) {
            entries.removeLast();
        }
    }

    synchronized Optional<Entry> pop() {
        return Optional.ofNullable(entries.poll());
    }

    @FunctionalInterface
    interface Entry {
        /**
         * Reverts the edit. Called on the thread of the HTTP handler, so it must switch to the main thread itself if
         * it needs to.
         *
         * @return a description of what was reverted
         * @throws IllegalArgumentException with a message for the client if the edit cannot be reverted
         */
        String revert();
    }
}
