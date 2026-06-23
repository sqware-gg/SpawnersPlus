package dev.spawnersplus.gui;

import dev.spawnersplus.config.SpawnersPlusConfig.ShopGuiSettings;
import dev.spawnersplus.config.SpawnersPlusConfig.SpawnerGuiSettings;
import dev.spawnersplus.spawner.PlacedSpawner;
import dev.spawnersplus.spawner.SpawnerActionResult;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpawnerService;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

public final class SpawnerMenuListener implements Listener {
    private final SpawnerService service;
    private final SpawnersGui gui;

    public SpawnerMenuListener(SpawnerService service, SpawnersGui gui) {
        this.service = service;
        this.gui = gui;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!(topInventory.getHolder() instanceof SpawnerMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getRawSlot() < 0 || event.getRawSlot() >= topInventory.getSize()) {
            return;
        }
        int slot = event.getRawSlot();
        if (holder.type() == MenuType.SHOP) {
            handleShop(player, holder, slot);
        } else {
            handleSpawner(player, holder, slot, event.isRightClick(), event.isShiftClick());
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SpawnerMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleShop(Player player, SpawnerMenuHolder holder, int slot) {
        if (!service.config().shopEnabled()) {
            player.closeInventory();
            service.send(player, "shop-disabled", Map.of());
            return;
        }
        String spawnerId = holder.mappedValue(slot);
        if (spawnerId != null) {
            if (!player.hasPermission("spawnersplus.buy")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerDefinition definition = service.spawner(spawnerId);
            if (definition == null) {
                service.send(player, "invalid-spawner", Map.of());
                return;
            }
            service.send(player, service.buySpawner(player, definition, 1));
            return;
        }
        ShopGuiSettings settings = service.config().shopGui();
        if (slot == settings.previous().slot() && holder.page() > 0) {
            gui.openShop(player, holder.page() - 1);
        } else if (slot == settings.refresh().slot()) {
            gui.openShop(player, holder.page());
        } else if (slot == settings.next().slot()) {
            gui.openShop(player, holder.page() + 1);
        }
    }

    private void handleSpawner(Player player, SpawnerMenuHolder holder, int slot, boolean rightClick, boolean shiftClick) {
        PlacedSpawner placed = service.placedSpawner(holder.location()).orElse(null);
        if (placed == null) {
            player.closeInventory();
            return;
        }
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            player.closeInventory();
            return;
        }
        if (!player.hasPermission("spawnersplus.use")) {
            service.send(player, "no-permission", Map.of());
            player.closeInventory();
            return;
        }
        String dropId = holder.mappedValue(slot);
        if (dropId != null) {
            if (definition.drop(dropId) == null) {
                player.closeInventory();
                return;
            }
            int amount = rightClick || shiftClick ? Integer.MAX_VALUE : definition.drop(dropId).item().getMaxStackSize();
            SpawnerActionResult result = service.collectDrop(player, placed, definition, dropId, amount);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
            return;
        }
        SpawnerGuiSettings settings = service.config().spawnerGui();
        if (slot == settings.previous().slot() && holder.page() > 0) {
            gui.openSpawner(player, holder.location(), holder.page() - 1);
        } else if (slot == settings.storageUpgrade().slot()) {
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.buyStorageUpgrade(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.speedUpgrade().slot()) {
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.buySpeedUpgrade(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.rangeUpgrade().slot()) {
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.buyRangeUpgrade(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.stackPermit().slot()) {
            service.send(player, "stack-permit-info", service.spawnerPlaceholders(definition, placed));
        } else if (slot == settings.collectUpgrade().slot()) {
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.buyCollectUpgrade(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.collectAll().slot()) {
            SpawnerActionResult result = service.collectAll(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.dumpAll().slot()) {
            if (!player.hasPermission("spawnersplus.dump")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.dumpAll(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.cosmeticUpgrade().slot()) {
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            SpawnerActionResult result = service.buyCosmeticUpgrade(player, placed, definition);
            service.send(player, result);
            gui.openSpawner(player, holder.location(), holder.page());
        } else if (slot == settings.next().slot()) {
            gui.openSpawner(player, holder.location(), holder.page() + 1);
        }
    }
}
