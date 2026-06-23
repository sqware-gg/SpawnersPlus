package dev.spawnersplus.spawner;

public record StorageUpgrade(int level, double capacityMultiplier, double cost) {
    public StorageUpgrade {
        level = Math.max(1, level);
        capacityMultiplier = Math.max(1.0D, capacityMultiplier);
        cost = Double.isFinite(cost) && cost > 0.0D ? cost : 0.0D;
    }
}
