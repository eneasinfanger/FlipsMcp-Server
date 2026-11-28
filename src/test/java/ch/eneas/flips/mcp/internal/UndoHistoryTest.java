package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UndoHistoryTest {
    private static void push(UndoHistory history, String name) {
        history.push(name, () -> name);
    }

    @Test
    void pop_whenSeveralPushed_thenReturnsNewestFirst() {
        // arrange
        UndoHistory history = new UndoHistory(5);
        push(history, "a");
        push(history, "b");
        // act
        var first = history.pop();
        var second = history.pop();
        // assert
        assertThat(first).map(UndoHistory.Item::label).contains("b");
        assertThat(second).map(UndoHistory.Item::label).contains("a");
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
        push(history, "a");
        push(history, "b");
        push(history, "c");
        // act
        List<UndoHistory.Item> items = history.items();
        // assert
        assertThat(items).extracting(UndoHistory.Item::label).containsExactly("c", "b");
    }

    @Test
    void popSince_whenEditsFollowCheckpoint_thenPopsOnlyThose() {
        // arrange
        UndoHistory history = new UndoHistory(10);
        push(history, "a");
        history.checkpoint("start");
        push(history, "b");
        push(history, "c");
        // act
        List<UndoHistory.Item> popped = history.popSince("start");
        // assert
        assertThat(popped).extracting(UndoHistory.Item::label).containsExactly("c", "b");
        assertThat(history.items()).extracting(UndoHistory.Item::label).containsExactly("a");
    }

    @Test
    void popSince_whenCheckpointOnEmptyHistory_thenPopsEverythingAfterwards() {
        // arrange
        UndoHistory history = new UndoHistory(10);
        history.checkpoint("empty");
        push(history, "a");
        // act
        List<UndoHistory.Item> popped = history.popSince("empty");
        // assert
        assertThat(popped).extracting(UndoHistory.Item::label).containsExactly("a");
    }

    @Test
    void popSince_whenCheckpointUnknown_thenThrows() {
        // arrange
        UndoHistory history = new UndoHistory(10);
        // act
        ThrowingCallable pop = () -> history.popSince("nope");
        // assert
        assertThatThrownBy(pop).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nope");
    }
}
