package dev.spawnersplus.spawner;

public record SpawnerItemData(
        String spawnerId,
        int stackSize,
        int storageTier,
        int speedTier,
        int rangeTier,
        int collectTier,
        int cosmeticTier,
        long lifetimeDrops
) {
    public SpawnerItemData(String spawnerId, int stackSize, int storageTier, int cosmeticTier, long lifetimeDrops) {
        this(spawnerId, stackSize, storageTier, 0, 0, 0, cosmeticTier, lifetimeDrops);
    }

    public SpawnerItemData {
        spawnerId = spawnerId == null ? "" : spawnerId;
        stackSize = Math.max(1, stackSize);
        storageTier = Math.max(0, storageTier);
        speedTier = Math.max(0, speedTier);
        rangeTier = Math.max(0, rangeTier);
        collectTier = Math.max(0, collectTier);
        cosmeticTier = Math.max(0, cosmeticTier);
        lifetimeDrops = Math.max(0L, lifetimeDrops);
    }
}
