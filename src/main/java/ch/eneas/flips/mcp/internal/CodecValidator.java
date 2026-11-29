package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import org.bukkit.Bukkit;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Parses entries with the codecs of the game, which are the same ones that read the dynamic registries (worldgen,
 * dimensions, damage types, enchantments and so on) when the server starts and stop it from starting if they fail.
 * Paper runs with the names of Mojang, so the classes of the server and of its serialization library are reached by
 * reflection and nothing here is compiled against them. This is the only class that touches them.
 */
final class CodecValidator implements EntryValidator {
    private static final String PREFIX = "minecraft:";

    private final Map<String, Object> codecs;
    private final Object jsonOps;
    private final Method parse;
    private final Method error;
    private final Method message;
    private final Method createOps;
    private final Method getServer;
    private final Method registryAccess;

    private CodecValidator(Map<String, Object> codecs, Object jsonOps, Method parse, Method error, Method message,
                           Method createOps, Method getServer, Method registryAccess) {
        this.codecs = codecs;
        this.jsonOps = jsonOps;
        this.parse = parse;
        this.error = error;
        this.message = message;
        this.createOps = createOps;
        this.getServer = getServer;
        this.registryAccess = registryAccess;
    }

    /**
     * @return the validator, or {@link EntryValidator#NONE} if this server version is built differently
     */
    static EntryValidator create(Logger logger) {
        try {
            ClassLoader loader = Bukkit.getServer().getClass().getClassLoader();
            Class<?> dataLoader = Class.forName("net.minecraft.resources.RegistryDataLoader", true, loader);
            Map<String, Object> codecs = new HashMap<>();
            for (String field : List.of("WORLDGEN_REGISTRIES", "DIMENSION_REGISTRIES")) {
                for (Object data : (List<?>) dataLoader.getField(field).get(null)) {
                    codecs.put(registryName(data), data.getClass().getMethod("elementCodec").invoke(data));
                }
            }
            Class<?> codec = Class.forName("com.mojang.serialization.Codec", true, loader);
            Class<?> dynamicOps = Class.forName("com.mojang.serialization.DynamicOps", true, loader);
            Class<?> result = Class.forName("com.mojang.serialization.DataResult", true, loader);
            Class<?> resultError = Class.forName("com.mojang.serialization.DataResult$Error", true, loader);
            Object jsonOps = Class.forName("com.mojang.serialization.JsonOps", true, loader)
                .getField("INSTANCE").get(null);
            Class<?> registryOps = Class.forName("net.minecraft.resources.RegistryOps", true, loader);
            Class<?> provider = Class.forName("net.minecraft.core.HolderLookup$Provider", true, loader);
            Method getServer = Bukkit.getServer().getClass().getMethod("getServer");
            return new CodecValidator(codecs, jsonOps, codec.getMethod("parse", dynamicOps, Object.class),
                result.getMethod("error"), resultError.getMethod("message"),
                registryOps.getMethod("create", dynamicOps, provider), getServer,
                getServer.getReturnType().getMethod("registryAccess"));
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.warn("Could not reach the registry codecs of the server, datapack entries are not validated", e);
            return NONE;
        }
    }

    private static String registryName(Object data) throws ReflectiveOperationException {
        Object key = data.getClass().getMethod("key").invoke(data);
        String location = String.valueOf(key.getClass().getMethod("location").invoke(key));
        return location.startsWith(PREFIX) ? location.substring(PREFIX.length()) : location;
    }

    /** Call it on the main thread. */
    @Override
    public Optional<String> check(String kind, JsonElement data) {
        Object codec = codecs.get(kind);
        if (codec == null) {
            return Optional.empty();
        }
        try {
            Object server = getServer.invoke(Bukkit.getServer());
            Object ops = createOps.invoke(null, jsonOps, registryAccess.invoke(server));
            Optional<?> failure = (Optional<?>) error.invoke(parse.invoke(codec, ops, data));
            return failure.isPresent() ? Optional.of((String) message.invoke(failure.get())) : Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return Optional.empty();
        }
    }
}
