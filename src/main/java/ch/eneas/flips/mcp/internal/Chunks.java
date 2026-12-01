package ch.eneas.flips.mcp.internal;

import org.bukkit.Bukkit;
import org.bukkit.World;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongPredicate;

/**
 * Loads the chunks a read needs without blocking the main thread, then lets the read run on it. A read that touches
 * more chunks than the limit is refused.
 */
final class Chunks {
    private final MainThread mainThread;
    private final long maxChunks;
    private final Duration loadTimeout;

    Chunks(MainThread mainThread, long maxChunks, Duration loadTimeout) {
        this.mainThread = mainThread;
        this.maxChunks = maxChunks;
        this.loadTimeout = loadTimeout;
    }

    @FunctionalInterface
    interface Reader<T> {
        /**
         * @param loaded tells for the key of a chunk whether it exists and is loaded
         */
        T read(World world, LongPredicate loaded);
    }

    Set<Long> columns(int x1, int z1, int x2, int z2, int step) {
        return ChunkAreas.columns(x1, z1, x2, z2, step, maxChunks);
    }

    Set<Long> rectangle(int x1, int z1, int x2, int z2) {
        return ChunkAreas.rectangle(x1, z1, x2, z2, maxChunks);
    }

    Set<Long> box(Box box) {
        return ChunkAreas.box(box, maxChunks);
    }

    /**
     * Loads the chunks, generating the missing ones only if asked to, and runs the reader on the main thread while
     * they stay loaded. Must not be called from the main thread.
     *
     * @throws IllegalArgumentException if the world is unknown or the chunks did not load in time
     */
    <T> T read(String worldName, Set<Long> chunks, boolean generate, Reader<T> reader) {
        ChunkAreas.check(chunks.size(), maxChunks);
        Hold hold = new Hold();
        try {
            List<CompletableFuture<Void>> loads = mainThread.call(() -> hold.start(worldName, chunks, generate));
            await(loads);
            return mainThread.call(() -> reader.read(hold.world, hold.held::contains));
        } finally {
            hold.release(mainThread);
        }
    }

    private void await(List<CompletableFuture<Void>> loads) {
        try {
            CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new))
                .get(loadTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            loads.forEach(l -> l.cancel(false));
            throw new IllegalArgumentException("Loading the chunks took longer than " + loadTimeout.toSeconds()
                + " seconds. The server may keep loading them, so try again in a moment or use a smaller area");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Interrupted");
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    /**
     * The plugin tickets that keep the chunks of one call loaded. Only touched on the main thread.
     */
    private final class Hold {
        private final Set<Long> held = new HashSet<>();
        private World world;
        private boolean released;

        List<CompletableFuture<Void>> start(String worldName, Set<Long> chunks, boolean generate) {
            world = Bukkit.getWorld(worldName);
            if (world == null) {
                throw new IllegalArgumentException("Unknown world '" + worldName + "', use list_worlds");
            }
            List<CompletableFuture<Void>> loads = new ArrayList<>();
            for (long key : chunks) {
                int cx = ChunkAreas.chunkX(key);
                int cz = ChunkAreas.chunkZ(key);
                loads.add(world.getChunkAtAsync(cx, cz, generate).thenAcceptAsync(chunk -> {
                    if (chunk != null && !released) {
                        world.addPluginChunkTicket(cx, cz, mainThread.plugin());
                        held.add(key);
                    }
                }, r -> Bukkit.getScheduler().runTask(mainThread.plugin(), r)));
            }
            return loads;
        }

        void release(MainThread mainThread) {
            Runnable release = () -> {
                released = true;
                held.forEach(k -> world.removePluginChunkTicket(ChunkAreas.chunkX(k), ChunkAreas.chunkZ(k),
                    mainThread.plugin()));
                held.clear();
            };
            try {
                Bukkit.getScheduler().runTask(mainThread.plugin(), release);
            } catch (IllegalStateException e) {
                // the plugin is shutting down and its tickets go with it
            }
        }
    }
}
