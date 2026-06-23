package dev.spawnersplus.spawner;

import dev.spawnersplus.config.SpawnersPlusConfig;
import dev.spawnersplus.config.SpawnersPlusConfig.HologramSettings;
import dev.spawnersplus.config.SpawnersPlusConfig.ParticleSettings;
import dev.spawnersplus.economy.EconomyService;
import dev.spawnersplus.util.DurationFormatter;
import dev.spawnersplus.util.InventoryUtil;
import dev.spawnersplus.util.MaterialNames;
import dev.spawnersplus.util.Text;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class SpawnerService {
    private final JavaPlugin plugin;
    private final SpawnersPlusConfig config;
    private final SpawnerDataStore dataStore;
    private final EconomyService economyService;
    private final NamespacedKey spawnerItemMarkerKey;
    private final NamespacedKey spawnerItemKey;
    private final NamespacedKey spawnerItemVersionKey;
    private final NamespacedKey spawnerItemStackKey;
    private final NamespacedKey spawnerItemStorageTierKey;
    private final NamespacedKey spawnerItemSpeedTierKey;
    private final NamespacedKey spawnerItemRangeTierKey;
    private final NamespacedKey spawnerItemCollectTierKey;
    private final NamespacedKey spawnerItemCosmeticTierKey;
    private final NamespacedKey spawnerItemLifetimeDropsKey;
    private final NamespacedKey hologramMarkerKey;
    private final Map<LocationKey, UUID> hologramEntities = new LinkedHashMap<>();
    private BukkitTask generationTask;
    private BukkitTask saveTask;

    public SpawnerService(JavaPlugin plugin, SpawnersPlusConfig config, SpawnerDataStore dataStore,
                          EconomyService economyService) {
        this.plugin = plugin;
        this.config = config;
        this.dataStore = dataStore;
        this.economyService = economyService;
        this.spawnerItemMarkerKey = new NamespacedKey(plugin, "spawner_item");
        this.spawnerItemKey = new NamespacedKey(plugin, "spawner_type");
        this.spawnerItemVersionKey = new NamespacedKey(plugin, "spawner_item_version");
        this.spawnerItemStackKey = new NamespacedKey(plugin, "spawner_stack");
        this.spawnerItemStorageTierKey = new NamespacedKey(plugin, "spawner_storage_tier");
        this.spawnerItemSpeedTierKey = new NamespacedKey(plugin, "spawner_speed_tier");
        this.spawnerItemRangeTierKey = new NamespacedKey(plugin, "spawner_range_tier");
        this.spawnerItemCollectTierKey = new NamespacedKey(plugin, "spawner_collect_tier");
        this.spawnerItemCosmeticTierKey = new NamespacedKey(plugin, "spawner_cosmetic_tier");
        this.spawnerItemLifetimeDropsKey = new NamespacedKey(plugin, "spawner_lifetime_drops");
        this.hologramMarkerKey = new NamespacedKey(plugin, "spawner_hologram");
    }

    public void start() {
        stopTasks();
        hardenLoadedTrackedSpawnerBlocks();
        generationTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGeneration,
                config.generationTickIntervalTicks(), config.generationTickIntervalTicks());
        saveTask = Bukkit.getScheduler().runTaskTimer(plugin, dataStore::save,
                config.saveIntervalTicks(), config.saveIntervalTicks());
    }

    public void stop() {
        stopTasks();
        removeAllHolograms();
        dataStore.save();
    }

    public void reload() {
        stopTasks();
        removeAllHolograms();
        config.reload();
        dataStore.reload();
        economyService.refresh();
        start();
    }

    public boolean save() {
        return dataStore.save();
    }

    public SpawnersPlusConfig config() {
        return config;
    }

    public Collection<SpawnerDefinition> spawners() {
        return config.spawners();
    }

    public List<String> spawnerIds() {
        return config.spawnerIds();
    }

    public SpawnerDefinition spawner(String id) {
        return config.spawner(id);
    }

    public int placedCount() {
        return dataStore.placedCount();
    }

    public String economyName() {
        return economyService.providerName();
    }

    public Optional<PlacedSpawner> placedSpawner(Block block) {
        return placedSpawner(LocationKey.from(block));
    }

    public Optional<PlacedSpawner> placedSpawner(LocationKey location) {
        return dataStore.spawnerAt(location);
    }

    public void hardenLoadedTrackedSpawnerBlocks() {
        for (PlacedSpawner placed : dataStore.spawners()) {
            World world = Bukkit.getWorld(placed.location().world());
            if (world == null || !world.isChunkLoaded(placed.location().x() >> 4, placed.location().z() >> 4)) {
                continue;
            }
            hardenTrackedBlock(world.getBlockAt(placed.location().x(), placed.location().y(), placed.location().z()), placed);
        }
    }

    public void hardenTrackedSpawnerBlocksInChunk(World world, int chunkX, int chunkZ) {
        for (PlacedSpawner placed : dataStore.spawnersInChunk(world.getName(), chunkX, chunkZ)) {
            hardenTrackedBlock(world.getBlockAt(placed.location().x(), placed.location().y(), placed.location().z()), placed);
        }
    }

    public ItemStack createSpawnerItem(SpawnerDefinition definition, int amount) {
        ItemStack item = new ItemStack(config.itemMaterial(), Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.component(definition.itemName()));
            meta.lore(config.guiLore("spawner-item-lore").stream()
                    .map(line -> Text.render(line, spawnerPlaceholders(definition, 1, 0, 0, 0, 0, 0, 0L, 0)))
                    .map(Text::component)
                    .toList());
            meta.getPersistentDataContainer().set(spawnerItemMarkerKey, PersistentDataType.STRING, "spawnersplus");
            meta.getPersistentDataContainer().set(spawnerItemKey, PersistentDataType.STRING, definition.id());
            meta.getPersistentDataContainer().set(spawnerItemVersionKey, PersistentDataType.INTEGER, 1);
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createSpawnerItem(SpawnerDefinition definition, PlacedSpawner placed) {
        if (placed.stackSize() == 1 && placed.storageTier() == 0 && placed.speedTier() == 0
                && placed.rangeTier() == 0 && placed.collectTier() == 0 && placed.cosmeticTier() == 0
                && placed.lifetimeDrops() == 0L) {
            return createSpawnerItem(definition, 1);
        }
        ItemStack item = new ItemStack(config.itemMaterial(), 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.component(definition.itemName()));
            meta.lore(config.guiLore("spawner-item-lore").stream()
                    .map(line -> Text.render(line, spawnerPlaceholders(definition, placed)))
                    .map(Text::component)
                    .toList());
            meta.getPersistentDataContainer().set(spawnerItemMarkerKey, PersistentDataType.STRING, "spawnersplus");
            meta.getPersistentDataContainer().set(spawnerItemKey, PersistentDataType.STRING, definition.id());
            meta.getPersistentDataContainer().set(spawnerItemVersionKey, PersistentDataType.INTEGER, 2);
            meta.getPersistentDataContainer().set(spawnerItemStackKey, PersistentDataType.INTEGER, placed.stackSize());
            meta.getPersistentDataContainer().set(spawnerItemStorageTierKey, PersistentDataType.INTEGER, placed.storageTier());
            meta.getPersistentDataContainer().set(spawnerItemSpeedTierKey, PersistentDataType.INTEGER, placed.speedTier());
            meta.getPersistentDataContainer().set(spawnerItemRangeTierKey, PersistentDataType.INTEGER, placed.rangeTier());
            meta.getPersistentDataContainer().set(spawnerItemCollectTierKey, PersistentDataType.INTEGER, placed.collectTier());
            meta.getPersistentDataContainer().set(spawnerItemCosmeticTierKey, PersistentDataType.INTEGER, placed.cosmeticTier());
            meta.getPersistentDataContainer().set(spawnerItemLifetimeDropsKey, PersistentDataType.LONG, placed.lifetimeDrops());
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    public Optional<String> spawnerItemType(ItemStack item) {
        return spawnerItemData(item).map(SpawnerItemData::spawnerId);
    }

    public Optional<SpawnerItemData> spawnerItemData(ItemStack item) {
        if (InventoryUtil.isEmpty(item) || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }
        String type = meta.getPersistentDataContainer().get(spawnerItemKey, PersistentDataType.STRING);
        if (type != null && !type.isBlank()) {
            Integer stack = meta.getPersistentDataContainer().get(spawnerItemStackKey, PersistentDataType.INTEGER);
            Integer storageTier = meta.getPersistentDataContainer().get(spawnerItemStorageTierKey, PersistentDataType.INTEGER);
            Integer speedTier = meta.getPersistentDataContainer().get(spawnerItemSpeedTierKey, PersistentDataType.INTEGER);
            Integer rangeTier = meta.getPersistentDataContainer().get(spawnerItemRangeTierKey, PersistentDataType.INTEGER);
            Integer collectTier = meta.getPersistentDataContainer().get(spawnerItemCollectTierKey, PersistentDataType.INTEGER);
            Integer cosmeticTier = meta.getPersistentDataContainer().get(spawnerItemCosmeticTierKey, PersistentDataType.INTEGER);
            Long lifetimeDrops = meta.getPersistentDataContainer().get(spawnerItemLifetimeDropsKey, PersistentDataType.LONG);
            return Optional.of(new SpawnerItemData(type,
                    stack == null ? 1 : stack,
                    storageTier == null ? 0 : storageTier,
                    speedTier == null ? 0 : speedTier,
                    rangeTier == null ? 0 : rangeTier,
                    collectTier == null ? 0 : collectTier,
                    cosmeticTier == null ? 0 : cosmeticTier,
                    lifetimeDrops == null ? 0L : lifetimeDrops));
        }
        String marker = meta.getPersistentDataContainer().get(spawnerItemMarkerKey, PersistentDataType.STRING);
        if (marker != null && !marker.isBlank()) {
            plugin.getLogger().warning("Ignoring Spawners+ item without spawner_type metadata.");
        }
        return Optional.empty();
    }

    public boolean isBundledSpawnerItem(ItemStack item) {
        return spawnerItemData(item)
                .map(data -> data.stackSize() > 1 || data.storageTier() > 0
                        || data.speedTier() > 0 || data.rangeTier() > 0 || data.collectTier() > 0
                        || data.cosmeticTier() > 0 || data.lifetimeDrops() > 0L)
                .orElse(false);
    }

    public SpawnerActionResult buySpawner(Player player, SpawnerDefinition definition, int amount) {
        if (!config.shopEnabled()) {
            return SpawnerActionResult.failure("shop-disabled", Map.of());
        }
        if (amount <= 0) {
            return SpawnerActionResult.failure("invalid-amount", Map.of());
        }
        double totalCost = definition.shopCost() * amount;
        if (totalCost > 0.0D) {
            if (!economyService.available()) {
                return SpawnerActionResult.failure("economy-unavailable", Map.of());
            }
            if (!economyService.has(player, totalCost)) {
                return SpawnerActionResult.failure("not-enough-money", Map.of(
                        "cost", formatCost(totalCost),
                        "spawner", definition.displayName()
                ));
            }
            EconomyResponse response = economyService.withdraw(player, totalCost);
            if (!response.transactionSuccess()) {
                return SpawnerActionResult.failure("transaction-failed", Map.of(
                        "reason", response.errorMessage == null ? "" : response.errorMessage
                ));
            }
        }
        giveSpawnerItems(player, definition, amount);
        return SpawnerActionResult.success("bought", Map.of(
                "amount", Integer.toString(amount),
                "spawner", definition.displayName(),
                "cost", formatCost(totalCost)
        ));
    }

    public SpawnerActionResult giveSpawner(Player target, SpawnerDefinition definition, int amount) {
        if (amount <= 0) {
            return SpawnerActionResult.failure("invalid-amount", Map.of());
        }
        giveSpawnerItems(target, definition, amount);
        send(target, "received", Map.of(
                "amount", Integer.toString(amount),
                "spawner", definition.displayName()
        ));
        return SpawnerActionResult.success("given", Map.of(
                "amount", Integer.toString(amount),
                "spawner", definition.displayName(),
                "player", target.getName()
        ));
    }

    public SpawnerActionResult placeSpawner(Block block, Player owner, SpawnerDefinition definition) {
        return placeSpawner(block, owner, definition, new SpawnerItemData(definition.id(), 1, 0, 0, 0L));
    }

    public SpawnerActionResult placeSpawner(Block block, Player owner, SpawnerDefinition definition,
                                            SpawnerItemData itemData) {
        if (block.getType() != config.blockMaterial()) {
            block.setType(config.blockMaterial(), false);
        }
        prepareSpawnerBlock(block);
        int stack = Math.min(itemData.stackSize(), definition.maxStackSize());
        PlacedSpawner placed = new PlacedSpawner(LocationKey.from(block), definition.id(), owner.getUniqueId(), stack,
                itemData.storageTier(), itemData.speedTier(), itemData.rangeTier(), itemData.collectTier(),
                itemData.cosmeticTier(), System.currentTimeMillis(),
                itemData.lifetimeDrops(), Map.of());
        dataStore.setSpawner(placed);
        dataStore.save();
        return SpawnerActionResult.success("placed", Map.of("spawner", definition.displayName()));
    }

    public SpawnerActionResult setSpawnerBlock(Block block, SpawnerDefinition definition, UUID owner, int stackSize) {
        block.setType(config.blockMaterial(), false);
        prepareSpawnerBlock(block);
        int stack = Math.max(1, Math.min(stackSize, definition.maxStackSize()));
        PlacedSpawner placed = new PlacedSpawner(LocationKey.from(block), definition.id(), owner, stack,
                0, 0, 0, 0, 0, System.currentTimeMillis(), 0L, Map.of());
        dataStore.setSpawner(placed);
        dataStore.save();
        return SpawnerActionResult.success("block-set", Map.of(
                "spawner", definition.displayName(),
                "stack", Integer.toString(stack)
        ));
    }

    public SpawnerActionResult stackSpawner(Player player, PlacedSpawner placed, SpawnerDefinition definition, int amount) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        int stack = placed.stackSize();
        int next = Math.min(definition.maxStackSize(), stack + Math.max(1, amount));
        if (next <= stack) {
            return SpawnerActionResult.failure("stack-full", Map.of("spawner", definition.displayName()));
        }
        int added = next - stack;
        double permitCost = config.stackPermitCost(definition.spawnerClass()) * added;
        SpawnerActionResult payment = charge(player, permitCost, Map.of(
                "cost", formatCost(permitCost),
                "spawner", definition.displayName()
        ));
        if (!payment.success()) {
            return payment;
        }
        placed.setStackSize(next);
        dataStore.save();
        return SpawnerActionResult.success("stacked", Map.of(
                "amount", Integer.toString(added),
                "spawner", definition.displayName(),
                "stack", Integer.toString(next),
                "cost", formatCost(permitCost)
        ));
    }

    public SpawnerActionResult setStack(PlacedSpawner placed, SpawnerDefinition definition, int stackSize) {
        if (stackSize <= 0) {
            return SpawnerActionResult.failure("invalid-amount", Map.of());
        }
        int stack = Math.max(1, Math.min(stackSize, definition.maxStackSize()));
        placed.setStackSize(stack);
        dataStore.save();
        return SpawnerActionResult.success("set-stack", Map.of("stack", Integer.toString(stack)));
    }

    public Optional<PlacedSpawner> removeSpawner(LocationKey location) {
        Optional<PlacedSpawner> removed = dataStore.removeSpawner(location);
        removed.ifPresent(ignored -> {
            removeHologram(location);
            dataStore.save();
        });
        return removed;
    }

    public void dropSpawnerBreakLoot(Block block, PlacedSpawner placed, SpawnerDefinition definition) {
        Location location = block.getLocation().add(0.5D, 0.5D, 0.5D);
        if (config.dropStoredItemsOnBreak()) {
            dropStoredAt(location, placed, definition);
        }
        if (config.dropSpawnerItemsOnBreak()) {
            block.getWorld().dropItemNaturally(location, createSpawnerItem(definition, placed));
        }
    }

    public SpawnerActionResult collectDrop(Player player, PlacedSpawner placed, SpawnerDefinition definition,
                                           String dropId, int requestedAmount) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        DropDefinition drop = definition.drop(dropId);
        if (drop == null) {
            return SpawnerActionResult.failure("invalid-drop", Map.of("drop", dropId));
        }
        int available = placed.stored(dropId);
        if (available <= 0) {
            return SpawnerActionResult.failure("nothing-stored", Map.of());
        }
        int amount = Math.min(available, requestedAmount <= 0 ? available : requestedAmount);
        int moved = giveDrop(player, drop, amount);
        if (moved <= 0) {
            return SpawnerActionResult.failure("inventory-full", spawnerPlaceholders(definition, placed));
        }
        placed.setStored(dropId, available - moved);
        dataStore.save();
        playCosmeticCollectSound(player, placed);
        return SpawnerActionResult.success("collected", Map.of("amount", Integer.toString(moved)));
    }

    public SpawnerActionResult collectAll(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        if (placed.totalStored() <= 0) {
            return SpawnerActionResult.failure("nothing-stored", Map.of());
        }
        int moved = collectStoredDrops(player, placed, definition);
        if (moved <= 0) {
            return SpawnerActionResult.failure("inventory-full", spawnerPlaceholders(definition, placed));
        }
        dataStore.save();
        playCosmeticCollectSound(player, placed);
        return SpawnerActionResult.success("collected", Map.of("amount", Integer.toString(moved)));
    }

    public SpawnerActionResult dumpAll(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        if (placed.totalStored() <= 0) {
            return SpawnerActionResult.failure("nothing-stored", Map.of());
        }
        World world = Bukkit.getWorld(placed.location().world());
        if (world == null) {
            return SpawnerActionResult.failure("nothing-stored", Map.of());
        }
        Location location = new Location(world, placed.location().x() + 0.5D,
                placed.location().y() + 1.0D, placed.location().z() + 0.5D);
        int dumped = dropStoredAt(location, placed, definition, config.maxDumpStacks());
        dataStore.save();
        playCosmeticCollectSound(player, placed);
        return SpawnerActionResult.success("dumped", Map.of(
                "amount", Integer.toString(dumped),
                "remaining", Integer.toString(placed.totalStored())
        ));
    }

    public List<PlacedSpawner> ownedSpawners(Player player) {
        return placedSpawners("").stream()
                .filter(placed -> placed.owner() != null && placed.owner().equals(player.getUniqueId()))
                .sorted((first, second) -> first.location().compact().compareToIgnoreCase(second.location().compact()))
                .toList();
    }

    public boolean canRemoteCollect(Player player, PlacedSpawner placed) {
        if (!canManage(player, placed)) {
            return false;
        }
        if (placed.collectTier() >= 2) {
            return true;
        }
        if (placed.collectTier() >= 1) {
            return player.getWorld().getName().equals(placed.location().world());
        }
        return false;
    }

    public SpawnerActionResult collectRemote(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        if (!canRemoteCollect(player, placed)) {
            return SpawnerActionResult.failure("remote-collect-locked", spawnerPlaceholders(definition, placed));
        }
        if (placed.totalStored() <= 0) {
            return SpawnerActionResult.failure("nothing-stored", spawnerPlaceholders(definition, placed));
        }
        int moved = collectStoredDrops(player, placed, definition);
        if (moved <= 0) {
            return SpawnerActionResult.failure("inventory-full", spawnerPlaceholders(definition, placed));
        }
        dataStore.save();
        playCosmeticCollectSound(player, placed);
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        placeholders.put("amount", Integer.toString(moved));
        return SpawnerActionResult.success("remote-collected", placeholders);
    }

    public SpawnerActionResult collectAllRemote(Player player) {
        List<PlacedSpawner> owned = ownedSpawners(player);
        if (owned.isEmpty()) {
            return SpawnerActionResult.failure("remote-list-empty", Map.of());
        }
        int moved = 0;
        int spawners = 0;
        boolean hadStoredItems = false;
        boolean hadLockedStoredItems = false;
        for (PlacedSpawner placed : owned) {
            if (placed.totalStored() <= 0) {
                continue;
            }
            if (placed.collectTier() < 3) {
                hadLockedStoredItems = true;
                continue;
            }
            SpawnerDefinition definition = spawner(placed.spawnerId());
            if (definition == null) {
                continue;
            }
            hadStoredItems = true;
            int accepted = collectStoredDrops(player, placed, definition);
            if (accepted > 0) {
                moved += accepted;
                spawners++;
            }
        }
        if (moved <= 0) {
            if (hadStoredItems) {
                return SpawnerActionResult.failure("inventory-full", Map.of());
            }
            return SpawnerActionResult.failure(hadLockedStoredItems ? "remote-all-locked" : "nothing-stored", Map.of());
        }
        dataStore.save();
        player.playSound(player.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.6F, 1.2F);
        return SpawnerActionResult.success("remote-collected-all", Map.of(
                "amount", Integer.toString(moved),
                "spawners", Integer.toString(spawners)
        ));
    }

    public SpawnerActionResult buyStorageUpgrade(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        StorageUpgrade upgrade = config.nextStorageUpgrade(definition.spawnerClass(), placed.storageTier());
        if (upgrade == null) {
            return SpawnerActionResult.failure("upgrade-maxed", storageUpgradePlaceholders(definition, placed, null));
        }
        SpawnerActionResult payment = charge(player, upgrade.cost(), storageUpgradePlaceholders(definition, placed, upgrade));
        if (!payment.success()) {
            return payment;
        }
        placed.setStorageTier(upgrade.level());
        dataStore.save();
        return SpawnerActionResult.success("storage-upgraded", storageUpgradePlaceholders(definition, placed, upgrade));
    }

    public SpawnerActionResult buySpeedUpgrade(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        SpeedUpgrade upgrade = config.nextSpeedUpgrade(definition.spawnerClass(), placed.speedTier());
        if (upgrade == null) {
            return SpawnerActionResult.failure("upgrade-maxed", speedUpgradePlaceholders(definition, placed, null));
        }
        SpawnerActionResult payment = charge(player, upgrade.cost(), speedUpgradePlaceholders(definition, placed, upgrade));
        if (!payment.success()) {
            return payment;
        }
        placed.setSpeedTier(upgrade.level());
        dataStore.save();
        return SpawnerActionResult.success("speed-upgraded", speedUpgradePlaceholders(definition, placed, upgrade));
    }

    public SpawnerActionResult buyRangeUpgrade(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        RangeUpgrade upgrade = config.nextRangeUpgrade(definition.spawnerClass(), placed.rangeTier());
        if (upgrade == null) {
            return SpawnerActionResult.failure("upgrade-maxed", rangeUpgradePlaceholders(definition, placed, null));
        }
        SpawnerActionResult payment = charge(player, upgrade.cost(), rangeUpgradePlaceholders(definition, placed, upgrade));
        if (!payment.success()) {
            return payment;
        }
        placed.setRangeTier(upgrade.level());
        dataStore.save();
        return SpawnerActionResult.success("range-upgraded", rangeUpgradePlaceholders(definition, placed, upgrade));
    }

    public SpawnerActionResult buyCollectUpgrade(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        CollectUpgrade upgrade = config.nextCollectUpgrade(placed.collectTier());
        if (upgrade == null) {
            return SpawnerActionResult.failure("upgrade-maxed", collectUpgradePlaceholders(definition, placed, null));
        }
        SpawnerActionResult payment = charge(player, upgrade.cost(), collectUpgradePlaceholders(definition, placed, upgrade));
        if (!payment.success()) {
            return payment;
        }
        placed.setCollectTier(upgrade.level());
        dataStore.save();
        return SpawnerActionResult.success("collect-upgraded", collectUpgradePlaceholders(definition, placed, upgrade));
    }

    public SpawnerActionResult buyCosmeticUpgrade(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        if (!canManage(player, placed)) {
            return SpawnerActionResult.failure("not-owner", Map.of());
        }
        CosmeticUpgrade upgrade = config.nextCosmeticUpgrade(placed.cosmeticTier());
        if (upgrade == null) {
            return SpawnerActionResult.failure("upgrade-maxed", cosmeticUpgradePlaceholders(definition, placed, null));
        }
        if (placed.lifetimeDrops() < upgrade.requiredDrops()) {
            return SpawnerActionResult.failure("cosmetic-locked", cosmeticUpgradePlaceholders(definition, placed, upgrade));
        }
        SpawnerActionResult payment = charge(player, upgrade.cost(), cosmeticUpgradePlaceholders(definition, placed, upgrade));
        if (!payment.success()) {
            return payment;
        }
        placed.setCosmeticTier(upgrade.level());
        dataStore.save();
        return SpawnerActionResult.success("cosmetic-upgraded", cosmeticUpgradePlaceholders(definition, placed, upgrade));
    }

    public Map<String, String> spawnerPlaceholders(SpawnerDefinition definition, int stack, int stored) {
        return spawnerPlaceholders(definition, stack, 0, 0, 0, 0, 0, 0L, stored);
    }

    public Map<String, String> spawnerPlaceholders(SpawnerDefinition definition, int stack, int storageTier,
                                                   int speedTier, int rangeTier, int collectTier, int cosmeticTier,
                                                   long lifetimeDrops, int stored) {
        int safeStack = Math.max(1, stack);
        int capacity = capacity(definition, safeStack, storageTier);
        int safeStored = Math.max(0, stored);
        int remaining = Math.max(0, capacity - safeStored);
        int fillPercent = capacity <= 0 ? 0 : Math.min(100, (int) Math.floor((safeStored * 100.0D) / capacity));
        double storageMultiplier = config.storageMultiplier(definition.spawnerClass(), storageTier);
        double speedMultiplier = config.speedMultiplier(definition.spawnerClass(), speedTier);
        int range = config.playerRange(definition, rangeTier);
        StorageUpgrade nextStorage = config.nextStorageUpgrade(definition.spawnerClass(), storageTier);
        SpeedUpgrade nextSpeed = config.nextSpeedUpgrade(definition.spawnerClass(), speedTier);
        RangeUpgrade nextRange = config.nextRangeUpgrade(definition.spawnerClass(), rangeTier);
        CollectUpgrade collect = config.collectUpgrade(collectTier);
        CollectUpgrade nextCollect = config.nextCollectUpgrade(collectTier);
        CosmeticUpgrade cosmetic = config.cosmeticUpgrade(cosmeticTier);
        CosmeticUpgrade nextCosmetic = config.nextCosmeticUpgrade(cosmeticTier);
        long nextCosmeticRemainingDrops = nextCosmetic == null
                ? 0L
                : remainingDrops(lifetimeDrops, nextCosmetic.requiredDrops());
        double stackPermitCost = config.stackPermitCost(definition.spawnerClass());
        long intervalMillis = effectiveIntervalMillis(definition, speedTier);
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("spawner", definition.displayName());
        placeholders.put("spawner_id", definition.id());
        placeholders.put("class", definition.spawnerClass().displayName());
        placeholders.put("cost", formatCost(definition.shopCost()));
        placeholders.put("interval", DurationFormatter.compact(intervalMillis));
        placeholders.put("base_interval", DurationFormatter.compact(definition.generationIntervalMillis()));
        placeholders.put("range", Integer.toString(range));
        placeholders.put("base_range", Integer.toString(definition.playerRange()));
        placeholders.put("capacity", Integer.toString(capacity));
        placeholders.put("base_capacity", Integer.toString(capacity(definition, safeStack, 0)));
        placeholders.put("max_stack", Integer.toString(definition.maxStackSize()));
        placeholders.put("remaining", Integer.toString(remaining));
        placeholders.put("fill_percent", Integer.toString(fillPercent));
        placeholders.put("storage_state", safeStored >= capacity ? "full" : "available");
        placeholders.put("storage_tier", Integer.toString(storageTier));
        placeholders.put("storage_multiplier", formatMultiplier(storageMultiplier));
        placeholders.put("next_storage_tier", nextStorage == null ? "max" : Integer.toString(nextStorage.level()));
        placeholders.put("next_storage_cost", nextStorage == null ? "max" : formatCost(nextStorage.cost()));
        placeholders.put("next_storage_multiplier", nextStorage == null ? "max" : formatMultiplier(nextStorage.capacityMultiplier()));
        placeholders.put("speed_tier", Integer.toString(speedTier));
        placeholders.put("speed_multiplier", formatMultiplier(speedMultiplier));
        placeholders.put("next_speed_tier", nextSpeed == null ? "max" : Integer.toString(nextSpeed.level()));
        placeholders.put("next_speed_cost", nextSpeed == null ? "max" : formatCost(nextSpeed.cost()));
        placeholders.put("next_speed_multiplier", nextSpeed == null ? "max" : formatMultiplier(nextSpeed.speedMultiplier()));
        placeholders.put("next_speed_interval", nextSpeed == null ? "max"
                : DurationFormatter.compact(effectiveIntervalMillis(definition, nextSpeed.speedMultiplier())));
        placeholders.put("range_tier", Integer.toString(rangeTier));
        placeholders.put("next_range_tier", nextRange == null ? "max" : Integer.toString(nextRange.level()));
        placeholders.put("next_range_cost", nextRange == null ? "max" : formatCost(nextRange.cost()));
        placeholders.put("next_range", nextRange == null ? "max" : Integer.toString(nextRange.range()));
        placeholders.put("stack_permit_cost", formatCost(stackPermitCost));
        placeholders.put("stack_permit_total", formatCost(stackPermitCost * safeStack));
        placeholders.put("collect_tier", Integer.toString(collectTier));
        placeholders.put("collect", collect == null ? "At block only" : collect.displayName());
        placeholders.put("next_collect", nextCollect == null ? "max" : nextCollect.displayName());
        placeholders.put("next_collect_tier", nextCollect == null ? "max" : Integer.toString(nextCollect.level()));
        placeholders.put("next_collect_cost", nextCollect == null ? "max" : formatCost(nextCollect.cost()));
        placeholders.put("cosmetic_tier", Integer.toString(cosmeticTier));
        placeholders.put("cosmetic", cosmetic == null ? "None" : cosmetic.displayName());
        placeholders.put("next_cosmetic", nextCosmetic == null ? "max" : nextCosmetic.displayName());
        placeholders.put("next_cosmetic_cost", nextCosmetic == null ? "max" : formatCost(nextCosmetic.cost()));
        placeholders.put("next_cosmetic_required_drops",
                nextCosmetic == null ? "max" : Long.toString(nextCosmetic.requiredDrops()));
        placeholders.put("next_cosmetic_remaining_drops",
                nextCosmetic == null ? "0" : Long.toString(nextCosmeticRemainingDrops));
        placeholders.put("lifetime_drops", Long.toString(Math.max(0L, lifetimeDrops)));
        placeholders.put("next", DurationFormatter.compact(intervalMillis));
        placeholders.put("stack", Integer.toString(safeStack));
        placeholders.put("stored", Integer.toString(safeStored));
        return placeholders;
    }

    public Map<String, String> spawnerPlaceholders(SpawnerDefinition definition, PlacedSpawner placed) {
        int stored = placed.totalStored();
        int capacity = capacity(definition, placed);
        Map<String, String> placeholders = spawnerPlaceholders(definition, placed.stackSize(), placed.storageTier(),
                placed.speedTier(), placed.rangeTier(), placed.collectTier(), placed.cosmeticTier(),
                placed.lifetimeDrops(), stored);
        placeholders.put("location", placed.location().compact());
        placeholders.put("next", nextGeneration(definition, placed, stored, capacity));
        return placeholders;
    }

    public void send(CommandSender sender, SpawnerActionResult result) {
        send(sender, result.messageKey(), result.placeholders());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        String raw = config.message(key);
        String rendered = Text.render(raw, placeholders);
        for (String line : rendered.split("\\R", -1)) {
            if (line.isBlank()) {
                continue;
            }
            sender.sendMessage(Text.color(config.prefix() + line));
        }
    }

    private void tickGeneration() {
        long now = System.currentTimeMillis();
        boolean requireNearby = config.requireNearbyPlayer();
        int maxCycles = config.maxCyclesPerRun();
        ParticleSettings particles = config.generationParticles();
        Map<World, List<Location>> playerLocations = requireNearby ? playerLocationsByWorld() : Map.of();
        boolean removedAny = false;
        for (PlacedSpawner placed : dataStore.spawners()) {
            SpawnerDefinition definition = spawner(placed.spawnerId());
            if (definition == null) {
                continue;
            }
            World world = Bukkit.getWorld(placed.location().world());
            if (world == null) {
                continue;
            }
            if (!world.isChunkLoaded(placed.location().x() >> 4, placed.location().z() >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(placed.location().x(), placed.location().y(), placed.location().z());
            if (block.getType() != config.blockMaterial()) {
                removeHologram(placed.location());
                dataStore.removeSpawner(placed.location());
                removedAny = true;
                continue;
            }
            updateHologram(block, placed, definition);
            if (requireNearby && !hasNearbyPlayer(block, config.playerRange(definition, placed.rangeTier()), playerLocations)) {
                placed.setLastGeneratedMillis(now);
                continue;
            }
            long elapsed = now - placed.lastGeneratedMillis();
            long intervalMillis = effectiveIntervalMillis(definition, placed);
            if (elapsed < intervalMillis) {
                continue;
            }
            int cycles = (int) Math.min(maxCycles, elapsed / intervalMillis);
            if (cycles <= 0) {
                continue;
            }
            int capacity = capacity(definition, placed);
            int totalStored = placed.totalStored();
            if (totalStored >= capacity) {
                placed.setLastGeneratedMillis(now);
                continue;
            }
            boolean generated = false;
            for (int cycle = 0; cycle < cycles; cycle++) {
                int nextTotal = generateOnce(placed, definition, totalStored, capacity);
                generated = generated || nextTotal > totalStored;
                totalStored = nextTotal;
                if (totalStored >= capacity) {
                    break;
                }
            }
            placed.setLastGeneratedMillis(now);
            if (generated) {
                spawnGenerationParticles(block, particles);
                spawnCosmeticParticles(block, placed);
            }
        }
        if (removedAny) {
            dataStore.save();
        }
    }

    private int generateOnce(PlacedSpawner placed, SpawnerDefinition definition, int totalStored, int capacity) {
        for (int stackIndex = 0; stackIndex < placed.stackSize(); stackIndex++) {
            for (DropDefinition drop : definition.drops()) {
                if (totalStored >= capacity) {
                    return totalStored;
                }
                if (ThreadLocalRandom.current().nextDouble() > drop.chance()) {
                    continue;
                }
                int amount = randomAmount(drop);
                if (amount <= 0) {
                    continue;
                }
                int room = Math.max(0, capacity - totalStored);
                int accepted = Math.min(room, amount);
                if (accepted > 0) {
                    placed.setStored(drop.id(), placed.stored(drop.id()) + accepted);
                    placed.addLifetimeDrops(accepted);
                    totalStored += accepted;
                }
            }
        }
        return totalStored;
    }

    private int randomAmount(DropDefinition drop) {
        if (drop.maxAmount() <= drop.minAmount()) {
            return drop.minAmount();
        }
        return ThreadLocalRandom.current().nextInt(drop.minAmount(), drop.maxAmount() + 1);
    }

    private boolean hasNearbyPlayer(Block block, int range, Map<World, List<Location>> playerLocations) {
        List<Location> locations = playerLocations.get(block.getWorld());
        if (locations == null || locations.isEmpty()) {
            return false;
        }
        double rangeSquared = (double) range * range;
        double x = block.getX() + 0.5D;
        double y = block.getY() + 0.5D;
        double z = block.getZ() + 0.5D;
        for (Location location : locations) {
            double dx = location.getX() - x;
            double dy = location.getY() - y;
            double dz = location.getZ() - z;
            if ((dx * dx) + (dy * dy) + (dz * dz) <= rangeSquared) {
                return true;
            }
        }
        return false;
    }

    private Map<World, List<Location>> playerLocationsByWorld() {
        Map<World, List<Location>> locations = new LinkedHashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead()) {
                continue;
            }
            locations.computeIfAbsent(player.getWorld(), ignored -> new ArrayList<>()).add(player.getLocation());
        }
        return locations;
    }

    private void spawnGenerationParticles(Block block, ParticleSettings settings) {
        if (!settings.shouldSpawn()) {
            return;
        }
        block.getWorld().spawnParticle(
                settings.particle(),
                block.getX() + 0.5D,
                block.getY() + settings.yOffset(),
                block.getZ() + 0.5D,
                settings.count(),
                settings.offsetX(),
                settings.offsetY(),
                settings.offsetZ(),
                settings.speed()
        );
    }

    private void spawnCosmeticParticles(Block block, PlacedSpawner placed) {
        if (placed.cosmeticTier() < 2) {
            return;
        }
        Particle particle = switch (placed.cosmeticTier()) {
            case 2 -> Particle.HAPPY_VILLAGER;
            case 3 -> Particle.ENCHANT;
            case 4 -> Particle.END_ROD;
            default -> Particle.ELECTRIC_SPARK;
        };
        block.getWorld().spawnParticle(
                particle,
                block.getX() + 0.5D,
                block.getY() + 1.15D,
                block.getZ() + 0.5D,
                Math.min(10, 2 + placed.cosmeticTier()),
                0.35D,
                0.2D,
                0.35D,
                0.01D
        );
    }

    private void playCosmeticCollectSound(Player player, PlacedSpawner placed) {
        if (placed.cosmeticTier() < 3) {
            return;
        }
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.45F,
                Math.min(1.8F, 0.9F + (placed.cosmeticTier() * 0.1F)));
    }

    private void updateHologram(Block block, PlacedSpawner placed, SpawnerDefinition definition) {
        HologramSettings settings = config.hologramSettings();
        if (!settings.enabled() || placed.cosmeticTier() < settings.minTier()) {
            removeHologram(placed.location());
            return;
        }
        Location location = block.getLocation().add(0.5D, settings.yOffset(), 0.5D);
        TextDisplay display = cachedHologram(block.getWorld(), placed.location()).orElseGet(() -> {
            TextDisplay spawned = block.getWorld().spawn(location, TextDisplay.class);
            spawned.getPersistentDataContainer().set(hologramMarkerKey, PersistentDataType.STRING,
                    placed.location().compact());
            spawned.setBillboard(Display.Billboard.CENTER);
            spawned.setShadowed(true);
            spawned.setPersistent(false);
            hologramEntities.put(placed.location(), spawned.getUniqueId());
            return spawned;
        });
        display.teleport(location);
        Map<String, String> placeholders = spawnerPlaceholders(definition, placed);
        List<String> renderedLines = settings.lines().stream()
                .map(line -> Text.render(line, placeholders))
                .toList();
        String rendered = renderedLines.isEmpty() ? definition.displayName() : String.join("\n", renderedLines);
        display.text(Text.component(rendered));
    }

    private Optional<TextDisplay> cachedHologram(World world, LocationKey location) {
        UUID cachedId = hologramEntities.get(location);
        if (cachedId != null) {
            Entity entity = world.getEntity(cachedId);
            if (entity instanceof TextDisplay display && !display.isDead()) {
                return Optional.of(display);
            }
            hologramEntities.remove(location);
        }
        Optional<TextDisplay> found = findHologram(world, location);
        found.ifPresent(display -> hologramEntities.put(location, display.getUniqueId()));
        return found;
    }

    private Optional<TextDisplay> findHologram(World world, LocationKey location) {
        Location center = new Location(world, location.x() + 0.5D, location.y() + 1.5D, location.z() + 0.5D);
        for (Entity entity : world.getNearbyEntities(center, 1.0D, 2.0D, 1.0D)) {
            if (!(entity instanceof TextDisplay display)) {
                continue;
            }
            String marker = display.getPersistentDataContainer().get(hologramMarkerKey, PersistentDataType.STRING);
            if (location.compact().equals(marker)) {
                return Optional.of(display);
            }
        }
        return Optional.empty();
    }

    private void removeHologram(LocationKey location) {
        World world = Bukkit.getWorld(location.world());
        UUID cachedId = hologramEntities.remove(location);
        if (world == null || !world.isChunkLoaded(location.x() >> 4, location.z() >> 4)) {
            return;
        }
        if (cachedId != null) {
            Entity entity = world.getEntity(cachedId);
            if (entity instanceof TextDisplay) {
                entity.remove();
                return;
            }
        }
        findHologram(world, location).ifPresent(Entity::remove);
    }

    private void removeAllHolograms() {
        List<LocationKey> cachedLocations = new ArrayList<>(hologramEntities.keySet());
        for (LocationKey location : cachedLocations) {
            removeHologram(location);
        }
        for (PlacedSpawner placed : dataStore.spawners()) {
            removeHologram(placed.location());
        }
        hologramEntities.clear();
    }

    private int collectStoredDrops(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
        int moved = 0;
        for (DropDefinition drop : definition.drops()) {
            int available = placed.stored(drop.id());
            if (available <= 0) {
                continue;
            }
            int accepted = giveDrop(player, drop, available);
            if (accepted > 0) {
                placed.setStored(drop.id(), available - accepted);
                moved += accepted;
            }
        }
        return moved;
    }

    private int giveDrop(Player player, DropDefinition drop, int amount) {
        int remaining = amount;
        int moved = 0;
        while (remaining > 0) {
            int stackAmount = Math.min(drop.item().getMaxStackSize(), remaining);
            ItemStack item = drop.itemWithAmount(stackAmount);
            int leftover = InventoryUtil.give(player, item, config.dropOverflowItems());
            int accepted = stackAmount - leftover;
            if (accepted <= 0) {
                break;
            }
            moved += accepted;
            remaining -= accepted;
        }
        return moved;
    }

    private int dropStoredAt(Location location, PlacedSpawner placed, SpawnerDefinition definition) {
        return dropStoredAt(location, placed, definition, Integer.MAX_VALUE);
    }

    private int dropStoredAt(Location location, PlacedSpawner placed, SpawnerDefinition definition, int maxStacks) {
        int dropped = 0;
        int stacks = 0;
        for (DropDefinition drop : definition.drops()) {
            int remaining = placed.stored(drop.id());
            while (remaining > 0 && stacks < maxStacks) {
                int stackAmount = Math.min(drop.item().getMaxStackSize(), remaining);
                location.getWorld().dropItemNaturally(location, drop.itemWithAmount(stackAmount));
                remaining -= stackAmount;
                dropped += stackAmount;
                stacks++;
            }
            placed.setStored(drop.id(), remaining);
            if (stacks >= maxStacks) {
                break;
            }
        }
        return dropped;
    }

    private void giveSpawnerItems(Player target, SpawnerDefinition definition, int amount) {
        int remaining = amount;
        while (remaining > 0) {
            int stackAmount = Math.min(64, remaining);
            InventoryUtil.give(target, createSpawnerItem(definition, stackAmount), true);
            remaining -= stackAmount;
        }
    }

    private void prepareSpawnerBlock(Block block) {
        if (block.getType() != config.blockMaterial()) {
            return;
        }
        if (block.getState() instanceof CreatureSpawner spawner) {
            try {
                spawner.setMinSpawnDelay(Integer.MAX_VALUE);
                spawner.setMaxSpawnDelay(Integer.MAX_VALUE);
                spawner.setDelay(Integer.MAX_VALUE);
                spawner.setSpawnCount(0);
                spawner.setRequiredPlayerRange(0);
                spawner.update(true, false);
            } catch (IllegalArgumentException ignored) {
                spawner.update(true, false);
            }
        }
    }

    private void hardenTrackedBlock(Block block, PlacedSpawner placed) {
        if (block.getType() != config.blockMaterial()) {
            dataStore.removeSpawner(placed.location());
            removeHologram(placed.location());
            dataStore.save();
            return;
        }
        prepareSpawnerBlock(block);
        SpawnerDefinition definition = spawner(placed.spawnerId());
        if (definition != null) {
            updateHologram(block, placed, definition);
        }
    }

    public String materialName(DropDefinition drop) {
        return MaterialNames.display(drop.material());
    }

    public boolean canManage(Player player, PlacedSpawner placed) {
        return player.hasPermission("spawnersplus.admin")
                || placed.owner() == null
                || placed.owner().equals(player.getUniqueId());
    }

    private SpawnerActionResult charge(Player player, double cost, Map<String, String> placeholders) {
        if (cost <= 0.0D) {
            return SpawnerActionResult.success("paid", placeholders);
        }
        if (!economyService.available()) {
            return SpawnerActionResult.failure("economy-unavailable", placeholders);
        }
        if (!economyService.has(player, cost)) {
            return SpawnerActionResult.failure("not-enough-money", placeholders);
        }
        EconomyResponse response = economyService.withdraw(player, cost);
        if (!response.transactionSuccess()) {
            Map<String, String> failurePlaceholders = new LinkedHashMap<>(placeholders);
            failurePlaceholders.put("reason", response.errorMessage == null ? "" : response.errorMessage);
            return SpawnerActionResult.failure("transaction-failed", failurePlaceholders);
        }
        return SpawnerActionResult.success("paid", placeholders);
    }

    private Map<String, String> storageUpgradePlaceholders(SpawnerDefinition definition, PlacedSpawner placed,
                                                           StorageUpgrade upgrade) {
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        if (upgrade != null) {
            placeholders.put("cost", formatCost(upgrade.cost()));
            placeholders.put("upgrade_tier", Integer.toString(upgrade.level()));
            placeholders.put("upgrade_multiplier", formatMultiplier(upgrade.capacityMultiplier()));
            placeholders.put("upgrade_capacity", Integer.toString(capacity(definition, placed.stackSize(), upgrade.level())));
        }
        return placeholders;
    }

    private Map<String, String> speedUpgradePlaceholders(SpawnerDefinition definition, PlacedSpawner placed,
                                                         SpeedUpgrade upgrade) {
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        if (upgrade != null) {
            placeholders.put("cost", formatCost(upgrade.cost()));
            placeholders.put("upgrade_tier", Integer.toString(upgrade.level()));
            placeholders.put("upgrade_multiplier", formatMultiplier(upgrade.speedMultiplier()));
            placeholders.put("upgrade_interval", DurationFormatter.compact(effectiveIntervalMillis(definition,
                    upgrade.speedMultiplier())));
        }
        return placeholders;
    }

    private Map<String, String> rangeUpgradePlaceholders(SpawnerDefinition definition, PlacedSpawner placed,
                                                         RangeUpgrade upgrade) {
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        if (upgrade != null) {
            placeholders.put("cost", formatCost(upgrade.cost()));
            placeholders.put("upgrade_tier", Integer.toString(upgrade.level()));
            placeholders.put("upgrade_range", Integer.toString(upgrade.range()));
        }
        return placeholders;
    }

    private Map<String, String> collectUpgradePlaceholders(SpawnerDefinition definition, PlacedSpawner placed,
                                                           CollectUpgrade upgrade) {
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        if (upgrade != null) {
            placeholders.put("cost", formatCost(upgrade.cost()));
            placeholders.put("upgrade_tier", Integer.toString(upgrade.level()));
            placeholders.put("upgrade", upgrade.displayName());
        }
        return placeholders;
    }

    private Map<String, String> cosmeticUpgradePlaceholders(SpawnerDefinition definition, PlacedSpawner placed,
                                                            CosmeticUpgrade upgrade) {
        Map<String, String> placeholders = new LinkedHashMap<>(spawnerPlaceholders(definition, placed));
        if (upgrade != null) {
            placeholders.put("cost", formatCost(upgrade.cost()));
            placeholders.put("upgrade_tier", Integer.toString(upgrade.level()));
            placeholders.put("upgrade", upgrade.displayName());
            placeholders.put("required_drops", Long.toString(upgrade.requiredDrops()));
            placeholders.put("remaining_drops", Long.toString(remainingDrops(placed.lifetimeDrops(), upgrade.requiredDrops())));
        }
        return placeholders;
    }

    private String formatCost(double amount) {
        if (amount <= 0.0D) {
            return "free";
        }
        if (economyService.available()) {
            return economyService.format(amount);
        }
        return String.format("%,.0f %s", amount, config.currencyName());
    }

    private int capacity(SpawnerDefinition definition, int stack) {
        return capacity(definition, stack, 0);
    }

    private int capacity(SpawnerDefinition definition, PlacedSpawner placed) {
        return capacity(definition, placed.stackSize(), placed.storageTier());
    }

    private int capacity(SpawnerDefinition definition, int stack, int storageTier) {
        long baseCapacity = (long) definition.storageCapacity() * Math.max(1L, stack);
        double upgradedCapacity = baseCapacity * config.storageMultiplier(definition.spawnerClass(), storageTier);
        if (!Double.isFinite(upgradedCapacity) || upgradedCapacity >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) Math.floor(upgradedCapacity));
    }

    private long effectiveIntervalMillis(SpawnerDefinition definition, PlacedSpawner placed) {
        return effectiveIntervalMillis(definition, config.speedMultiplier(definition.spawnerClass(), placed.speedTier()));
    }

    private long effectiveIntervalMillis(SpawnerDefinition definition, int speedTier) {
        return effectiveIntervalMillis(definition, config.speedMultiplier(definition.spawnerClass(), speedTier));
    }

    private long effectiveIntervalMillis(SpawnerDefinition definition, double speedMultiplier) {
        double interval = definition.generationIntervalMillis() / Math.max(1.0D, speedMultiplier);
        if (!Double.isFinite(interval)) {
            return definition.generationIntervalMillis();
        }
        return Math.max(1000L, Math.round(interval));
    }

    private String formatMultiplier(double multiplier) {
        int percent = (int) Math.round((multiplier - 1.0D) * 100.0D);
        return percent <= 0 ? "+0%" : "+" + percent + "%";
    }

    private long remainingDrops(long current, long required) {
        return Math.max(0L, required - Math.max(0L, current));
    }

    private String nextGeneration(SpawnerDefinition definition, PlacedSpawner placed, int stored, int capacity) {
        if (stored >= capacity) {
            return "full";
        }
        long remaining = effectiveIntervalMillis(definition, placed) - (System.currentTimeMillis() - placed.lastGeneratedMillis());
        return remaining <= 0L ? "ready" : DurationFormatter.compact(remaining);
    }

    public List<PlacedSpawner> placedSpawners(String filterType) {
        List<PlacedSpawner> placed = new ArrayList<>(dataStore.spawners());
        if (filterType != null && !filterType.isBlank()) {
            SpawnerDefinition definition = spawner(filterType);
            String normalized = definition == null
                    ? filterType.toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-')
                    : definition.id();
            placed.removeIf(spawner -> !spawner.spawnerId().equals(normalized));
        }
        return placed;
    }

    private void stopTasks() {
        if (generationTask != null) {
            generationTask.cancel();
            generationTask = null;
        }
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
    }
}
