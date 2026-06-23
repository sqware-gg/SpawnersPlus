package dev.spawnersplus.spawner;

public record SpeedUpgrade(int level, double speedMultiplier, double cost) {
    public SpeedUpgrade {
        level = Math.max(1, level);
        speedMultiplier = Math.max(1.0D, speedMultiplier);
        cost = Double.isFinite(cost) && cost > 0.0D ? cost : 0.0D;
    }
}
