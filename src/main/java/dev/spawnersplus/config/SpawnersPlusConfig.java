package dev.spawnersplus.config;

import dev.spawnersplus.spawner.DropDefinition;
import dev.spawnersplus.spawner.CollectUpgrade;
import dev.spawnersplus.spawner.CosmeticUpgrade;
import dev.spawnersplus.spawner.RangeUpgrade;
import dev.spawnersplus.spawner.SpawnerClass;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpeedUpgrade;
import dev.spawnersplus.spawner.StorageUpgrade;
import dev.spawnersplus.util.DurationParser;
import dev.spawnersplus.util.Text;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.plugin.java.JavaPlugin;

public final class SpawnersPlusConfig {
    private final JavaPlugin plugin;
    private FileConfiguration config;
    private FileConfiguration defaultConfig;
    private Map<String, SpawnerDefinition> spawners = new LinkedHashMap<>();
    private Map<SpawnerClass, List<StorageUpgrade>> storageUpgrades = new EnumMap<>(SpawnerClass.class);
    private Map<SpawnerClass, List<SpeedUpgrade>> speedUpgrades = new EnumMap<>(SpawnerClass.class);
    private Map<SpawnerClass, List<RangeUpgrade>> rangeUpgrades = new EnumMap<>(SpawnerClass.class);
    private Map<SpawnerClass, Double> stackPermitCosts = new EnumMap<>(SpawnerClass.class);
    private List<CollectUpgrade> collectUpgrades = List.of();
    private List<CosmeticUpgrade> cosmeticUpgrades = List.of();
    private HologramSettings hologramSettings;
    private ShopGuiSettings shopGui;
    private SpawnerGuiSettings spawnerGui;
    private ParticleSettings generationParticles;

    public SpawnersPlusConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        config = plugin.getConfig();
        defaultConfig = loadBundledConfig();
        spawners = loadSpawners(config.getConfigurationSection("spawners"));
        storageUpgrades = loadStorageUpgrades();
        speedUpgrades = loadSpeedUpgrades();
        rangeUpgrades = loadRangeUpgrades();
        stackPermitCosts = loadStackPermitCosts();
        collectUpgrades = loadCollectUpgrades();
        cosmeticUpgrades = loadCosmeticUpgrades();
        hologramSettings = loadHologramSettings();
        shopGui = loadShopGuiSettings();
        spawnerGui = loadSpawnerGuiSettings();
        generationParticles = loadParticleSettings();
    }

    public List<SpawnerDefinition> spawners() {
        return new ArrayList<>(spawners.values());
    }

    public List<String> spawnerIds() {
        return new ArrayList<>(spawners.keySet());
    }

    public SpawnerDefinition spawner(String id) {
        if (id == null) {
            return null;
        }
        return spawners.get(normalizeId(id));
    }

    public long saveIntervalTicks() {
        return Math.max(20L, safeMultiply(Math.max(1L,
                config.getLong("storage.save-interval-seconds", 300L)), 20L));
    }

    public boolean dropOverflowItems() {
        return config.getBoolean("storage.drop-overflow-items", true);
    }

    public int maxDumpStacks() {
        return Math.max(1, config.getInt("interaction.max-dump-stacks", 54));
    }

    public long generationTickIntervalTicks() {
        return Math.max(5L, config.getLong("generation.tick-interval-ticks", 20L));
    }

    public int maxCyclesPerRun() {
        return Math.max(1, config.getInt("generation.max-cycles-per-run", 3));
    }

    public boolean requireNearbyPlayer() {
        return config.getBoolean("generation.require-nearby-player", true);
    }

    public boolean particlesEnabled() {
        return generationParticles.enabled();
    }

    public Particle particle() {
        return generationParticles.particle();
    }

    public ParticleSettings generationParticles() {
        return generationParticles;
    }

    public Material blockMaterial() {
        return material("blocks.spawner-material", Material.SPAWNER);
    }

    public Material itemMaterial() {
        return material("blocks.item-material", Material.SPAWNER);
    }

    public boolean dropSpawnerItemsOnBreak() {
        return config.getBoolean("break.drop-spawner-items", true);
    }

    public boolean dropExperienceOnBreak() {
        return config.getBoolean("break.drop-experience", false);
    }

    public boolean dropStoredItemsOnBreak() {
        return config.getBoolean("break.drop-stored-items", true);
    }

    public boolean requireEmptyStorageToBreak() {
        return config.getBoolean("break.require-empty-storage", true);
    }

    public boolean shopEnabled() {
        return config.getBoolean("shop.enabled", true);
    }

    public String currencyName() {
        String value = config.getString("shop.currency-name", "shards");
        return value == null || value.isBlank() ? "shards" : value;
    }

    public boolean upgradesEnabled() {
        return bool("upgrades.enabled", true);
    }

    public boolean storageUpgradesEnabled() {
        return upgradesEnabled() && bool("upgrades.storage.enabled", true);
    }

    public boolean stackPermitsEnabled() {
        return upgradesEnabled() && bool("upgrades.stack-permits.enabled", true);
    }

    public boolean speedUpgradesEnabled() {
        return upgradesEnabled() && bool("upgrades.speed.enabled", true);
    }

    public boolean rangeUpgradesEnabled() {
        return upgradesEnabled() && bool("upgrades.range.enabled", true);
    }

    public boolean collectUpgradesEnabled() {
        return upgradesEnabled() && bool("upgrades.collect.enabled", true);
    }

    public boolean cosmeticUpgradesEnabled() {
        return upgradesEnabled() && bool("upgrades.cosmetics.enabled", true);
    }

    public List<StorageUpgrade> storageUpgrades(SpawnerClass spawnerClass) {
        return storageUpgrades.getOrDefault(spawnerClass, List.of());
    }

    public StorageUpgrade storageUpgrade(SpawnerClass spawnerClass, int level) {
        for (StorageUpgrade upgrade : storageUpgrades(spawnerClass)) {
            if (upgrade.level() == level) {
                return upgrade;
            }
        }
        return null;
    }

    public StorageUpgrade nextStorageUpgrade(SpawnerClass spawnerClass, int currentLevel) {
        if (!storageUpgradesEnabled()) {
            return null;
        }
        return storageUpgrades(spawnerClass).stream()
                .filter(upgrade -> upgrade.level() > currentLevel)
                .min(Comparator.comparingInt(StorageUpgrade::level))
                .orElse(null);
    }

    public double storageMultiplier(SpawnerClass spawnerClass, int level) {
        if (level <= 0) {
            return 1.0D;
        }
        StorageUpgrade upgrade = storageUpgrade(spawnerClass, level);
        return upgrade == null ? 1.0D : upgrade.capacityMultiplier();
    }

    public double stackPermitCost(SpawnerClass spawnerClass) {
        if (!stackPermitsEnabled()) {
            return 0.0D;
        }
        return stackPermitCosts.getOrDefault(spawnerClass, 0.0D);
    }

    public List<SpeedUpgrade> speedUpgrades(SpawnerClass spawnerClass) {
        return speedUpgrades.getOrDefault(spawnerClass, List.of());
    }

    public SpeedUpgrade speedUpgrade(SpawnerClass spawnerClass, int level) {
        for (SpeedUpgrade upgrade : speedUpgrades(spawnerClass)) {
            if (upgrade.level() == level) {
                return upgrade;
            }
        }
        return null;
    }

    public SpeedUpgrade nextSpeedUpgrade(SpawnerClass spawnerClass, int currentLevel) {
        if (!speedUpgradesEnabled()) {
            return null;
        }
        return speedUpgrades(spawnerClass).stream()
                .filter(upgrade -> upgrade.level() > currentLevel)
                .min(Comparator.comparingInt(SpeedUpgrade::level))
                .orElse(null);
    }

    public double speedMultiplier(SpawnerClass spawnerClass, int level) {
        if (level <= 0) {
            return 1.0D;
        }
        SpeedUpgrade upgrade = speedUpgrade(spawnerClass, level);
        return upgrade == null ? 1.0D : upgrade.speedMultiplier();
    }

    public List<RangeUpgrade> rangeUpgrades(SpawnerClass spawnerClass) {
        return rangeUpgrades.getOrDefault(spawnerClass, List.of());
    }

    public RangeUpgrade rangeUpgrade(SpawnerClass spawnerClass, int level) {
        for (RangeUpgrade upgrade : rangeUpgrades(spawnerClass)) {
            if (upgrade.level() == level) {
                return upgrade;
            }
        }
        return null;
    }

    public RangeUpgrade nextRangeUpgrade(SpawnerClass spawnerClass, int currentLevel) {
        if (!rangeUpgradesEnabled()) {
            return null;
        }
        return rangeUpgrades(spawnerClass).stream()
                .filter(upgrade -> upgrade.level() > currentLevel)
                .min(Comparator.comparingInt(RangeUpgrade::level))
                .orElse(null);
    }

    public int playerRange(SpawnerDefinition definition, int level) {
        if (level <= 0) {
            return definition.playerRange();
        }
        RangeUpgrade upgrade = rangeUpgrade(definition.spawnerClass(), level);
        return upgrade == null ? definition.playerRange() : upgrade.range();
    }

    public List<CollectUpgrade> collectUpgrades() {
        return collectUpgrades;
    }

    public CollectUpgrade collectUpgrade(int level) {
        for (CollectUpgrade upgrade : collectUpgrades) {
            if (upgrade.level() == level) {
                return upgrade;
            }
        }
        return null;
    }

    public CollectUpgrade nextCollectUpgrade(int currentLevel) {
        if (!collectUpgradesEnabled()) {
            return null;
        }
        return collectUpgrades.stream()
                .filter(upgrade -> upgrade.level() > currentLevel)
                .min(Comparator.comparingInt(CollectUpgrade::level))
                .orElse(null);
    }

    public List<CosmeticUpgrade> cosmeticUpgrades() {
        return cosmeticUpgrades;
    }

    public CosmeticUpgrade cosmeticUpgrade(int level) {
        for (CosmeticUpgrade upgrade : cosmeticUpgrades) {
            if (upgrade.level() == level) {
                return upgrade;
            }
        }
        return null;
    }

    public CosmeticUpgrade nextCosmeticUpgrade(int currentLevel) {
        if (!cosmeticUpgradesEnabled()) {
            return null;
        }
        return cosmeticUpgrades.stream()
                .filter(upgrade -> upgrade.level() > currentLevel)
                .min(Comparator.comparingInt(CosmeticUpgrade::level))
                .orElse(null);
    }

    public String guiTitle(String key) {
        return string("gui." + key, "");
    }

    public ShopGuiSettings shopGui() {
        return shopGui;
    }

    public SpawnerGuiSettings spawnerGui() {
        return spawnerGui;
    }

    public HologramSettings hologramSettings() {
        return hologramSettings;
    }

    public List<String> guiLore(String key) {
        String path = "gui." + key;
        List<String> lines = config.getStringList(path);
        if (!lines.isEmpty()) {
            return lines;
        }
        return defaultConfig.getStringList(path);
    }

    public String prefix() {
        return message("prefix");
    }

    public String message(String key) {
        String path = "messages." + key;
        String message = config.getString(path);
        if (message != null && !message.isBlank()) {
            return message;
        }
        message = defaultConfig.getString(path);
        if (message != null && !message.isBlank()) {
            return message;
        }
        return "Missing message: " + key;
    }

    private ParticleSettings loadParticleSettings() {
        boolean enabled = config.getBoolean("generation.particles.enabled",
                config.getBoolean("generation.particles-enabled", true));
        String value = config.getString("generation.particles.type",
                config.getString("generation.particle", "HAPPY_VILLAGER"));
        Particle particle = matchParticle(value, Particle.HAPPY_VILLAGER);
        return new ParticleSettings(
                enabled,
                particle,
                boundedInt("generation.particles.count", 4, 0, 64),
                boundedDouble("generation.particles.offset-x", 0.25D, 0.0D, 8.0D),
                boundedDouble("generation.particles.offset-y", 0.15D, 0.0D, 8.0D),
                boundedDouble("generation.particles.offset-z", 0.25D, 0.0D, 8.0D),
                boundedDouble("generation.particles.speed", 0.0D, 0.0D, 8.0D),
                boundedDouble("generation.particles.y-offset", 1.05D, 0.0D, 8.0D)
        );
    }

    private Particle matchParticle(String value, Particle fallback) {
        try {
            return Particle.valueOf(value == null ? "HAPPY_VILLAGER" : value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Ignoring invalid particle: " + value);
            return fallback;
        }
    }

    private Map<String, SpawnerDefinition> loadSpawners(ConfigurationSection section) {
        Map<String, SpawnerDefinition> loaded = new LinkedHashMap<>();
        if (section == null) {
            plugin.getLogger().warning("No spawners are configured.");
            return loaded;
        }
        for (String rawId : section.getKeys(false).stream().sorted().toList()) {
            String id = normalizeId(rawId);
            ConfigurationSection spawnerSection = section.getConfigurationSection(rawId);
            if (spawnerSection == null) {
                continue;
            }
            List<DropDefinition> drops = loadDrops(id, spawnerSection.getConfigurationSection("drops"));
            if (drops.isEmpty()) {
                plugin.getLogger().warning("Ignoring spawner " + id + " because it has no valid drops.");
                continue;
            }
            long defaultInterval = safeMultiply(Math.max(1L,
                    spawnerSection.getLong("generation-interval-seconds", 30L)), 1000L);
            long interval = DurationParser.millis(spawnerSection.getString("generation-interval", ""), defaultInterval);
            SpawnerDefinition definition = new SpawnerDefinition(
                    id,
                    spawnerSection.getString("display-name", id),
                    spawnerSection.getStringList("description"),
                    matchMaterial(spawnerSection.getString("icon"), Material.SPAWNER),
                    spawnerSection.getString("item-name", spawnerSection.getString("display-name", id)),
                    SpawnerClass.from(spawnerSection.getString("class", "starter")),
                    nonNegative(spawnerSection.getDouble("shop-cost", 0.0D)),
                    Math.max(1000L, interval),
                    Math.max(1, spawnerSection.getInt("player-range", 16)),
                    Math.max(1, spawnerSection.getInt("storage-capacity", 3456)),
                    Math.max(1, spawnerSection.getInt("max-stack-size", 64)),
                    drops
            );
            loaded.put(id, definition);
        }
        return loaded;
    }

    private List<DropDefinition> loadDrops(String spawnerId, ConfigurationSection section) {
        List<DropDefinition> drops = new ArrayList<>();
        if (section == null) {
            return drops;
        }
        for (String rawId : section.getKeys(false)) {
            ConfigurationSection dropSection = section.getConfigurationSection(rawId);
            if (dropSection == null) {
                continue;
            }
            String id = normalizeId(rawId);
            Material material = matchMaterial(dropSection.getString("item.material",
                    dropSection.getString("material")), Material.AIR);
            if (!material.isItem() || material.isAir()) {
                plugin.getLogger().warning("Ignoring drop " + id + " in spawner " + spawnerId + ": invalid material.");
                continue;
            }
            int minAmount = Math.max(0, dropSection.getInt("min-amount", dropSection.getInt("amount", 1)));
            int maxAmount = Math.max(minAmount, dropSection.getInt("max-amount", minAmount));
            if (maxAmount <= 0) {
                plugin.getLogger().warning("Ignoring drop " + id + " in spawner " + spawnerId + ": max amount must be positive.");
                continue;
            }
            double chance = clamp(dropSection.getDouble("chance", 1.0D), 0.0D, 1.0D);
            if (chance <= 0.0D) {
                plugin.getLogger().warning("Ignoring drop " + id + " in spawner " + spawnerId + ": chance must be positive.");
                continue;
            }
            drops.add(new DropDefinition(
                    id,
                    dropSection.getString("display-name", rawId),
                    buildDropItem(dropSection, material),
                    minAmount,
                    maxAmount,
                    chance
            ));
        }
        drops.sort(Comparator.comparing(DropDefinition::id));
        return drops;
    }

    private Map<SpawnerClass, List<StorageUpgrade>> loadStorageUpgrades() {
        Map<SpawnerClass, List<StorageUpgrade>> loaded = new EnumMap<>(SpawnerClass.class);
        for (SpawnerClass spawnerClass : SpawnerClass.values()) {
            List<StorageUpgrade> tiers = new ArrayList<>();
            ConfigurationSection classSection = section("upgrades.storage.tiers." + spawnerClass.id());
            if (classSection != null) {
                for (String key : classSection.getKeys(false)) {
                    int level = positiveInt(key.replace("tier-", ""));
                    if (level <= 0) {
                        continue;
                    }
                    ConfigurationSection tierSection = classSection.getConfigurationSection(key);
                    if (tierSection == null) {
                        continue;
                    }
                    tiers.add(new StorageUpgrade(
                            level,
                            Math.max(1.0D, tierSection.getDouble("capacity-multiplier", 1.0D)),
                            nonNegative(tierSection.getDouble("cost", 0.0D))
                    ));
                }
            }
            tiers.sort(Comparator.comparingInt(StorageUpgrade::level));
            loaded.put(spawnerClass, List.copyOf(tiers));
        }
        return loaded;
    }

    private Map<SpawnerClass, List<SpeedUpgrade>> loadSpeedUpgrades() {
        Map<SpawnerClass, List<SpeedUpgrade>> loaded = new EnumMap<>(SpawnerClass.class);
        for (SpawnerClass spawnerClass : SpawnerClass.values()) {
            List<SpeedUpgrade> tiers = new ArrayList<>();
            ConfigurationSection classSection = section("upgrades.speed.tiers." + spawnerClass.id());
            if (classSection != null) {
                for (String key : classSection.getKeys(false)) {
                    int level = positiveInt(key.replace("tier-", ""));
                    if (level <= 0) {
                        continue;
                    }
                    ConfigurationSection tierSection = classSection.getConfigurationSection(key);
                    if (tierSection == null) {
                        continue;
                    }
                    tiers.add(new SpeedUpgrade(
                            level,
                            Math.max(1.0D, tierSection.getDouble("speed-multiplier", 1.0D)),
                            nonNegative(tierSection.getDouble("cost", 0.0D))
                    ));
                }
            }
            tiers.sort(Comparator.comparingInt(SpeedUpgrade::level));
            loaded.put(spawnerClass, List.copyOf(tiers));
        }
        return loaded;
    }

    private Map<SpawnerClass, List<RangeUpgrade>> loadRangeUpgrades() {
        Map<SpawnerClass, List<RangeUpgrade>> loaded = new EnumMap<>(SpawnerClass.class);
        for (SpawnerClass spawnerClass : SpawnerClass.values()) {
            List<RangeUpgrade> tiers = new ArrayList<>();
            ConfigurationSection classSection = section("upgrades.range.tiers." + spawnerClass.id());
            if (classSection != null) {
                for (String key : classSection.getKeys(false)) {
                    int level = positiveInt(key.replace("tier-", ""));
                    if (level <= 0) {
                        continue;
                    }
                    ConfigurationSection tierSection = classSection.getConfigurationSection(key);
                    if (tierSection == null) {
                        continue;
                    }
                    tiers.add(new RangeUpgrade(
                            level,
                            Math.max(1, tierSection.getInt("range", 16)),
                            nonNegative(tierSection.getDouble("cost", 0.0D))
                    ));
                }
            }
            tiers.sort(Comparator.comparingInt(RangeUpgrade::level));
            loaded.put(spawnerClass, List.copyOf(tiers));
        }
        return loaded;
    }

    private Map<SpawnerClass, Double> loadStackPermitCosts() {
        Map<SpawnerClass, Double> loaded = new EnumMap<>(SpawnerClass.class);
        for (SpawnerClass spawnerClass : SpawnerClass.values()) {
            String path = "upgrades.stack-permits.cost." + spawnerClass.id();
            double cost = config.contains(path) ? config.getDouble(path, 0.0D) : defaultConfig.getDouble(path, 0.0D);
            loaded.put(spawnerClass, nonNegative(cost));
        }
        return loaded;
    }

    private List<CollectUpgrade> loadCollectUpgrades() {
        List<CollectUpgrade> loaded = new ArrayList<>();
        ConfigurationSection section = section("upgrades.collect.tiers");
        if (section == null) {
            return List.of();
        }
        for (String key : section.getKeys(false)) {
            int level = positiveInt(key.replace("tier-", ""));
            if (level <= 0) {
                continue;
            }
            ConfigurationSection tierSection = section.getConfigurationSection(key);
            if (tierSection == null) {
                continue;
            }
            loaded.add(new CollectUpgrade(
                    level,
                    tierSection.getString("display-name", "Tier " + level),
                    matchMaterial(tierSection.getString("icon"), Material.ENDER_CHEST),
                    nonNegative(tierSection.getDouble("cost", 0.0D))
            ));
        }
        loaded.sort(Comparator.comparingInt(CollectUpgrade::level));
        return List.copyOf(loaded);
    }

    private List<CosmeticUpgrade> loadCosmeticUpgrades() {
        List<CosmeticUpgrade> loaded = new ArrayList<>();
        ConfigurationSection section = section("upgrades.cosmetics.tiers");
        if (section == null) {
            return List.of();
        }
        for (String key : section.getKeys(false)) {
            int level = positiveInt(key.replace("tier-", ""));
            if (level <= 0) {
                continue;
            }
            ConfigurationSection tierSection = section.getConfigurationSection(key);
            if (tierSection == null) {
                continue;
            }
            loaded.add(new CosmeticUpgrade(
                    level,
                    tierSection.getString("display-name", "Tier " + level),
                    matchMaterial(tierSection.getString("icon"), Material.NAME_TAG),
                    nonNegative(tierSection.getDouble("cost", 0.0D)),
                    Math.max(0L, tierSection.getLong("required-drops", 0L)),
                    tierSection.getStringList("lore")
            ));
        }
        loaded.sort(Comparator.comparingInt(CosmeticUpgrade::level));
        return List.copyOf(loaded);
    }

    private HologramSettings loadHologramSettings() {
        return new HologramSettings(
                bool("upgrades.cosmetics.hologram.enabled", true),
                Math.max(1, intWithDefault("upgrades.cosmetics.hologram.min-tier", 4)),
                doubleWithDefault("upgrades.cosmetics.hologram.y-offset", 1.65D),
                stringList("upgrades.cosmetics.hologram.lines", List.of(
                        "&#2b98fd{spawner}",
                        "&7Stack &f{stack} &8| &7Stored &f{stored}&8/&f{capacity}",
                        "&7Lifetime &f{lifetime_drops}"
                ))
        );
    }

    private ShopGuiSettings loadShopGuiSettings() {
        int size = inventorySize("gui.shop.size", 54);
        return new ShopGuiSettings(
                size,
                slotList("gui.shop.spawner-slots", range(0, 44), size),
                control("gui.shop.buttons.previous", size, 45, Material.ARROW,
                        "&#2b98fdPrevious Page", List.of("&7Page &f{page}&8/&f{pages}")),
                control("gui.shop.buttons.refresh", size, 49, Material.SUNFLOWER,
                        "&#2b98fdRefresh", List.of("&7Reload this page.")),
                control("gui.shop.buttons.next", size, 53, Material.ARROW,
                        "&#2b98fdNext Page", List.of("&7Page &f{page}&8/&f{pages}")),
                control("gui.shop.buttons.empty", size, 22, Material.BARRIER,
                        "&#ED4245No spawners", List.of("&7Add spawners in config.yml."))
        );
    }

    private SpawnerGuiSettings loadSpawnerGuiSettings() {
        int size = inventorySize("gui.spawner.size", 54);
        return new SpawnerGuiSettings(
                size,
                slotList("gui.spawner.drop-slots", range(0, 35), size),
                control("gui.spawner.buttons.previous", size, 45, Material.ARROW,
                        "&#2b98fdPrevious Page", List.of("&7Page &f{page}&8/&f{pages}")),
                control("gui.spawner.buttons.storage-upgrade", size, 36, Material.BARREL,
                        "&#57F287Storage Upgrade", List.of()),
                button("gui.spawner.buttons.storage-maxed", Material.BARRIER,
                        "&#57F287Storage Maxed", List.of()),
                control("gui.spawner.buttons.speed-upgrade", size, 37, Material.SUGAR,
                        "&#FEE75CSpeed Upgrade", List.of()),
                button("gui.spawner.buttons.speed-maxed", Material.BARRIER,
                        "&#57F287Speed Maxed", List.of()),
                control("gui.spawner.buttons.range-upgrade", size, 38, Material.SPYGLASS,
                        "&#2b98fdRange Upgrade", List.of()),
                button("gui.spawner.buttons.range-maxed", Material.BARRIER,
                        "&#57F287Range Maxed", List.of()),
                control("gui.spawner.buttons.stack-permit", size, 39, Material.ANVIL,
                        "&#FEE75CStack More", List.of(
                                "&7Current Stack: &f{stack}&8/&f{max_stack}",
                                "&7Permit Cost: &#FEE75C{stack_permit_cost} &7per +1",
                                "",
                                "&7Hold matching spawner items, then",
                                "&7sneak-right-click this block to stack."
                        )),
                control("gui.spawner.buttons.collect-upgrade", size, 40, Material.ENDER_CHEST,
                        "&#A78BFARemote Collect", List.of()),
                button("gui.spawner.buttons.collect-maxed", Material.BARRIER,
                        "&#57F287Remote Collect Maxed", List.of()),
                control("gui.spawner.buttons.collect-all", size, 41, Material.CHEST,
                        "&#57F287Collect All", List.of("&7Move stored loot into your inventory.")),
                control("gui.spawner.buttons.status", size, 42, Material.COMPARATOR,
                        "&#2b98fdSpawner Status", List.of()),
                bool("gui.spawner.buttons.status.use-cosmetic-icon", true),
                control("gui.spawner.buttons.dump-all", size, -1, Material.DROPPER,
                        "&#FEE75CDump All", List.of("&7Drop stored loot above the spawner.")),
                control("gui.spawner.buttons.cosmetic-upgrade", size, 44, Material.NAME_TAG,
                        "&#A78BFACosmetics", List.of()),
                button("gui.spawner.buttons.cosmetic-maxed", Material.NETHER_STAR,
                        "&#57F287Cosmetics Maxed", List.of()),
                control("gui.spawner.buttons.next", size, 53, Material.ARROW,
                        "&#2b98fdNext Page", List.of("&7Page &f{page}&8/&f{pages}"))
        );
    }

    private ItemStack buildDropItem(ConfigurationSection section, Material material) {
        ItemStack item = new ItemStack(material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        String name = section.getString("item.name", section.getString("name", ""));
        if (name != null && !name.isBlank()) {
            meta.displayName(Text.component(name));
        }
        List<String> lore = section.getStringList("item.lore");
        if (lore.isEmpty()) {
            lore = section.getStringList("lore");
        }
        if (!lore.isEmpty()) {
            meta.lore(lore.stream().map(Text::component).toList());
        }
        int customModelData = section.getInt("item.custom-model-data", section.getInt("custom-model-data", 0));
        if (customModelData > 0) {
            CustomModelDataComponent customModelDataComponent = meta.getCustomModelDataComponent();
            customModelDataComponent.setFloats(List.of((float) customModelData));
            meta.setCustomModelDataComponent(customModelDataComponent);
        }
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private FileConfiguration loadBundledConfig() {
        try (InputStream inputStream = plugin.getResource("config.yml")) {
            if (inputStream == null) {
                return new YamlConfiguration();
            }
            return YamlConfiguration.loadConfiguration(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        } catch (Exception e) {
            plugin.getLogger().warning("Could not load bundled config defaults: " + e.getMessage());
            return new YamlConfiguration();
        }
    }

    private String string(String path, String fallback) {
        String value = config.getString(path, fallback);
        return value == null ? fallback : value;
    }

    private boolean bool(String path, boolean fallback) {
        if (config.contains(path)) {
            return config.getBoolean(path, fallback);
        }
        return defaultConfig.getBoolean(path, fallback);
    }

    private ConfigurationSection section(String path) {
        ConfigurationSection section = config.getConfigurationSection(path);
        return section == null ? defaultConfig.getConfigurationSection(path) : section;
    }

    private GuiControlSettings control(String path, int inventorySize, int fallbackSlot, Material fallbackMaterial,
                                       String fallbackName, List<String> fallbackLore) {
        return new GuiControlSettings(
                slot(path + ".slot", fallbackSlot, inventorySize),
                button(path, fallbackMaterial, fallbackName, fallbackLore)
        );
    }

    private GuiButtonSettings button(String path, Material fallbackMaterial, String fallbackName,
                                     List<String> fallbackLore) {
        return new GuiButtonSettings(
                material(path + ".material", fallbackMaterial),
                stringWithDefault(path + ".name", fallbackName),
                stringList(path + ".lore", fallbackLore)
        );
    }

    private int inventorySize(String path, int fallback) {
        int value = intWithDefault(path, fallback);
        value = Math.max(9, Math.min(54, value));
        return Math.max(9, Math.min(54, ((value + 8) / 9) * 9));
    }

    private int slot(String path, int fallback, int inventorySize) {
        int value = intWithDefault(path, fallback);
        return value >= 0 && value < inventorySize ? value : -1;
    }

    private List<Integer> slotList(String path, List<Integer> fallback, int inventorySize) {
        FileConfiguration source = config.contains(path) ? config : defaultConfig;
        List<String> raw = new ArrayList<>();
        List<?> rawList = source.getList(path);
        if (rawList != null) {
            rawList.forEach(value -> raw.add(String.valueOf(value)));
        } else {
            String value = source.getString(path, "");
            if (value != null && !value.isBlank()) {
                raw.addAll(List.of(value.split(",")));
            }
        }
        List<Integer> slots = parseSlots(raw, inventorySize);
        if (slots.isEmpty()) {
            slots = fallback.stream()
                    .filter(slot -> slot >= 0 && slot < inventorySize)
                    .distinct()
                    .toList();
        }
        return slots.isEmpty() ? List.of(0) : List.copyOf(slots);
    }

    private List<Integer> parseSlots(List<String> raw, int inventorySize) {
        List<Integer> slots = new ArrayList<>();
        for (String value : raw) {
            for (String token : value.split(",")) {
                String normalized = token.trim();
                if (normalized.isBlank()) {
                    continue;
                }
                int dash = normalized.indexOf('-');
                if (dash > 0) {
                    int start = positiveOrZero(normalized.substring(0, dash));
                    int end = positiveOrZero(normalized.substring(dash + 1));
                    if (start <= end) {
                        for (int slot = start; slot <= end; slot++) {
                            addSlot(slots, slot, inventorySize);
                        }
                    }
                    continue;
                }
                addSlot(slots, positiveOrZero(normalized), inventorySize);
            }
        }
        return slots;
    }

    private void addSlot(List<Integer> slots, int slot, int inventorySize) {
        if (slot >= 0 && slot < inventorySize && !slots.contains(slot)) {
            slots.add(slot);
        }
    }

    private List<Integer> range(int start, int end) {
        List<Integer> slots = new ArrayList<>();
        for (int slot = start; slot <= end; slot++) {
            slots.add(slot);
        }
        return slots;
    }

    private Material material(String path, Material fallback) {
        String value = config.contains(path) ? config.getString(path) : defaultConfig.getString(path);
        return matchMaterial(value, fallback);
    }

    private Material matchMaterial(String value, Material fallback) {
        Material material = Material.matchMaterial(value == null ? "" : value);
        return material == null ? fallback : material;
    }

    private double nonNegative(double value) {
        return Double.isFinite(value) && value >= 0.0D ? value : 0.0D;
    }

    private int positiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int positiveOrZero(String value) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= 0 ? parsed : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private int intWithDefault(String path, int fallback) {
        if (config.contains(path)) {
            return config.getInt(path, fallback);
        }
        return defaultConfig.getInt(path, fallback);
    }

    private double doubleWithDefault(String path, double fallback) {
        if (config.contains(path)) {
            return config.getDouble(path, fallback);
        }
        return defaultConfig.getDouble(path, fallback);
    }

    private String stringWithDefault(String path, String fallback) {
        String value = config.contains(path) ? config.getString(path) : defaultConfig.getString(path);
        return value == null || value.isBlank() ? fallback : value;
    }

    private List<String> stringList(String path, List<String> fallback) {
        FileConfiguration source = config.contains(path) ? config : defaultConfig;
        List<String> lines = source.getStringList(path);
        return lines.isEmpty() ? fallback : List.copyOf(lines);
    }

    private double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private int boundedInt(String path, int fallback, int min, int max) {
        return Math.max(min, Math.min(max, config.getInt(path, fallback)));
    }

    private double boundedDouble(String path, double fallback, double min, double max) {
        return clamp(config.getDouble(path, fallback), min, max);
    }

    private long safeMultiply(long value, long multiplier) {
        if (value > Long.MAX_VALUE / multiplier) {
            return Long.MAX_VALUE;
        }
        return value * multiplier;
    }

    private String normalizeId(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
    }

    public record ParticleSettings(
            boolean enabled,
            Particle particle,
            int count,
            double offsetX,
            double offsetY,
            double offsetZ,
            double speed,
            double yOffset
    ) {
        public boolean shouldSpawn() {
            return enabled && count > 0;
        }
    }

    public record ShopGuiSettings(
            int size,
            List<Integer> spawnerSlots,
            GuiControlSettings previous,
            GuiControlSettings refresh,
            GuiControlSettings next,
            GuiControlSettings empty
    ) {
    }

    public record SpawnerGuiSettings(
            int size,
            List<Integer> dropSlots,
            GuiControlSettings previous,
            GuiControlSettings storageUpgrade,
            GuiButtonSettings storageMaxed,
            GuiControlSettings speedUpgrade,
            GuiButtonSettings speedMaxed,
            GuiControlSettings rangeUpgrade,
            GuiButtonSettings rangeMaxed,
            GuiControlSettings stackPermit,
            GuiControlSettings collectUpgrade,
            GuiButtonSettings collectMaxed,
            GuiControlSettings collectAll,
            GuiControlSettings status,
            boolean statusUsesCosmeticIcon,
            GuiControlSettings dumpAll,
            GuiControlSettings cosmeticUpgrade,
            GuiButtonSettings cosmeticMaxed,
            GuiControlSettings next
    ) {
    }

    public record HologramSettings(boolean enabled, int minTier, double yOffset, List<String> lines) {
        public HologramSettings {
            minTier = Math.max(1, minTier);
            yOffset = Double.isFinite(yOffset) ? yOffset : 1.65D;
            lines = lines == null ? List.of() : List.copyOf(lines);
        }
    }

    public record GuiControlSettings(int slot, GuiButtonSettings button) {
        public boolean visible() {
            return slot >= 0;
        }
    }

    public record GuiButtonSettings(Material material, String name, List<String> lore) {
        public GuiButtonSettings {
            material = material == null || material.isAir() ? Material.STONE : material;
            name = name == null || name.isBlank() ? "&fButton" : name;
            lore = lore == null ? List.of() : List.copyOf(lore);
        }
    }
}
