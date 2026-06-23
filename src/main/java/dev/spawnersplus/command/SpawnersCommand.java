package dev.spawnersplus.command;

import dev.spawnersplus.gui.SpawnersGui;
import dev.spawnersplus.spawner.DropDefinition;
import dev.spawnersplus.spawner.PlacedSpawner;
import dev.spawnersplus.spawner.SpawnerDefinition;
import dev.spawnersplus.spawner.SpawnerService;
import dev.spawnersplus.util.Text;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class SpawnersCommand implements CommandExecutor, TabCompleter {
    private static final int REMOTE_PAGE_SIZE = 12;
    private final SpawnerService service;
    private final SpawnersGui gui;

    public SpawnersCommand(SpawnerService service, SpawnersGui gui) {
        this.service = service;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("spawnersplus.use")) {
            service.send(sender, "no-permission", Map.of());
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("shop")) {
            if (!service.config().shopEnabled()) {
                service.send(sender, "shop-disabled", Map.of());
                return true;
            }
            if (!(sender instanceof Player player)) {
                service.send(sender, "players-only", Map.of());
                return true;
            }
            gui.openShop(player, 0);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "buy" -> buy(sender, args);
            case "list" -> list(sender);
            case "info", "stored", "storage" -> info(sender);
            case "collect", "take" -> collect(sender, args);
            case "dump", "drop" -> dump(sender);
            case "upgrade" -> upgrade(sender, args);
            case "remote" -> remote(sender, args);
            case "help" -> service.send(sender, "help", Map.of());
            default -> service.send(sender, "help", Map.of());
        }
        return true;
    }

    private void buy(CommandSender sender, String[] args) {
        if (!service.config().shopEnabled()) {
            service.send(sender, "shop-disabled", Map.of());
            return;
        }
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        if (!player.hasPermission("spawnersplus.buy")) {
            service.send(player, "no-permission", Map.of());
            return;
        }
        if (args.length < 2 || args.length > 3) {
            service.send(player, "help", Map.of());
            return;
        }
        SpawnerDefinition definition = service.spawner(args[1]);
        Integer amount = args.length == 3 ? positiveInt(args[2]) : 1;
        if (definition == null) {
            service.send(player, "invalid-spawner", Map.of());
            return;
        }
        if (amount == null) {
            service.send(player, "invalid-amount", Map.of());
            return;
        }
        service.send(player, service.buySpawner(player, definition, amount));
    }

    private void list(CommandSender sender) {
        sender.sendMessage(Text.color(service.config().prefix() + "&fSpawner Types"));
        service.spawners().stream()
                .sorted(Comparator.comparing(SpawnerDefinition::id))
                .forEach(definition -> sender.sendMessage(Text.color(service.config().prefix()
                        + "&#2b98fd" + definition.id() + " &8- &7" + definition.displayName())));
    }

    private void info(CommandSender sender) {
        TargetSpawner target = targetSpawner(sender);
        if (target == null) {
            return;
        }
        line(sender, "&fSpawner: " + target.definition().displayName());
        line(sender, "&7Type: &#2b98fd" + target.definition().id()
                + " &8| &7Stack: &f" + target.placed().stackSize()
                + " &8| &7Stored: &f" + target.placed().totalStored());
        line(sender, "&7Class: &f" + target.definition().spawnerClass().displayName()
                + " &8| &7Storage Tier: &f" + target.placed().storageTier()
                + " &8| &7Speed Tier: &f" + target.placed().speedTier()
                + " &8| &7Range Tier: &f" + target.placed().rangeTier()
                + " &8| &7Collect Tier: &f" + target.placed().collectTier()
                + " &8| &7Cosmetic Tier: &f" + target.placed().cosmeticTier()
                + " &8| &7Lifetime Drops: &f" + target.placed().lifetimeDrops());
        for (DropDefinition drop : target.definition().drops()) {
            int stored = target.placed().stored(drop.id());
            line(sender, "&8- &f" + drop.id() + " &7" + service.materialName(drop)
                    + " &8x&f" + stored);
        }
    }

    private void collect(CommandSender sender, String[] args) {
        TargetSpawner target = targetSpawner(sender);
        if (target == null) {
            return;
        }
        Player player = target.player();
        if (args.length == 1 || args[1].equalsIgnoreCase("all")) {
            service.send(player, service.collectAll(player, target.placed(), target.definition()));
            return;
        }
        DropDefinition drop = target.definition().drop(args[1]);
        if (drop == null) {
            service.send(player, "invalid-drop", Map.of("drop", args[1]));
            return;
        }
        int amount = drop.item().getMaxStackSize();
        if (args.length >= 3) {
            if (args[2].equalsIgnoreCase("all")) {
                amount = Integer.MAX_VALUE;
            } else {
                Integer parsed = positiveInt(args[2]);
                if (parsed == null) {
                    service.send(player, "invalid-amount", Map.of());
                    return;
                }
                amount = parsed;
            }
        }
        service.send(player, service.collectDrop(player, target.placed(), target.definition(), drop.id(), amount));
    }

    private void dump(CommandSender sender) {
        TargetSpawner target = targetSpawner(sender);
        if (target == null) {
            return;
        }
        Player player = target.player();
        if (!player.hasPermission("spawnersplus.dump")) {
            service.send(player, "no-permission", Map.of());
            return;
        }
        service.send(player, service.dumpAll(player, target.placed(), target.definition()));
    }

    private void upgrade(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        if (!player.hasPermission("spawnersplus.upgrade")) {
            service.send(player, "no-permission", Map.of());
            return;
        }
        if (args.length != 2) {
            service.send(player, "help", Map.of());
            return;
        }
        TargetSpawner target = targetSpawner(sender);
        if (target == null) {
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "storage" -> service.send(player,
                    service.buyStorageUpgrade(player, target.placed(), target.definition()));
            case "speed" -> service.send(player,
                    service.buySpeedUpgrade(player, target.placed(), target.definition()));
            case "range" -> service.send(player,
                    service.buyRangeUpgrade(player, target.placed(), target.definition()));
            case "collect", "remote" -> service.send(player,
                    service.buyCollectUpgrade(player, target.placed(), target.definition()));
            case "cosmetic", "cosmetics", "skin", "prestige" -> service.send(player,
                    service.buyCosmeticUpgrade(player, target.placed(), target.definition()));
            default -> service.send(player, "help", Map.of());
        }
    }

    private void remote(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return;
        }
        List<PlacedSpawner> owned = service.ownedSpawners(player);
        if (args.length == 1 || args[1].equalsIgnoreCase("list")) {
            if (owned.isEmpty()) {
                service.send(player, "remote-list-empty", Map.of());
                return;
            }
            int pages = Math.max(1, (int) Math.ceil(owned.size() / (double) REMOTE_PAGE_SIZE));
            int requestedPage = args.length >= 3 ? parsePage(args[2]) : 1;
            if (requestedPage <= 0) {
                service.send(player, "invalid-amount", Map.of());
                return;
            }
            int page = Math.max(1, Math.min(requestedPage, pages));
            line(player, "&fRemote Spawners &8(&7Page &f" + page + "&8/&f" + pages + "&8)");
            int start = (page - 1) * REMOTE_PAGE_SIZE;
            int end = Math.min(start + REMOTE_PAGE_SIZE, owned.size());
            for (int listIndex = start; listIndex < end; listIndex++) {
                PlacedSpawner placed = owned.get(listIndex);
                SpawnerDefinition definition = service.spawner(placed.spawnerId());
                String name = definition == null ? placed.spawnerId() : definition.displayName();
                String state = remoteState(player, placed);
                line(player, "&f" + (listIndex + 1) + "&8. &#2b98fd" + name + " &8- &7" + placed.location().compact()
                        + " &8stored &f" + placed.totalStored()
                        + " &8tier &f" + placed.collectTier()
                        + " &8" + state);
            }
            if (pages > 1) {
                int suggestedPage = page < pages ? page + 1 : page - 1;
                line(player, "&7Use &f/spawners remote list " + suggestedPage
                        + " &7to change page, or collect by number.");
            }
            return;
        }
        if (owned.isEmpty()) {
            service.send(player, "remote-list-empty", Map.of());
            return;
        }
        if (args[1].equalsIgnoreCase("all")) {
            service.send(player, service.collectAllRemote(player));
            return;
        }
        Integer index = positiveInt(args[1]);
        if (index == null) {
            service.send(player, "invalid-amount", Map.of());
            return;
        }
        if (index > owned.size()) {
            service.send(player, "remote-invalid-index", Map.of(
                    "index", Integer.toString(index),
                    "max", Integer.toString(owned.size())
            ));
            return;
        }
        PlacedSpawner placed = owned.get(index - 1);
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            service.send(player, "invalid-spawner", Map.of());
            return;
        }
        service.send(player, service.collectRemote(player, placed, definition));
    }

    private TargetSpawner targetSpawner(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            service.send(sender, "players-only", Map.of());
            return null;
        }
        Block block = player.getTargetBlockExact(8);
        if (block == null || block.getType().isAir()) {
            service.send(player, "no-target-spawner", Map.of());
            return null;
        }
        PlacedSpawner placed = service.placedSpawner(block).orElse(null);
        if (placed == null) {
            service.send(player, "not-tracked", Map.of());
            return null;
        }
        if (!service.canManage(player, placed)) {
            service.send(player, "not-owner", Map.of());
            return null;
        }
        SpawnerDefinition definition = service.spawner(placed.spawnerId());
        if (definition == null) {
            service.send(player, "invalid-spawner", Map.of());
            return null;
        }
        return new TargetSpawner(player, placed, definition);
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

    private record TargetSpawner(Player player, PlacedSpawner placed, SpawnerDefinition definition) {
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("spawnersplus.use")) {
            return List.of();
        }
        if (args.length == 1) {
            List<String> commands = new ArrayList<>(List.of("list", "info", "collect", "upgrade", "remote", "help"));
            if (sender.hasPermission("spawnersplus.dump")) {
                commands.add("dump");
            }
            if (service.config().shopEnabled()) {
                commands.add("shop");
                commands.add("buy");
            }
            return filter(commands, args[0]);
        }
        if (args.length == 2 && List.of("collect", "take").contains(args[0].toLowerCase(Locale.ROOT))) {
            List<String> drops = new ArrayList<>();
            drops.add("all");
            service.spawners().forEach(definition ->
                    definition.drops().forEach(drop -> drops.add(drop.id())));
            return filter(drops.stream().distinct().toList(), args[1]);
        }
        if (args.length == 3 && List.of("collect", "take").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(List.of("1", "16", "64", "all"), args[2]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("upgrade")) {
            return filter(List.of("storage", "speed", "range", "collect", "cosmetic"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("remote")) {
            if (!(sender instanceof Player player)) {
                return List.of();
            }
            List<String> values = new ArrayList<>(List.of("list", "all"));
            for (int index = 1; index <= Math.min(REMOTE_PAGE_SIZE, service.ownedSpawners(player).size()); index++) {
                values.add(Integer.toString(index));
            }
            return filter(values, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("remote") && args[1].equalsIgnoreCase("list")) {
            if (!(sender instanceof Player player)) {
                return List.of();
            }
            int pages = Math.max(1, (int) Math.ceil(service.ownedSpawners(player).size() / (double) REMOTE_PAGE_SIZE));
            List<String> pageNumbers = new ArrayList<>();
            for (int page = 1; page <= Math.min(10, pages); page++) {
                pageNumbers.add(Integer.toString(page));
            }
            return filter(pageNumbers, args[2]);
        }
        if (service.config().shopEnabled() && args.length == 2 && args[0].equalsIgnoreCase("buy")) {
            return filter(service.spawnerIds(), args[1]);
        }
        if (service.config().shopEnabled() && args.length == 3 && args[0].equalsIgnoreCase("buy")) {
            return filter(List.of("1", "5", "10", "64"), args[2]);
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

    private int parsePage(String value) {
        Integer parsed = positiveInt(value);
        return parsed == null ? 0 : parsed;
    }

    private String remoteState(Player player, PlacedSpawner placed) {
        if (placed.totalStored() <= 0) {
            return "&8empty";
        }
        if (service.canRemoteCollect(player, placed)) {
            return "&#57F287ready";
        }
        if (placed.collectTier() <= 0) {
            return "&#ED4245needs tier 1";
        }
        return "&#FEE75Csame world only";
    }
}
