package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;

import java.util.List;
import java.util.Optional;

/**
 * Checks an entry of a datapack the way the game reads it.
 */
interface EntryValidator {
    /** Accepts everything, for a server whose internals could not be reached. */
    EntryValidator NONE = (kind, data) -> Optional.empty();

    /**
     * @param kind a kind of {@link DatapackKinds#JSON}
     * @return what the game does not accept, or empty if it accepts the entry or the kind cannot be checked
     */
    Optional<String> check(String kind, JsonElement data);

    /** Whether {@link #check} really runs the game's parser for this kind. */
    default boolean covers(String kind) {
        return false;
    }

    /**
     * @return the paths of keys that the game's parser skipped without an error, see {@link IgnoredKeys}
     */
    default List<String> ignoredKeys(String kind, JsonElement data) {
        return List.of();
    }
}
