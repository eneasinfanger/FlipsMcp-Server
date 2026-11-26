package ch.eneas.flips.mcp.internal;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

record MainThread(Plugin plugin, Duration timeout) {
    /**
     * Runs the action on the main server thread and waits for its result. Must not be called from the main thread.
     *
     * @throws IllegalArgumentException if the action throws one or the server is too busy
     */
    <T> T call(Supplier<T> action) {
        Future<T> future = Bukkit.getScheduler().callSyncMethod(plugin, action::get);
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(false);
            throw new IllegalArgumentException("The server did not respond in time, try again");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Interrupted");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IllegalArgumentException iae) {
                throw iae;
            }
            throw new IllegalStateException(e.getCause());
        }
    }
}
