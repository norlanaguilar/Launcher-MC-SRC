package com.pendejos.progresion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ProgresionState {
    public static final String DIM_NETHER = "dimension:nether";
    public static final String DIM_END = "dimension:end";
    public static final String ADMIN_USERNAME = "Baleada_Sencilla";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> SERVER_UNLOCKED = ConcurrentHashMap.newKeySet();
    private static final Set<String> CLIENT_UNLOCKED = ConcurrentHashMap.newKeySet();
    private static volatile boolean clientEnforcing = false;

    public static boolean isAdmin(Player player) {
        return player != null && ADMIN_USERNAME.equalsIgnoreCase(player.getGameProfile().getName());
    }

    public static boolean isServerEnforcing() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isDedicatedServer();
    }

    private static Path getStatePath() {
        return FMLPaths.CONFIGDIR.get().resolve("progresion_unlocked.json");
    }

    public static synchronized void loadFromDisk() {
        SERVER_UNLOCKED.clear();
        Path path = getStatePath();
        if (!Files.exists(path)) {
            saveToDisk();
            return;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement el = JsonParser.parseString(raw);
            if (el != null && el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonPrimitive()) {
                        SERVER_UNLOCKED.add(item.getAsString());
                    }
                }
            }
        } catch (Exception e) {
            ProgresionMod.LOGGER.error("[Progresion] Error cargando progresion_unlocked.json", e);
        }
    }

    public static synchronized void saveToDisk() {
        Path path = getStatePath();
        try {
            Files.createDirectories(path.getParent());
            List<String> sorted = new ArrayList<>(SERVER_UNLOCKED);
            Collections.sort(sorted);
            JsonArray arr = new JsonArray();
            for (String s : sorted) {
                arr.add(s);
            }
            Files.writeString(path, GSON.toJson(arr), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ProgresionMod.LOGGER.error("[Progresion] Error guardando progresion_unlocked.json", e);
        }
    }

    public static Set<String> getServerUnlockedSnapshot() {
        return Set.copyOf(SERVER_UNLOCKED);
    }

    public static void setServerUnlocked(Collection<String> ids, boolean unlock) {
        if (unlock) {
            SERVER_UNLOCKED.addAll(ids);
        } else {
            SERVER_UNLOCKED.removeAll(ids);
        }
        saveToDisk();
    }

    public static void applyClientSync(boolean enforcing, Collection<String> unlockedIds) {
        clientEnforcing = enforcing;
        CLIENT_UNLOCKED.clear();
        if (unlockedIds != null) {
            CLIENT_UNLOCKED.addAll(unlockedIds);
        }
    }

    public static void resetClientState() {
        clientEnforcing = false;
        CLIENT_UNLOCKED.clear();
    }

    public static boolean isClientEnforcing() {
        return clientEnforcing;
    }

    public static boolean isClientUnlocked(String id) {
        return !clientEnforcing || CLIENT_UNLOCKED.contains(id);
    }

    public static boolean isEntryBlocked(String id, boolean isClientSide) {
        if (isClientSide) {
            return clientEnforcing && !CLIENT_UNLOCKED.contains(id);
        }
        return isServerEnforcing() && !SERVER_UNLOCKED.contains(id);
    }
}
