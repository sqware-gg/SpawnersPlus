package dev.spawnersplus.spawner;

import org.bukkit.Material;

public record CollectUpgrade(int level, String displayName, Material icon, double cost) {
    public CollectUpgrade {
        level = Math.max(1, level);
        displayName = displayName == null || displayName.isBlank() ? "Tier " + level : displayName;
        icon = icon == null || icon.isAir() ? Material.ENDER_CHEST : icon;
        cost = Double.isFinite(cost) && cost > 0.0D ? cost : 0.0D;
    }
}
