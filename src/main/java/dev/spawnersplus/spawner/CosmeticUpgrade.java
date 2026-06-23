package dev.spawnersplus.spawner;

import java.util.List;
import org.bukkit.Material;

public record CosmeticUpgrade(
        int level,
        String displayName,
        Material icon,
        double cost,
        long requiredDrops,
        List<String> lore
) {
    public CosmeticUpgrade {
        level = Math.max(1, level);
        displayName = displayName == null || displayName.isBlank() ? "Tier " + level : displayName;
        icon = icon == null || icon.isAir() ? Material.NAME_TAG : icon;
        cost = Double.isFinite(cost) && cost > 0.0D ? cost : 0.0D;
        requiredDrops = Math.max(0L, requiredDrops);
        lore = lore == null ? List.of() : List.copyOf(lore);
    }
}
