package dev.spawnersplus.spawner;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class SpawnerDataStore {
    private final JavaPlugin plugin;
    private final File file;
    private final Map<LocationKey, PlacedSpawner> spawners = new LinkedHashMap<>();
    private final Map<String, Set<LocationKey>> chunkIndex = new LinkedHashMap<>();

    public SpawnerDataStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "spawners-data.yml");
        reload();
    }

    public synchronized void reload() {
        spawners.clear();
        chunkIndex.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        loadSpawners(yaml.getConfigurationSection("spawners"));
    }

    public synchronized Collection<PlacedSpawner> spawners() {
        return new ArrayList<>(spawners.values());
    }

    public synchronized int placedCount() {
        return spawners.size();
    }

    public synchronized Optional<PlacedSpawner> spawnerAt(LocationKey location) {
        return Optional.ofNullable(spawners.get(location));
    }

    public synchronized Collection<PlacedSpawner> spawnersInChunk(String world, int chunkX, int chunkZ) {
        Set<LocationKey> locations = chunkIndex.get(chunkKey(world, chunkX, chunkZ));
        if (locations == null || locations.isEmpty()) {
            return List.of();
        }
        List<PlacedSpawner> result = new ArrayList<>();
        for (LocationKey location : locations) {
            PlacedSpawner spawner = spawners.get(location);
            if (spawner != null) {
                result.add(spawner);
            }
        }
        return result;
    }

    public synchronized void setSpawner(PlacedSpawner spawner) {
        PlacedSpawner previous = spawners.put(spawner.location(), spawner);
        if (previous != null) {
            removeFromChunkIndex(previous.location());
        }
        addToChunkIndex(spawner.location());
    }

    public synchronized Optional<PlacedSpawner> removeSpawner(LocationKey location) {
        Optional<PlacedSpawner> removed = Optional.ofNullable(spawners.remove(location));
        removed.ifPresent(ignored -> removeFromChunkIndex(location));
        return removed;
    }

    public synchronized boolean save() {
        YamlConfiguration yaml = new YamlConfiguration();
        int index = 0;
        for (PlacedSpawner spawner : spawners.values()) {
            LocationKey location = spawner.location();
            String path = "spawners." + index++;
            yaml.set(path + ".world", location.world());
            yaml.set(path + ".x", location.x());
            yaml.set(path + ".y", location.y());
            yaml.set(path + ".z", location.z());
            yaml.set(path + ".type", spawner.spawnerId());
            yaml.set(path + ".owner", spawner.owner() == null ? "" : spawner.owner().toString());
            yaml.set(path + ".stack", spawner.stackSize());
            yaml.set(path + ".upgrades.storage-tier", spawner.storageTier());
            yaml.set(path + ".upgrades.speed-tier", spawner.speedTier());
            yaml.set(path + ".upgrades.range-tier", spawner.rangeTier());
            yaml.set(path + ".upgrades.collect-tier", spawner.collectTier());
            yaml.set(path + ".upgrades.cosmetic-tier", spawner.cosmeticTier());
            yaml.set(path + ".lifetime-drops", spawner.lifetimeDrops());
            yaml.set(path + ".last-generated", spawner.lastGeneratedMillis());
            for (Map.Entry<String, Integer> entry : spawner.storedDrops().entrySet()) {
                if (entry.getValue() > 0) {
                    yaml.set(path + ".stored." + entry.getKey(), entry.getValue());
                }
            }
        }

        Path target = file.toPath();
        Path directory = target.getParent();
        Path backup = target.resolveSibling(file.getName() + ".bak");
        Path temp = null;
        try {
            Files.createDirectories(directory);
            if (Files.exists(target)) {
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            temp = Files.createTempFile(directory, file.getName(), ".tmp");
            Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8,
                    StandardOpenOption.TRUNCATE_EXISTING);
            moveIntoPlace(temp, target);
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save spawners-data.yml: " + e.getMessage());
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
            }
            return false;
        }
    }

    private void loadSpawners(ConfigurationSection section) {
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection spawnerSection = section.getConfigurationSection(key);
            if (spawnerSection == null) {
                continue;
            }
            String world = spawnerSection.getString("world", "");
            String type = spawnerSection.getString("type", "");
            if (world.isBlank() || type.isBlank()) {
                continue;
            }
            UUID owner = parseUuid(spawnerSection.getString("owner", ""));
            Map<String, Integer> stored = new LinkedHashMap<>();
            ConfigurationSection storedSection = spawnerSection.getConfigurationSection("stored");
            if (storedSection != null) {
                for (String dropId : storedSection.getKeys(false)) {
                    int amount = storedSection.getInt(dropId, 0);
                    if (amount > 0) {
                        stored.put(dropId, amount);
                    }
                }
            }
            PlacedSpawner spawner = new PlacedSpawner(
                    new LocationKey(world, spawnerSection.getInt("x"), spawnerSection.getInt("y"),
                            spawnerSection.getInt("z")),
                    type,
                    owner,
                    spawnerSection.getInt("stack", 1),
                    spawnerSection.getInt("upgrades.storage-tier",
                            spawnerSection.getInt("storage-tier", 0)),
                    spawnerSection.getInt("upgrades.speed-tier",
                            spawnerSection.getInt("speed-tier", 0)),
                    spawnerSection.getInt("upgrades.range-tier",
                            spawnerSection.getInt("range-tier", 0)),
                    spawnerSection.getInt("upgrades.collect-tier",
                            spawnerSection.getInt("collect-tier", 0)),
                    spawnerSection.getInt("upgrades.cosmetic-tier",
                            spawnerSection.getInt("cosmetic-tier", 0)),
                    spawnerSection.getLong("last-generated", 0L),
                    spawnerSection.getLong("lifetime-drops", 0L),
                    stored
            );
            setSpawner(spawner);
        }
    }

    private void addToChunkIndex(LocationKey location) {
        chunkIndex.computeIfAbsent(chunkKey(location), ignored -> new HashSet<>()).add(location);
    }

    private void removeFromChunkIndex(LocationKey location) {
        String key = chunkKey(location);
        Set<LocationKey> locations = chunkIndex.get(key);
        if (locations == null) {
            return;
        }
        locations.remove(location);
        if (locations.isEmpty()) {
            chunkIndex.remove(key);
        }
    }

    private String chunkKey(LocationKey location) {
        return chunkKey(location.world(), location.x() >> 4, location.z() >> 4);
    }

    private String chunkKey(String world, int chunkX, int chunkZ) {
        return world + ":" + chunkX + ":" + chunkZ;
    }

    private UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Ignoring invalid spawner owner UUID: " + value);
            return null;
        }
    }

    private void moveIntoPlace(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
