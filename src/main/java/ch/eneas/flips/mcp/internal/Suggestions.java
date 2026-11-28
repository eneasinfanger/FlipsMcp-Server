package ch.eneas.flips.mcp.internal;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class Suggestions {
    private Suggestions() {
    }

    /**
     * @return up to {@code max} candidates that are a small edit away from the input, closest first
     */
    static List<String> closest(String input, Collection<String> candidates, int max) {
        String normalized = input.toLowerCase(Locale.ROOT);
        int tolerance = Math.max(3, normalized.length() / 3);
        return candidates.stream()
            .map(c -> new Scored(c, distance(normalized, c)))
            .filter(s -> s.distance <= tolerance)
            .sorted(Comparator.comparingInt(Scored::distance).thenComparing(Scored::name))
            .limit(max)
            .map(Scored::name)
            .toList();
    }

    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    private record Scored(String name, int distance) {
    }
}
