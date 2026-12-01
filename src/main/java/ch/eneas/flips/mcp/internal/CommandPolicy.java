package ch.eneas.flips.mcp.internal;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides which commands the console command tool may run.
 * <p>
 * A command can be known under several names: the label that was typed, an alias and the namespaced forms such as
 * {@code minecraft:ban} and {@code bukkit:ban}. A pattern matches a name if it is
 * <ul>
 * <li>{@code *}, which matches every name,</li>
 * <li>{@code prefix:*}, which matches every name in that namespace,</li>
 * <li>a name with a namespace, which has to be equal, or</li>
 * <li>a name without a namespace, which matches the name in every namespace, so {@code ban} also covers
 * {@code minecraft:ban}.</li>
 * </ul>
 * The blacklist wins over the whitelist. A command that runs other commands ({@code execute ... run}) is checked for
 * every command after a {@code run}.
 */
record CommandPolicy(List<String> whitelist, List<String> blacklist, List<String> blockedContent) {
    static final int MAX_LENGTH = 500;
    private static final String NBT_KEY = "nbt:";
    private static final int MAX_ESCAPE_LAYERS = 4;
    private static final Pattern ESCAPE = Pattern.compile(
        "\\\\(?:u([0-9a-fA-F]{4})|U([0-9a-fA-F]{8})|x([0-9a-fA-F]{2})|(.))", Pattern.DOTALL);

    CommandPolicy {
        whitelist = normalize(whitelist);
        blacklist = normalize(blacklist);
        blockedContent = blockedContent.stream()
            .map(String::strip)
            .filter(e -> !e.isEmpty())
            .map(e -> e.startsWith(NBT_KEY) ? e : e.toLowerCase(Locale.ROOT))
            .toList();
    }

    CommandPolicy(List<String> whitelist, List<String> blacklist) {
        this(whitelist, blacklist, List.of());
    }

    @FunctionalInterface
    interface Names {
        /**
         * @return every name the command with the label is known under, empty if there is no such command
         */
        Set<String> of(String label);
    }

    /**
     * @param command the command without the leading slash, only if it is allowed
     */
    record Decision(boolean allowed, String reason, String command) {
        static Decision allow(String command) {
            return new Decision(true, "", command);
        }

        static Decision deny(String reason) {
            return new Decision(false, reason, "");
        }
    }

    Decision check(String input, Names names) {
        String line = input.strip();
        if (line.startsWith("/")) {
            line = line.substring(1).stripLeading();
        }
        if (line.isEmpty()) {
            return Decision.deny("The command is empty");
        }
        if (line.length() > MAX_LENGTH) {
            return Decision.deny("The command is longer than " + MAX_LENGTH + " characters");
        }
        if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
            return Decision.deny("The command must be a single line");
        }
        String label = line.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        Set<String> known = names.of(label);
        if (known.isEmpty()) {
            return Decision.deny("Unknown command '" + label + "'");
        }
        if (known.stream().anyMatch(n -> blacklist.stream().anyMatch(p -> matches(p, n)))) {
            return Decision.deny("The command '" + label + "' is blacklisted");
        }
        if (known.stream().noneMatch(n -> whitelist.stream().anyMatch(p -> matches(p, n)))) {
            return Decision.deny("The command '" + label + "' is not whitelisted. The server owner can allow it with an entry in "
                + "commands.whitelist of the FlipsMcp config.yml");
        }
        String blocked;
        try {
            blocked = blockedContent(line);
        } catch (IllegalArgumentException e) {
            return Decision.deny(e.getMessage());
        }
        if (blocked != null) {
            return Decision.deny("The command contains '" + blocked + "', which is blocked");
        }
        if (known.stream().anyMatch(n -> n.equals("execute") || n.endsWith(":execute"))) {
            String lower = line.toLowerCase(Locale.ROOT);
            for (int i = lower.indexOf(" run "); i >= 0; i = lower.indexOf(" run ", i + 1)) {
                String nested = line.substring(i + " run ".length()).strip();
                if (nested.isEmpty()) {
                    continue;
                }
                Decision decision = check(nested, names);
                if (!decision.allowed()) {
                    return Decision.deny("Inside execute: " + decision.reason());
                }
            }
        }
        return Decision.allow(line);
    }

    /**
     * Looks for blocked content in the text of a command or a datapack file: a block, entity or item id (with or
     * without {@code minecraft:}, only as a whole word), or an NBT key if the entry starts with {@code nbt:}. Escape
     * sequences are decoded first, because the game decodes them too and they could hide an id.
     *
     * @return the entry that was found, or null
     * @throws IllegalArgumentException if the text uses escapes that cannot be checked
     */
    String blockedContent(String text) {
        if (blockedContent.isEmpty()) {
            return null;
        }
        String decoded = decodeEscapes(text);
        String lower = decoded.toLowerCase(Locale.ROOT);
        for (String entry : blockedContent) {
            if (entry.startsWith(NBT_KEY)) {
                String key = Pattern.quote(entry.substring(NBT_KEY.length()));
                if (Pattern.compile("(?<![A-Za-z0-9_])[\"']?" + key + "[\"']?\\s*:").matcher(decoded).find()) {
                    return entry;
                }
            } else if (Pattern.compile("(?<![a-z0-9_.-])(?:minecraft:)?" + Pattern.quote(entry) + "(?![a-z0-9_.-])")
                .matcher(lower).find()) {
                return entry;
            }
        }
        return null;
    }

    private static String decodeEscapes(String text) {
        if (text.contains("\\N{")) {
            throw new IllegalArgumentException("Escapes by character name (\\N{...}) cannot be checked");
        }
        String current = text;
        for (int layer = 0; layer < MAX_ESCAPE_LAYERS; layer++) {
            StringBuilder out = new StringBuilder();
            var matcher = ESCAPE.matcher(current);
            while (matcher.find()) {
                String replacement;
                if (matcher.group(1) != null) {
                    replacement = String.valueOf((char) Integer.parseInt(matcher.group(1), 16));
                } else if (matcher.group(2) != null) {
                    int codePoint = Integer.parseUnsignedInt(matcher.group(2), 16);
                    replacement = Character.isValidCodePoint(codePoint) ? new String(Character.toChars(codePoint)) : "";
                } else if (matcher.group(3) != null) {
                    replacement = String.valueOf((char) Integer.parseInt(matcher.group(3), 16));
                } else {
                    replacement = matcher.group(4);
                }
                matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(out);
            if (out.toString().equals(current)) {
                return current;
            }
            current = out.toString();
        }
        if (ESCAPE.matcher(current).find()) {
            throw new IllegalArgumentException("The text has more than " + MAX_ESCAPE_LAYERS + " layers of escapes");
        }
        return current;
    }

    static boolean matches(String pattern, String name) {
        if (pattern.equals("*")) {
            return true;
        }
        if (pattern.endsWith(":*")) {
            return name.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        if (pattern.contains(":")) {
            return name.equals(pattern);
        }
        return name.equals(pattern) || name.endsWith(":" + pattern);
    }

    private static List<String> normalize(List<String> patterns) {
        return patterns.stream()
            .map(p -> p.strip().toLowerCase(Locale.ROOT))
            .map(p -> p.startsWith("/") ? p.substring(1) : p)
            .filter(p -> !p.isEmpty())
            .toList();
    }
}
