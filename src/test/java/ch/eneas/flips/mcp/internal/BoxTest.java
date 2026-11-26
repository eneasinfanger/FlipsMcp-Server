package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BoxTest {
    @Test
    void of_whenCornersSwapped_thenNormalizes() {
        // arrange
        int[] corners = {5, 9, 3, 1, 2, 3};
        // act
        Box box = Box.of(corners[0], corners[1], corners[2], corners[3], corners[4], corners[5]);
        // assert
        assertThat(box).isEqualTo(new Box(1, 2, 3, 5, 9, 3));
    }

    @Test
    void volume_whenLargeBox_thenDoesNotOverflow() {
        // arrange
        Box box = Box.of(0, 0, 0, 2_000_000, 2_000_000, 2_000_000);
        // act
        long volume = box.volume();
        // assert
        assertThat(volume).isEqualTo(2_000_001L * 2_000_001L * 2_000_001L);
    }

    @Test
    void forEach_whenCalled_thenVisitsEveryPositionOnce() {
        // arrange
        Box box = Box.of(0, 0, 0, 1, 2, 3);
        List<String> visited = new ArrayList<>();
        // act
        box.forEach((x, y, z) -> visited.add(x + "," + y + "," + z));
        // assert
        assertThat(visited).hasSize(24).doesNotHaveDuplicates();
    }

    @Test
    void isOnSurface_whenInsideOrOnFace_thenDistinguishes() {
        // arrange
        Box box = Box.of(0, 0, 0, 2, 2, 2);
        // act
        boolean inside = box.isOnSurface(1, 1, 1);
        boolean face = box.isOnSurface(1, 1, 2);
        // assert
        assertThat(inside).isFalse();
        assertThat(face).isTrue();
    }
}
