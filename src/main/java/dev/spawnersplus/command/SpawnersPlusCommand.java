package dev.spawnersplus.command;

import dev.spawnersplus.spawner.LocationKey;
import dev.spawnersplus.spawner.PlacedSpawner;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpawnerService;
import dev.spawnersplus.util.Text;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class SpawnersPlusCommand implements CommandExecutor, TabCompleter {
    private final SpawnerService service;

    public SpawnersPlusCommand(SpawnerService service) {
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("spawnersplus.admin")) {
            service.send(sender, "no-permission", Map.of());
            return true;
        }
        if (args.length == 0) {
            service.send(sender, "usage-admin", Map.of());
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "stats", "status" -> stats(sender);
            case "reload" -> {
                service.reload();
                service.send(sender, "reloaded", Map.of());
            }
            case "save" -> {
                service.send(sender, service.save() ? "saved" : "save-failed", Map.of());
            }
            case "give" -> give(sender, args);
            case "setblock" -> setBlock(sender, args);
            case "removeblock" -> removeBlock(sender);
            case "setstack" -> setStack(sender, args);
            case "list" -> list(sender, args);
            case "info" -> info(sender, args);
            default -> service.send(sender, "usage-admin", Map.of());
        }
        return true;
    }

    private void stats(CommandSender sender) {
        service.send(sender, "status", Map.of(
                "types", Integer.toString(service.spawners().size()),
                "placed", Integer.toString(service.placedCount()),
                "shop", service.config().shopEnabled() ? "enabled" : "disabled",
                "particles", service.config().generationParticles().shouldSpawn() ? "enabled" : "disabled",
                "economy", service.economyName()
        ));
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3 || args.length > 4) {
            service.send(sender, "usage-admin", Map.of());
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        SpawnerDefinition definition = service.spawner(args[2]);
        Integer amount = args.length == 4 ? positiveInt(args[3]) : 1;
        if (target == null) {
            service.send(sender, "invalid-player", Map.of());
            return;
        }
        if (definition == null) {
            service.send(sender, "invalid-spawner", Map.of());
            return;
        }
        if (amount == null) {
            service.send(sender, "invalid-amount", Map.of());
            return;
        }
        service.send(sender, service.giveSpawner(target, definition, amount));
    }

    private void setBlock(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        if (args.length < 2 || args.length > 3) {
            service.send(sender, "usage-admin", Map.of());
            return;
        }
        SpawnerDefinition definition = service.spawner(args[1]);
        Integer stack = args.length == 3 ? positiveInt(args[2]) : 1;
        if (definition == null) {
            service.send(sender, "invalid-spawner", Map.of());
            return;
        }
        if (stack == null) {
            service.send(sender, "invalid-amount", Map.of());
            return;
        }
        Block block = player.getTargetBlockExact(8);
        if (block == null || block.getType().isAir()) {
            service.send(sender, "no-target-block", Map.of());
            return;
        }
        service.send(sender, service.setSpawnerBlock(block, definition, player.getUniqueId(), stack));
    }

    private void removeBlock(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        Block block = player.getTargetBlockExact(8);
        if (block == null || block.getType().isAir()) {
            service.send(sender, "no-target-block", Map.of());
            return;
        }
        if (service.removeSpawner(LocationKey.from(block)).isEmpty()) {
            service.send(sender, "not-tracked", Map.of());
            return;
        }
        service.send(sender, "block-removed", Map.of());
    }

    private void setStack(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        if (args.length != 2) {
            service.send(sender, "usage-admin", Map.of());
            return;
        }
        Integer stack = positiveInt(args[1]);
        if (stack == null) {
            service.send(sender, "invalid-amount", Map.of());
            return;
        }
        Block block = player.getTargetBlockExact(8);
        if (block == null || block.getType().isAir()) {
            service.send(sender, "no-target-block", Map.of());
            return;
        }
        PlacedSpawner placed = service.placedSpawner(block).orElse(null);
        if (placed == null) {
            service.send(sender, "not-tracked", Map.of());
            return;
        }
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            service.send(sender, "invalid-spawner", Map.of());
            return;
        }
        service.send(sender, service.setStack(placed, definition, stack));
    }

    private void list(CommandSender sender, String[] args) {
        String filter = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!filter.isBlank() && service.spawner(filter) == null) {
            service.send(sender, "invalid-spawner", Map.of());
            return;
        }
        List<PlacedSpawner> placed = service.placedSpawners(filter).stream()
                .sorted(Comparator.comparing(spawner -> spawner.location().compact()))
                .toList();
        line(sender, "&fPlaced Spawners &8(&7" + placed.size() + "&8)");
        for (PlacedSpawner spawner : placed.stream().limit(12).toList()) {
            line(sender, "&#2b98fd" + spawner.spawnerId() + " &8x&f" + spawner.stackSize()
                    + " &8- &7" + spawner.location().compact()
                    + " &8stored &f" + spawner.totalStored()
                    + " &8storage &f" + spawner.storageTier()
                    + " &8speed &f" + spawner.speedTier()
                    + " &8range &f" + spawner.rangeTier()
                    + " &8collect &f" + spawner.collectTier()
                    + " &8cosmetic &f" + spawner.cosmeticTier());
        }
        if (placed.size() > 12) {
            line(sender, "&7Showing 12 of &f" + placed.size() + "&7 placed spawners.");
        }
    }

    private void info(CommandSender sender, String[] args) {
        if (args.length != 2) {
            service.send(sender, "usage-admin", Map.of());
            return;
        }
        SpawnerDefinition definition = service.spawner(args[1]);
        if (definition == null) {
            service.send(sender, "invalid-spawner", Map.of());
            return;
        }
        long placed = service.placedSpawners(definition.id()).size();
        line(sender, "&fSpawner Info: " + definition.displayName());
        line(sender, "&7ID: &#2b98fd" + definition.id()
                + " &8| &7Class: &f" + definition.spawnerClass().displayName()
                + " &8| &7Placed: &f" + placed
                + " &8| &7Range: &f" + definition.playerRange()
                + " &8| &7Interval: &f" + definition.generationIntervalMillis() + "ms"
                + " &8| &7Stack Max: &f" + definition.maxStackSize());
        line(sender, "&7Drops:");
        definition.drops().forEach(drop -> line(sender, "&8- &f" + drop.id() + " &7"
                + drop.minAmount() + "-" + drop.maxAmount() + " &8chance &f"
                + String.format("%.0f%%", drop.chance() * 100.0D)));
    }

    private Integer positiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void line(CommandSender sender, String line) {
        sender.sendMessage(Text.color(service.config().prefix() + line));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("spawnersplus.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(List.of("stats", "reload", "save", "give", "setblock", "removeblock",
                    "setstack", "list", "info"), args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && sub.equals("give")) {
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        if ((args.length == 3 && sub.equals("give")) || (args.length == 2 && List.of("setblock", "list", "info").contains(sub))) {
            return filter(service.spawnerIds(), args[args.length - 1]);
        }
        if ((args.length == 4 && sub.equals("give")) || (args.length == 3 && sub.equals("setblock"))
                || (args.length == 2 && sub.equals("setstack"))) {
            return filter(List.of("1", "5", "10", "64"), args[args.length - 1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                result.add(value);
            }
        }
        return result;
    }
}
