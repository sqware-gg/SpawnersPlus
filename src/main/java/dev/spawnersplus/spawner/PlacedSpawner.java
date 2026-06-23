package dev.spawnersplus.spawner;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class PlacedSpawner {
    private final LocationKey location;
    private final String spawnerId;
    private final UUID owner;
    private final Map<String, Integer> storedDrops;
    private int stackSize;
    private int storageTier;
    private int speedTier;
    private int rangeTier;
    private int collectTier;
    private int cosmeticTier;
    private long lastGeneratedMillis;
    private long lifetimeDrops;

    public PlacedSpawner(LocationKey location, String spawnerId, UUID owner, int stackSize,
                         long lastGeneratedMillis, Map<String, Integer> storedDrops) {
        this(location, spawnerId, owner, stackSize, 0, 0, 0, 0, 0, lastGeneratedMillis, 0L, storedDrops);
    }

    public PlacedSpawner(LocationKey location, String spawnerId, UUID owner, int stackSize, int storageTier,
                         int cosmeticTier, long lastGeneratedMillis, long lifetimeDrops,
                         Map<String, Integer> storedDrops) {
        this(location, spawnerId, owner, stackSize, storageTier, 0, 0, 0, cosmeticTier,
                lastGeneratedMillis, lifetimeDrops, storedDrops);
    }

    public PlacedSpawner(LocationKey location, String spawnerId, UUID owner, int stackSize, int storageTier,
                         int speedTier, int rangeTier, int collectTier, int cosmeticTier,
                         long lastGeneratedMillis, long lifetimeDrops, Map<String, Integer> storedDrops) {
        this.location = location;
        this.spawnerId = spawnerId;
        this.owner = owner;
        this.stackSize = Math.max(1, stackSize);
        this.storageTier = Math.max(0, storageTier);
        this.speedTier = Math.max(0, speedTier);
        this.rangeTier = Math.max(0, rangeTier);
        this.collectTier = Math.max(0, collectTier);
        this.cosmeticTier = Math.max(0, cosmeticTier);
        this.lastGeneratedMillis = Math.max(0L, lastGeneratedMillis);
        this.lifetimeDrops = Math.max(0L, lifetimeDrops);
        this.storedDrops = new LinkedHashMap<>(storedDrops);
    }

    public LocationKey location() {
        return location;
    }

    public String spawnerId() {
        return spawnerId;
    }

    public UUID owner() {
        return owner;
    }

    public int stackSize() {
        return stackSize;
    }

    public void setStackSize(int stackSize) {
        this.stackSize = Math.max(1, stackSize);
    }

    public int storageTier() {
        return storageTier;
    }

    public void setStorageTier(int storageTier) {
        this.storageTier = Math.max(0, storageTier);
    }

    public int speedTier() {
        return speedTier;
    }

    public void setSpeedTier(int speedTier) {
        this.speedTier = Math.max(0, speedTier);
    }

    public int rangeTier() {
        return rangeTier;
    }

    public void setRangeTier(int rangeTier) {
        this.rangeTier = Math.max(0, rangeTier);
    }

    public int collectTier() {
        return collectTier;
    }

    public void setCollectTier(int collectTier) {
        this.collectTier = Math.max(0, collectTier);
    }

    public int cosmeticTier() {
        return cosmeticTier;
    }

    public void setCosmeticTier(int cosmeticTier) {
        this.cosmeticTier = Math.max(0, cosmeticTier);
    }

    public long lastGeneratedMillis() {
        return lastGeneratedMillis;
    }

    public void setLastGeneratedMillis(long lastGeneratedMillis) {
        this.lastGeneratedMillis = Math.max(0L, lastGeneratedMillis);
    }

    public long lifetimeDrops() {
        return lifetimeDrops;
    }

    public void addLifetimeDrops(long amount) {
        if (amount <= 0L) {
            return;
        }
        if (Long.MAX_VALUE - lifetimeDrops < amount) {
            lifetimeDrops = Long.MAX_VALUE;
            return;
        }
        lifetimeDrops += amount;
    }

    public Map<String, Integer> storedDrops() {
        return storedDrops;
    }

    public int stored(String dropId) {
        return Math.max(0, storedDrops.getOrDefault(dropId, 0));
    }

    public void setStored(String dropId, int amount) {
        if (amount <= 0) {
            storedDrops.remove(dropId);
            return;
        }
        storedDrops.put(dropId, amount);
    }

    public int totalStored() {
        int total = 0;
        for (int amount : storedDrops.values()) {
            int safeAmount = Math.max(0, amount);
            if (Integer.MAX_VALUE - total < safeAmount) {
                return Integer.MAX_VALUE;
            }
            total += safeAmount;
        }
        return total;
    }
}
