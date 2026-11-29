package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The game sorts the features of all biomes of a dimension into one order for each generation step, and stops the server
 * if two biomes list the same features in opposite order. This finds such a cycle.
 */
final class FeatureOrder {
    private FeatureOrder() {
    }

    /**
     * @param biomes the features of each biome, as a list for each generation step
     * @return a description of a cycle, or empty if there is none
     */
    static Optional<String> findCycle(Map<String, List<List<String>>> biomes) {
        int steps = biomes.values().stream().mapToInt(List::size).max().orElse(0);
        for (int step = 0; step < steps; step++) {
            Map<String, Set<String>> after = new LinkedHashMap<>();
            for (List<List<String>> features : biomes.values()) {
                if (step >= features.size()) {
                    continue;
                }
                List<String> list = features.get(step);
                for (int i = 0; i < list.size(); i++) {
                    after.computeIfAbsent(list.get(i), k -> new LinkedHashSet<>());
                    if (i + 1 < list.size() && !list.get(i).equals(list.get(i + 1))) {
                        after.get(list.get(i)).add(list.get(i + 1));
                    }
                }
            }
            Optional<List<String>> cycle = cycle(after);
            if (cycle.isPresent()) {
                return Optional.of("generation step " + step + ": " + String.join(" -> ", cycle.get()));
            }
        }
        return Optional.empty();
    }

    private static Optional<List<String>> cycle(Map<String, Set<String>> after) {
        Map<String, Integer> state = new HashMap<>();
        for (String start : after.keySet()) {
            Optional<List<String>> found = visit(start, after, state, new ArrayList<>());
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static Optional<List<String>> visit(String node, Map<String, Set<String>> after,
                                                Map<String, Integer> state, List<String> path) {
        Integer seen = state.get(node);
        if (seen != null && seen == 2) {
            return Optional.empty();
        }
        if (seen != null) {
            List<String> cycle = new ArrayList<>(path.subList(path.indexOf(node), path.size()));
            cycle.add(node);
            return Optional.of(cycle);
        }
        state.put(node, 1);
        path.add(node);
        for (String next : after.getOrDefault(node, Set.of())) {
            Optional<List<String>> found = visit(next, after, state, path);
            if (found.isPresent()) {
                return found;
            }
        }
        path.removeLast();
        state.put(node, 2);
        return Optional.empty();
    }
}
