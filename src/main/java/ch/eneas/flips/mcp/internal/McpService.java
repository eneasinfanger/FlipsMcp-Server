package ch.eneas.flips.mcp.internal;

import ch.eneas.flips.http.HttpRequest;
import ch.eneas.flips.http.HttpResponse;
import ch.eneas.flips.http.HttpService;
import ch.eneas.flips.loader.api.Inject;
import ch.eneas.flips.loader.api.Injectable;
import ch.eneas.flips.loader.api.Service;
import ch.eneas.flips.mcp.FlipsMcpPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.slf4j.Logger;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Injectable
public class McpService implements Service {
    private static final String PATH = "/mcp";
    private static final String FAWE = "FastAsyncWorldEdit";

    private final FlipsMcpPlugin plugin;
    private final HttpService http;
    private final Logger logger;
    private Authenticator authenticator;
    private McpProtocol protocol;

    @Inject
    public McpService(FlipsMcpPlugin plugin, HttpService http) {
        this.plugin = plugin;
        this.http = http;
        logger = plugin.getSLF4JLogger();
    }

    @Override
    public void startup() {
        plugin.saveDefaultConfig();
        FileConfiguration yaml = plugin.getConfig();
        if (yaml.getString("token", "").isBlank()) {
            yaml.set("token", generateToken());
            plugin.saveConfig();
            logger.info("Generated a new token, find it in plugins/FlipsMcp/config.yml");
        }
        McpConfig config = McpConfig.from(yaml);
        authenticator = new Authenticator(config.token(), config.allowedOrigins());

        MainThread mainThread = new MainThread(plugin, config.mainThreadTimeout());
        Chunks chunks = new Chunks(mainThread, config.maxChunksPerCall(), config.chunkLoadTimeout());
        UndoHistory history = new UndoHistory(config.undoHistory());
        WorldTools worldTools = new WorldTools(mainThread,
            new WorldRegistry(plugin.getDataFolder().toPath().resolve("worlds.json")));
        worldTools.loadWorlds(logger);
        List<McpTool> tools = new ArrayList<>(new BlockTools(mainThread, config, history).tools());
        tools.addAll(worldTools.tools());
        tools.addAll(new InspectTools(mainThread, chunks).tools());
        tools.addAll(new HistoryTools(history, config.undoHistory()).tools());
        CommandPolicy policy = config.commandPolicy();
        tools.addAll(new RenderTools(chunks).tools());
        tools.addAll(new SearchTools(chunks, config.maxStructureBlocks()).tools());
        tools.addAll(new StructureTools(mainThread, logger).tools());
        tools.addAll(new ContainerTools(mainThread).tools());
        tools.addAll(new DatapackTools(mainThread, policy, config.maxStructureBlocks(), CodecValidator.create(logger)).tools());
        if (config.commandsEnabled()) {
            tools.addAll(new CommandTools(mainThread, policy, logger).tools());
        } else {
            logger.info("The command tool is disabled in the config");
        }
        if (Bukkit.getPluginManager().isPluginEnabled(FAWE)) {
            tools.addAll(FaweBundle.tools(mainThread, config, history));
            logger.info("FastAsyncWorldEdit found, its tools are available");
        }
        protocol = new McpProtocol("FlipsMcp", plugin.getPluginMeta().getVersion(), tools, logger);

        http.post(plugin, PATH, this::handle);
        if (http.isRunning()) {
            logger.info("MCP endpoint is available at http://127.0.0.1:{}{} ({} tools)", http.getPort(), PATH, tools.size());
        } else {
            logger.warn("FlipsHttp is not running, the MCP endpoint is not reachable");
        }
    }

    @Override
    public void shutdown() {
        http.unregisterAll(plugin);
    }

    private HttpResponse handle(HttpRequest request) {
        if (!authenticator.isOriginAllowed(request.header("Origin"))) {
            return HttpResponse.status(403);
        }
        if (!authenticator.isAuthorized(request.header("Authorization"))) {
            return HttpResponse.status(401).header("WWW-Authenticate", "Bearer");
        }
        return protocol.handle(request.bodyAsString())
            .map(HttpResponse::json)
            .orElseGet(() -> HttpResponse.status(202));
    }

    private static String generateToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
