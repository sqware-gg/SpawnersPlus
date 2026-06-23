package dev.spawnersplus.gui;

import dev.spawnersplus.config.SpawnersPlusConfig.GuiButtonSettings;
import dev.spawnersplus.config.SpawnersPlusConfig.GuiControlSettings;
import dev.spawnersplus.config.SpawnersPlusConfig.ShopGuiSettings;
import dev.spawnersplus.config.SpawnersPlusConfig.SpawnerGuiSettings;
import dev.spawnersplus.spawner.DropDefinition;
import dev.spawnersplus.spawner.CollectUpgrade;
import dev.spawnersplus.spawner.CosmeticUpgrade;
import dev.spawnersplus.spawner.LocationKey;
import dev.spawnersplus.spawner.PlacedSpawner;
import dev.spawnersplus.spawner.RangeUpgrade;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpawnerService;
import dev.spawnersplus.spawner.SpeedUpgrade;
import dev.spawnersplus.spawner.StorageUpgrade;
import dev.spawnersplus.util.MaterialNames;
import dev.spawnersplus.util.Text;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class SpawnersGui {
    private final SpawnerService service;

    public SpawnersGui(SpawnerService service) {
        this.service = service;
    }

    public void openShop(Player player, int requestedPage) {
        if (!service.config().shopEnabled()) {
            service.send(player, "shop-disabled", Map.of());
            return;
        }
        List<SpawnerDefinition> spawners = service.spawners().stream()
                .sorted(Comparator.comparing(SpawnerDefinition::id))
                .toList();
        ShopGuiSettings settings = service.config().shopGui();
        int pageSize = Math.max(1, settings.spawnerSlots().size());
        int pages = Math.max(1, (int) Math.ceil(spawners.size() / (double) pageSize));
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        SpawnerMenuHolder holder = new SpawnerMenuHolder(MenuType.SHOP, page, null);
        Inventory inventory = Bukkit.createInventory(holder, settings.size(),
                Text.component(service.config().guiTitle("title-shop")));
        holder.attach(inventory);

        int start = page * pageSize;
        int end = Math.min(start + pageSize, spawners.size());
        for (int index = start; index < end; index++) {
            int slot = settings.spawnerSlots().get(index - start);
            if (slot >= inventory.getSize()) {
                continue;
            }
            SpawnerDefinition definition = spawners.get(index);
            inventory.setItem(slot, shopItem(definition));
            holder.map(slot, definition.id());
        }
        if (spawners.isEmpty()) {
            setControl(inventory, settings.empty(), Map.of(), Map.of());
        }

        Map<String, String> pagePlaceholders = pagePlaceholders(page, pages);
        if (page > 0) {
            setControl(inventory, settings.previous(), pagePlaceholders, Map.of());
        }
        setControl(inventory, settings.refresh(), pagePlaceholders, Map.of());
        if (page < pages - 1) {
            setControl(inventory, settings.next(), pagePlaceholders, Map.of());
        }
        player.openInventory(inventory);
    }

    public void openSpawner(Player player, LocationKey location, int requestedPage) {
        PlacedSpawner placed = service.placedSpawner(location).orElse(null);
        if (placed == null) {
            player.closeInventory();
            return;
        }
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            player.closeInventory();
            return;
        }
        List<DropDefinition> drops = definition.drops();
        SpawnerGuiSettings settings = service.config().spawnerGui();
        int pageSize = Math.max(1, settings.dropSlots().size());
        int pages = Math.max(1, (int) Math.ceil(drops.size() / (double) pageSize));
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        SpawnerMenuHolder holder = new SpawnerMenuHolder(MenuType.SPAWNER, page, location);
        Inventory inventory = Bukkit.createInventory(holder, settings.size(),
                Text.component(service.config().guiTitle("title-spawner")));
        holder.attach(inventory);

        int start = page * pageSize;
        int end = Math.min(start + pageSize, drops.size());
        for (int index = start; index < end; index++) {
            int slot = settings.dropSlots().get(index - start);
            if (slot >= inventory.getSize()) {
                continue;
            }
            DropDefinition drop = drops.get(index);
            inventory.setItem(slot, storedDropItem(definition, placed, drop));
            holder.map(slot, drop.id());
        }
        fillSpawnerControls(inventory, settings, definition, placed, page, pages);
        player.openInventory(inventory);
    }

    private void fillSpawnerControls(Inventory inventory, SpawnerGuiSettings settings, SpawnerDefinition definition,
                                     PlacedSpawner placed, int page, int pages) {
        Map<String, String> pagePlaceholders = pagePlaceholders(page, pages);
        Map<String, String> spawnerPlaceholders = service.spawnerPlaceholders(definition, placed);
        spawnerPlaceholders.putAll(pagePlaceholders);

        if (page > 0) {
            setControl(inventory, settings.previous(), pagePlaceholders, Map.of());
        }
        setControl(inventory, settings.storageUpgrade(), storageUpgradeItem(settings, definition, placed));
        setControl(inventory, settings.speedUpgrade(), speedUpgradeItem(settings, definition, placed));
        setControl(inventory, settings.rangeUpgrade(), rangeUpgradeItem(settings, definition, placed));
        setControl(inventory, settings.stackPermit(), spawnerPlaceholders, Map.of());
        setControl(inventory, settings.collectUpgrade(), collectUpgradeItem(settings, definition, placed));
        setControl(inventory, settings.collectAll(), spawnerPlaceholders, Map.of());
        setControl(inventory, settings.status(), statusItem(settings, definition, placed));
        setControl(inventory, settings.dumpAll(), spawnerPlaceholders, Map.of());
        setControl(inventory, settings.cosmeticUpgrade(), cosmeticUpgradeItem(settings, definition, placed));
        if (page < pages - 1) {
            setControl(inventory, settings.next(), pagePlaceholders, Map.of());
        }
    }

    private ItemStack shopItem(SpawnerDefinition definition) {
        List<String> lore = renderLore(service.config().guiLore("shop-spawner-lore"),
                service.spawnerPlaceholders(definition, 1, 0), Map.of("[description]", definition.description()));
        return icon(definition.icon(), definition.displayName(), lore);
    }

    private ItemStack statusItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        Map<String, String> placeholders = service.spawnerPlaceholders(definition, placed);
        List<String> lore = renderLore(settings.status().button().lore().isEmpty()
                        ? service.config().guiLore("status-lore")
                        : settings.status().button().lore(),
                placeholders, Map.of());
        CosmeticUpgrade cosmetic = service.config().cosmeticUpgrade(placed.cosmeticTier());
        Material material = settings.statusUsesCosmeticIcon() && cosmetic != null
                ? cosmetic.icon()
                : settings.status().button().material();
        return icon(material, Text.render(settings.status().button().name(), placeholders), lore);
    }

    private ItemStack storageUpgradeItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        StorageUpgrade next = service.config().nextStorageUpgrade(definition.spawnerClass(), placed.storageTier());
        GuiButtonSettings button = next == null ? settings.storageMaxed() : settings.storageUpgrade().button();
        List<String> templates = button.lore().isEmpty() ? service.config().guiLore("storage-upgrade-lore") : button.lore();
        List<String> lore = renderLore(templates,
                service.spawnerPlaceholders(definition, placed), Map.of());
        return icon(button.material(), Text.render(button.name(), service.spawnerPlaceholders(definition, placed)), lore);
    }

    private ItemStack speedUpgradeItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        SpeedUpgrade next = service.config().nextSpeedUpgrade(definition.spawnerClass(), placed.speedTier());
        GuiButtonSettings button = next == null ? settings.speedMaxed() : settings.speedUpgrade().button();
        List<String> templates = button.lore().isEmpty() ? service.config().guiLore("speed-upgrade-lore") : button.lore();
        List<String> lore = renderLore(templates,
                service.spawnerPlaceholders(definition, placed), Map.of());
        return icon(button.material(), Text.render(button.name(), service.spawnerPlaceholders(definition, placed)), lore);
    }

    private ItemStack rangeUpgradeItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        RangeUpgrade next = service.config().nextRangeUpgrade(definition.spawnerClass(), placed.rangeTier());
        GuiButtonSettings button = next == null ? settings.rangeMaxed() : settings.rangeUpgrade().button();
        List<String> templates = button.lore().isEmpty() ? service.config().guiLore("range-upgrade-lore") : button.lore();
        List<String> lore = renderLore(templates,
                service.spawnerPlaceholders(definition, placed), Map.of());
        return icon(button.material(), Text.render(button.name(), service.spawnerPlaceholders(definition, placed)), lore);
    }

    private ItemStack collectUpgradeItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        CollectUpgrade next = service.config().nextCollectUpgrade(placed.collectTier());
        GuiButtonSettings button = next == null ? settings.collectMaxed() : settings.collectUpgrade().button();
        List<String> templates = button.lore().isEmpty() ? service.config().guiLore("collect-upgrade-lore") : button.lore();
        List<String> lore = renderLore(templates,
                service.spawnerPlaceholders(definition, placed), Map.of());
        Material material = next == null ? button.material() : next.icon();
        return icon(material, Text.render(button.name(), service.spawnerPlaceholders(definition, placed)), lore);
    }

    private ItemStack cosmeticUpgradeItem(SpawnerGuiSettings settings, SpawnerDefinition definition, PlacedSpawner placed) {
        CosmeticUpgrade next = service.config().nextCosmeticUpgrade(placed.cosmeticTier());
        GuiButtonSettings button = next == null ? settings.cosmeticMaxed() : settings.cosmeticUpgrade().button();
        List<String> templates = button.lore().isEmpty() ? service.config().guiLore("cosmetic-upgrade-lore") : button.lore();
        List<String> lore = renderLore(templates,
                service.spawnerPlaceholders(definition, placed), Map.of());
        return icon(button.material(), Text.render(button.name(), service.spawnerPlaceholders(definition, placed)), lore);
    }

    private ItemStack storedDropItem(SpawnerDefinition definition, PlacedSpawner placed, DropDefinition drop) {
        int stored = placed.stored(drop.id());
        ItemStack item = drop.itemWithAmount(Math.max(1, Math.min(stored, drop.item().getMaxStackSize())));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.component(stored > 0 ? drop.displayName() : "&8" + drop.displayName()));
            Map<String, String> placeholders = service.spawnerPlaceholders(definition, placed);
            placeholders.put("drop", drop.displayName());
            placeholders.put("drop_id", drop.id());
            placeholders.put("stored", Integer.toString(stored));
            placeholders.put("material", MaterialNames.display(drop.material()));
            meta.lore(components(renderLore(service.config().guiLore("stored-drop-lore"), placeholders, Map.of())));
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> renderLore(List<String> templates, Map<String, String> placeholders,
                                    Map<String, List<String>> expansions) {
        return templates.stream()
                .flatMap(line -> {
                    List<String> expansion = expansions.get(line.trim());
                    if (expansion != null) {
                        return expansion.stream();
                    }
                    return List.of(Text.render(line, placeholders)).stream();
                })
                .toList();
    }

    private void setControl(Inventory inventory, GuiControlSettings control, Map<String, String> placeholders,
                            Map<String, List<String>> expansions) {
        if (control == null || !control.visible() || control.slot() >= inventory.getSize()) {
            return;
        }
        inventory.setItem(control.slot(), buttonItem(control.button(), placeholders, expansions));
    }

    private void setControl(Inventory inventory, GuiControlSettings control, ItemStack item) {
        if (control == null || !control.visible() || control.slot() >= inventory.getSize()) {
            return;
        }
        inventory.setItem(control.slot(), item);
    }

    private ItemStack buttonItem(GuiButtonSettings button, Map<String, String> placeholders,
                                 Map<String, List<String>> expansions) {
        return icon(button.material(), Text.render(button.name(), placeholders),
                renderLore(button.lore(), placeholders, expansions));
    }

    private Map<String, String> pagePlaceholders(int page, int pages) {
        return Map.of(
                "page", Integer.toString(page + 1),
                "pages", Integer.toString(pages),
                "previous_page", Integer.toString(Math.max(1, page)),
                "next_page", Integer.toString(Math.min(pages, page + 2))
        );
    }

    private ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material == null || material.isAir() ? Material.STONE : material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.component(name));
            meta.lore(components(lore));
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<Component> components(List<String> lore) {
        return lore.stream().map(Text::component).toList();
    }
}
