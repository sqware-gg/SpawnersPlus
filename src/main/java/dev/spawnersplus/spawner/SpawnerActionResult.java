package dev.spawnersplus.spawner;

import java.util.Map;

public record SpawnerActionResult(boolean success, String messageKey, Map<String, String> placeholders) {
    public static SpawnerActionResult success(String messageKey, Map<String, String> placeholders) {
        return new SpawnerActionResult(true, messageKey, placeholders);
    }

    public static SpawnerActionResult failure(String messageKey, Map<String, String> placeholders) {
        return new SpawnerActionResult(false, messageKey, placeholders);
    }
}

