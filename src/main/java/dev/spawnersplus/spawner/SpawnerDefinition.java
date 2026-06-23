package dev.spawnersplus.spawner;

import java.util.List;
import org.bukkit.Material;

public record SpawnerDefinition(
        String id,
        String displayName,
        List<String> description,
        Material icon,
        String itemName,
        SpawnerClass spawnerClass,
        double shopCost,
        long generationIntervalMillis,
        int playerRange,
        int storageCapacity,
        int maxStackSize,
        List<DropDefinition> drops
) {
    public DropDefinition drop(String dropId) {
        if (dropId == null) {
            return null;
        }
        for (DropDefinition drop : drops) {
            if (drop.id().equalsIgnoreCase(dropId)) {
                return drop;
            }
        }
        return null;
    }
}
