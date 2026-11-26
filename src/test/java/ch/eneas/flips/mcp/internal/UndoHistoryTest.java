package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UndoHistoryTest {
    private static UndoHistory.Entry entry(String name) {
        return () -> name;
    }

    @Test
    void pop_whenSeveralPushed_thenReturnsNewestFirst() {
        // arrange
        UndoHistory history = new UndoHistory(5);
        history.push(entry("a"));
        history.push(entry("b"));
        // act
        var first = history.pop();
        var second = history.pop();
        // assert
        assertThat(first).map(UndoHistory.Entry::revert).contains("b");
        assertThat(second).map(UndoHistory.Entry::revert).contains("a");
    }

    @Test
    void pop_whenEmpty_thenEmpty() {
        // arrange
        UndoHistory history = new UndoHistory(5);
        // act
        var popped = history.pop();
        // assert
        assertThat(popped).isEmpty();
    }

    @Test
    void push_whenOverCapacity_thenDropsOldest() {
        // arrange
        UndoHistory history = new UndoHistory(2);
        history.push(entry("a"));
        history.push(entry("b"));
        history.push(entry("c"));
        // act
        var first = history.pop();
        var second = history.pop();
        var third = history.pop();
        // assert
        assertThat(first).map(UndoHistory.Entry::revert).contains("c");
        assertThat(second).map(UndoHistory.Entry::revert).contains("b");
        assertThat(third).isEmpty();
    }
}
