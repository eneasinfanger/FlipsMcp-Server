package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.loot.Lootable;

import java.util.ArrayList;
import java.util.List;

/**
 * Fills containers (chests, barrels and so on) with a loot table or with items. The chunks are loaded by the tool, so
 * no player has to stand nearby.
 */
final class ContainerTools implements ToolProvider {
    private static final int MAX_POSITIONS = 200;

    private final MainThread mainThread;

    ContainerTools(MainThread mainThread) {
        this.mainThread = mainThread;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("set_container", "Fills containers that already stand in the world (chest, barrel, shulker box, "
                + "hopper and so on, place them with set_blocks first) with either a loot table, which rolls its "
                + "items when a player first opens it, or fixed items. It loads the chunks itself. Not recorded in the "
                + "undo history. Give 'loot_table' or 'items', not both; neither empties the containers.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "positions":{"type":"array","minItems":1,"maxItems":%d,"items":{"type":"object","properties":{
                        "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"}},
                        "required":["x","y","z"]}},
                      "loot_table":{"type":"string","description":"For example minecraft:chests/simple_dungeon or \
                    my_pack:chests/vault. Loot tables of a pack need a reload_datapacks first"},
                      "loot_seed":{"type":"integer","description":"Makes the loot the same each time, optional"},
                      "items":{"type":"array","items":{"type":"object","properties":{
                        "item":{"type":"string","description":"For example minecraft:bread"},
                        "count":{"type":"integer","minimum":1,"maximum":99,"description":"Default 1"},
                        "slot":{"type":"integer","minimum":0,"description":"Default: the first free slot"}},
                        "required":["item"]}}
                    },"required":["world","positions"]}""".formatted(MAX_POSITIONS)), this::fill)
        );
    }

    private record Item(Material material, int count, Integer slot) {
    }

    private String fill(Args args) {
        List<int[]> positions = new ArrayList<>();
        for (JsonElement e : args.array("positions")) {
            Args p = Args.of(e);
            positions.add(new int[] {p.integer("x"), p.integer("y"), p.integer("z")});
        }
        if (positions.isEmpty() || positions.size() > MAX_POSITIONS) {
            throw new IllegalArgumentException("'positions' needs 1 to " + MAX_POSITIONS + " positions");
        }
        boolean hasLoot = args.has("loot_table");
        boolean hasItems = args.has("items");
        if (hasLoot && hasItems) {
            throw new IllegalArgumentException("Give 'loot_table' or 'items', not both");
        }
        NamespacedKey table = hasLoot ? key(args.string("loot_table")) : null;
        Long seed = args.has("loot_seed") ? args.longValue("loot_seed") : null;
        List<Item> items = hasItems ? items(args) : List.of();
        return mainThread.call(() -> {
            World world = Bukkit.getWorld(args.string("world"));
            if (world == null) {
                throw new IllegalArgumentException("Unknown world '" + args.string("world") + "', use list_worlds");
            }
            LootTable loot = null;
            if (table != null) {
                loot = Bukkit.getLootTable(table);
                if (loot == null) {
                    throw new IllegalArgumentException("Unknown loot table '" + table
                        + "', a table of a pack needs reload_datapacks first");
                }
            }
            List<BlockState> states = new ArrayList<>();
            for (int[] p : positions) {
                if (p[1] < world.getMinHeight() || p[1] >= world.getMaxHeight()) {
                    throw new IllegalArgumentException("y is outside the world height " + world.getMinHeight() + ".."
                        + (world.getMaxHeight() - 1));
                }
                Block block = world.getBlockAt(p[0], p[1], p[2]);
                BlockState state = block.getState();
                String where = p[0] + " " + p[1] + " " + p[2];
                if (!(state instanceof Container)) {
                    throw new IllegalArgumentException("The block at " + where + " is " + block.getType().getKey()
                        + ", not a container. Nothing was changed");
                }
                if (hasLoot && !(state instanceof Lootable)) {
                    throw new IllegalArgumentException("The block at " + where + " cannot have a loot table. "
                        + "Nothing was changed");
                }
                states.add(state);
            }
            for (BlockState state : states) {
                Container container = (Container) state;
                if (loot != null) {
                    container.getSnapshotInventory().clear();
                    ((Lootable) state).setLootTable(loot, seed != null ? seed : 0L);
                } else if (hasItems) {
                    if (state instanceof Lootable lootable) {
                        lootable.clearLootTable();
                    }
                    put(container.getSnapshotInventory(), items, state);
                }
                state.update(true, false);
            }
            return "Filled " + states.size() + " container(s) with "
                + (loot != null ? "the loot table " + table : hasItems ? items.size() + " item stack(s)" : "nothing");
        });
    }

    private static void put(Inventory inventory, List<Item> items, BlockState state) {
        inventory.clear();
        for (Item item : items) {
            ItemStack stack = new ItemStack(item.material(), Math.min(item.count(), item.material().getMaxStackSize()));
            if (item.slot() != null) {
                if (item.slot() >= inventory.getSize()) {
                    throw new IllegalArgumentException("The container at " + state.getX() + " " + state.getY() + " "
                        + state.getZ() + " has " + inventory.getSize() + " slots, slot " + item.slot()
                        + " does not exist");
                }
                inventory.setItem(item.slot(), stack);
            } else if (!inventory.addItem(stack).isEmpty()) {
                throw new IllegalArgumentException("The container at " + state.getX() + " " + state.getY() + " "
                    + state.getZ() + " is full");
            }
        }
    }

    private static List<Item> items(Args args) {
        List<Item> items = new ArrayList<>();
        for (JsonElement e : args.array("items")) {
            Args i = Args.of(e);
            String id = ResourceIds.namespaced("item", i.string("item"));
            Material material = Material.matchMaterial(id);
            if (material == null || !material.isItem() || material.isAir()) {
                throw new IllegalArgumentException("Unknown item '" + id + "'");
            }
            int count = i.integer("count", 1);
            if (count < 1) {
                throw new IllegalArgumentException("'count' must be at least 1");
            }
            items.add(new Item(material, count, i.has("slot") ? i.integer("slot") : null));
        }
        return items;
    }

    private static NamespacedKey key(String id) {
        NamespacedKey key = NamespacedKey.fromString(ResourceIds.namespaced("loot_table", id));
        if (key == null) {
            throw new IllegalArgumentException("'" + id + "' is not a valid id");
        }
        return key;
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
