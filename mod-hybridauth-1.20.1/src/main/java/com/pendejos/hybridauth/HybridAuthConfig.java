package com.pendejos.hybridauth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class HybridAuthConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<String> DEFAULT_PREMIUM = List.of(
            "Baleada_Sencilla",
            "TheChAcKy",
            "HeartBlue4476",
            "Saul2417"
    );

    private static final Object LOCK = new Object();
    private static final Set<String> PREMIUM_CANONICAL = new LinkedHashSet<>();
    private static final Set<String> PREMIUM_LOWER = new LinkedHashSet<>();

    private static Path getConfigPath() {
        return FMLPaths.CONFIGDIR.get().resolve("hybridauth.json");
    }

    public static void load() {
        synchronized (LOCK) {
            Path path = getConfigPath();
            try {
                if (Files.notExists(path)) {
                    Files.createDirectories(path.getParent());
                    setPlayersInternal(DEFAULT_PREMIUM);
                    save();
                    return;
                }
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    ConfigData data = GSON.fromJson(reader, ConfigData.class);
                    if (data != null && data.premiumPlayers != null) {
                        setPlayersInternal(data.premiumPlayers);
                    } else {
                        setPlayersInternal(DEFAULT_PREMIUM);
                        save();
                    }
                }
            } catch (IOException | RuntimeException e) {
                HybridAuthMod.LOGGER.error("[HybridAuth] Failed to load config from {}", path, e);
                if (PREMIUM_CANONICAL.isEmpty()) {
                    setPlayersInternal(DEFAULT_PREMIUM);
                }
            }
        }
    }

    public static void save() {
        synchronized (LOCK) {
            Path path = getConfigPath();
            try {
                Files.createDirectories(path.getParent());
                ConfigData data = new ConfigData();
                data.premiumPlayers = new ArrayList<>(PREMIUM_CANONICAL);
                try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                    GSON.toJson(data, writer);
                }
            } catch (IOException e) {
                HybridAuthMod.LOGGER.error("[HybridAuth] Failed to save config to {}", path, e);
            }
        }
    }

    private static void setPlayersInternal(List<String> players) {
        PREMIUM_CANONICAL.clear();
        PREMIUM_LOWER.clear();
        for (String name : players) {
            if (name == null) continue;
            String trimmed = name.trim();
            if (trimmed.isEmpty()) continue;
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (PREMIUM_LOWER.add(lower)) {
                PREMIUM_CANONICAL.add(trimmed);
            }
        }
    }

    public static boolean isPremium(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        synchronized (LOCK) {
            return PREMIUM_LOWER.contains(lower);
        }
    }

    public static boolean addPremium(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String trimmed = name.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        synchronized (LOCK) {
            if (PREMIUM_LOWER.contains(lower)) {
                return false;
            }
            PREMIUM_LOWER.add(lower);
            PREMIUM_CANONICAL.add(trimmed);
            save();
            return true;
        }
    }

    public static boolean removePremium(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String lower = name.trim().toLowerCase(Locale.ROOT);
        synchronized (LOCK) {
            if (!PREMIUM_LOWER.remove(lower)) {
                return false;
            }
            PREMIUM_CANONICAL.removeIf(p -> p.toLowerCase(Locale.ROOT).equals(lower));
            save();
            return true;
        }
    }

    public static List<String> getPremiumPlayers() {
        synchronized (LOCK) {
            return Collections.unmodifiableList(new ArrayList<>(PREMIUM_CANONICAL));
        }
    }

    private static class ConfigData {
        List<String> premiumPlayers = new ArrayList<>();
    }
}
