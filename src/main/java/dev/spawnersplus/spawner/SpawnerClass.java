package dev.spawnersplus.spawner;

import java.util.Locale;

public enum SpawnerClass {
    STARTER("starter", "Starter"),
    UTILITY("utility", "Utility"),
    PREMIUM("premium", "Premium");

    private final String id;
    private final String displayName;

    SpawnerClass(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public static SpawnerClass from(String value) {
        if (value == null || value.isBlank()) {
            return STARTER;
        }
        String normalized = value.toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
        for (SpawnerClass spawnerClass : values()) {
            if (spawnerClass.id.equals(normalized) || spawnerClass.name().equalsIgnoreCase(value)) {
                return spawnerClass;
            }
        }
        return STARTER;
    }
}
