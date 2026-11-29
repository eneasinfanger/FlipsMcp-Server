package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StructureCommandsTest {
    @Test
    void jigsaw_whenValidParts_thenBuildsTheSetblockCommand() {
        // arrange
        String world = "minecraft:overworld";
        // act
        String command = StructureCommands.jigsaw(world, 1, 70, -3, "east_up", "p:door", "p:door", "p:hall",
            "aligned", "minecraft:air", 0, 1);
        // assert
        assertThat(command).isEqualTo("execute in minecraft:overworld run setblock 1 70 -3 "
            + "minecraft:jigsaw[orientation=east_up]{name:\"p:door\",target:\"p:door\",pool:\"p:hall\","
            + "joint:\"aligned\",final_state:\"minecraft:air\",selection_priority:0,placement_priority:1}");
    }

    @Test
    void jigsaw_whenAQuoteInTheFinalState_thenThrows() {
        // arrange
        String finalState = "minecraft:air\"} run stop #";
        // act
        ThrowingCallable build = () -> StructureCommands.jigsaw("minecraft:overworld", 0, 0, 0, "east_up", "p:a",
            "p:a", "p:b", "aligned", finalState, 0, 0);
        // assert
        assertThatThrownBy(build).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void jigsaw_whenUnknownOrientationOrJoint_thenThrows() {
        // arrange
        // act
        ThrowingCallable orientation = () -> StructureCommands.jigsaw("minecraft:overworld", 0, 0, 0, "sideways", "p:a",
            "p:a", "p:b", "aligned", "minecraft:air", 0, 0);
        ThrowingCallable joint = () -> StructureCommands.jigsaw("minecraft:overworld", 0, 0, 0, "east_up", "p:a",
            "p:a", "p:b", "loose", "minecraft:air", 0, 0);
        // assert
        assertThatThrownBy(orientation).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(joint).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void namespaced_whenIdWithOrWithoutNamespace_thenGivesTheNamespacedId() {
        // arrange
        // act
        String plain = ResourceIds.namespaced("id", "village_plains");
        String full = ResourceIds.namespaced("id", "my_pack:ruin/start");
        // assert
        assertThat(plain).isEqualTo("minecraft:village_plains");
        assertThat(full).isEqualTo("my_pack:ruin/start");
    }

    @Test
    void namespaced_whenItCouldEndTheCommand_thenThrows() {
        // arrange
        String id = "x run stop";
        // act
        ThrowingCallable check = () -> ResourceIds.namespaced("id", id);
        // assert
        assertThatThrownBy(check).isInstanceOf(IllegalArgumentException.class);
    }
}
