package dev.spawnersplus.spawner;

public record RangeUpgrade(int level, int range, double cost) {
    public RangeUpgrade {
        level = Math.max(1, level);
        range = Math.max(1, range);
        cost = Double.isFinite(cost) && cost > 0.0D ? cost : 0.0D;
    }
}
