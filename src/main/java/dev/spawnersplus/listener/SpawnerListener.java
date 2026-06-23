package dev.spawnersplus.listener;

import dev.spawnersplus.gui.SpawnersGui;
import dev.spawnersplus.spawner.PlacedSpawner;
import dev.spawnersplus.spawner.SpawnerActionResult;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpawnerItemData;
import dev.spawnersplus.spawner.SpawnerService;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class SpawnerListener implements Listener {
    private final SpawnerService service;
    private final SpawnersGui gui;

    public SpawnerListener(SpawnerService service, SpawnersGui gui) {
        this.service = service;
        this.gui = gui;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItemInHand();
        service.spawnerItemData(item).ifPresent(itemData -> {
            SpawnerDefinition definition = service.spawner(itemData.spawnerId());
            if (definition == null) {
                event.setCancelled(true);
                service.send(player, "invalid-spawner", Map.of());
                return;
            }
            if (!player.hasPermission("spawnersplus.place")) {
                event.setCancelled(true);
                service.send(player, "no-permission", Map.of());
                return;
            }
            service.send(player, service.placeSpawner(event.getBlockPlaced(), player, definition, itemData));
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        PlacedSpawner placed = service.placedSpawner(block).orElse(null);
        if (placed == null) {
            return;
        }
        Player player = event.getPlayer();
        boolean owner = placed.owner() != null && placed.owner().equals(player.getUniqueId());
        if (!owner && !player.hasPermission("spawnersplus.admin")) {
            event.setCancelled(true);
            service.send(player, "break-denied", Map.of());
            return;
        }
        if (!player.hasPermission("spawnersplus.break") && !player.hasPermission("spawnersplus.admin")) {
            event.setCancelled(true);
            service.send(player, "break-denied", Map.of());
            return;
        }
        if (service.config().requireEmptyStorageToBreak() && placed.totalStored() > 0) {
            event.setCancelled(true);
            service.send(player, "storage-not-empty", Map.of());
            return;
        }
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            event.setCancelled(true);
            service.send(player, "invalid-spawner", Map.of());
            return;
        }
        service.removeSpawner(placed.location());
        event.setDropItems(false);
        if (!service.config().dropExperienceOnBreak()) {
            event.setExpToDrop(0);
        }
        service.dropSpawnerBreakLoot(block, placed, definition);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        PlacedSpawner placed = service.placedSpawner(block).orElse(null);
        if (placed == null) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        event.setCancelled(true);
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            service.send(player, "invalid-spawner", Map.of());
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        String itemType = service.spawnerItemType(hand).orElse("");
        if (player.isSneaking() && itemType.equals(definition.id())) {
            if (!player.hasPermission("spawnersplus.place")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            if (!player.hasPermission("spawnersplus.upgrade")) {
                service.send(player, "no-permission", Map.of());
                return;
            }
            if (service.isBundledSpawnerItem(hand)) {
                service.send(player, "place-upgraded-first", Map.of());
                return;
            }
            int before = placed.stackSize();
            SpawnerActionResult result = service.stackSpawner(player, placed, definition, hand.getAmount());
            service.send(player, result);
            if (result.success()) {
                hand.setAmount(hand.getAmount() - (placed.stackSize() - before));
            }
            return;
        }
        if (!player.hasPermission("spawnersplus.use")) {
            service.send(player, "no-permission", Map.of());
            return;
        }
        if (!service.canManage(player, placed)) {
            service.send(player, "not-owner", Map.of());
            return;
        }
        gui.openSpawner(player, placed.location(), 0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawnerSpawn(SpawnerSpawnEvent event) {
        if (event.getSpawner() == null) {
            return;
        }
        if (service.placedSpawner(event.getSpawner().getBlock()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        service.hardenTrackedSpawnerBlocksInChunk(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> service.placedSpawner(block).isPresent());
    }
}
