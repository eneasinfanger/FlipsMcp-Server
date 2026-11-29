package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;

import java.util.Optional;

/**
 * Checks an entry of a datapack the way the game reads it.
 */
@FunctionalInterface
interface EntryValidator {
    /** Accepts everything, for a server whose internals could not be reached. */
    EntryValidator NONE = (kind, data) -> Optional.empty();

    /**
     * @param kind a kind of {@link DatapackKinds#JSON}
     * @return what the game does not accept, or empty if it accepts the entry or the kind cannot be checked
     */
    Optional<String> check(String kind, JsonElement data);
}
