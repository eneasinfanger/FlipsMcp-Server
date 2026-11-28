package ch.eneas.flips.mcp.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The most recent edits of all tools, newest first, with named checkpoints between them.
 */
final class UndoHistory {
    private static final int MAX_CHECKPOINTS = 32;

    private final int capacity;
    private final Deque<Item> items = new ArrayDeque<>();
    private final Map<String, Long> checkpoints = new LinkedHashMap<>();
    private long nextId = 1;

    UndoHistory(int capacity) {
        this.capacity = capacity;
    }

    synchronized void push(String label, Entry entry) {
        items.push(new Item(nextId++, label, entry));
        while (items.size() > capacity) {
            items.removeLast();
        }
    }

    synchronized Optional<Item> pop() {
        return Optional.ofNullable(items.poll());
    }

    /**
     * @return the items, newest first
     */
    synchronized List<Item> items() {
        return List.copyOf(items);
    }

    /**
     * Marks the current state. Edits made after it can be undone together with {@link #popSince}.
     */
    synchronized void checkpoint(String name) {
        if (!checkpoints.containsKey(name) && checkpoints.size() >= MAX_CHECKPOINTS) {
            throw new IllegalArgumentException("There are already " + MAX_CHECKPOINTS + " checkpoints");
        }
        checkpoints.put(name, items.isEmpty() ? 0 : items.peek().id());
    }

    synchronized List<String> checkpointNames() {
        return List.copyOf(checkpoints.keySet());
    }

    /**
     * Removes and returns the edits made after the checkpoint, newest first.
     */
    synchronized List<Item> popSince(String name) {
        Long marker = checkpoints.get(name);
        if (marker == null) {
            throw new IllegalArgumentException("Unknown checkpoint '" + name + "', use list_history");
        }
        List<Item> popped = new ArrayList<>();
        while (!items.isEmpty() && items.peek().id() > marker) {
            popped.add(items.pop());
        }
        return popped;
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

    record Item(long id, String label, Entry entry) {
    }
}
