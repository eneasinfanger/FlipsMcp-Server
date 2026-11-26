package ch.eneas.flips.mcp;

import ch.eneas.flips.loader.api.FlipsLoader;
import ch.eneas.flips.loader.api.Injectable;
import org.bukkit.plugin.java.JavaPlugin;

@Injectable
public final class FlipsMcpPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        FlipsLoader.initPlugin(this);
    }

    @Override
    public void onDisable() {
        FlipsLoader.deinitPlugin(this);
    }
}
