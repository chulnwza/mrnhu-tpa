package com.mrnhu.tpa;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TpaConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "mrnhu-tpa.json";

    private int requestTimeoutSeconds = 60;
    private int cooldownSeconds = 10;
    private boolean enableTpahere = true;
    private boolean enableTpacancel = true;
    private boolean enableTptoggle = true;

    public static TpaConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        if (!Files.exists(path)) {
            TpaConfig config = new TpaConfig();
            config.save(path);
            return config;
        }

        try (Reader reader = Files.newBufferedReader(path)) {
            TpaConfig config = GSON.fromJson(reader, TpaConfig.class);
            if (config == null) {
                config = new TpaConfig();
            }
            config.sanitize();
            config.save(path);
            return config;
        } catch (IOException | JsonSyntaxException e) {
            MrnhuTpa.LOGGER.warn("[mrnhu-tpa] Failed to load config at {}, using defaults.", path, e);
            return new TpaConfig();
        }
    }

    int requestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }

    long requestTimeoutTicks() {
        return 20L * requestTimeoutSeconds;
    }

    int cooldownSeconds() {
        return cooldownSeconds;
    }

    long cooldownTicks() {
        return 20L * cooldownSeconds;
    }

    boolean enableTpahere() {
        return enableTpahere;
    }

    boolean enableTpacancel() {
        return enableTpacancel;
    }

    boolean enableTptoggle() {
        return enableTptoggle;
    }

    private void sanitize() {
        requestTimeoutSeconds = clamp(requestTimeoutSeconds, 1, 3600);
        cooldownSeconds = clamp(cooldownSeconds, 0, 86400);
    }

    private void save(Path path) {
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            MrnhuTpa.LOGGER.warn("[mrnhu-tpa] Failed to save config at {}.", path, e);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
