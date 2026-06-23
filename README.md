# SpawnersPlus

**Join the SQWARE Discord: [discord.sqware.gg](https://discord.sqware.gg).**

SpawnersPlus is a Paper plugin for virtual loot spawners. Placed blocks do not spawn mobs; they generate configured mob drops into virtual storage while players are nearby, then players right-click the block to collect the stored loot.

Use it when you want spawner-based resource generation with virtual storage, upgrade costs, and economy-safe collection instead of live mob farms.

## Features

- Entityless spawners that cancel tracked vanilla spawner spawn attempts.
- Vanilla generated or untagged spawners are left alone.
- Configured spawner types and drop tables.
- Placeable tagged spawner items.
- Stack existing spawners by shift-right-clicking with a matching spawner item and paying the configured stack permit cost.
- Virtual storage per placed spawner, with class-priced storage upgrade tiers.
- Speed and player-range upgrade tiers with stricter utility/premium caps.
- Remote collect tiers, including same-world, anywhere, and collect-all-owned behavior.
- Cosmetic prestige tiers with lifetime drop requirements.
- Cosmetic particle/sound feedback and configurable TextDisplay holograms.
- Lifetime generated drop tracking per placed spawner.
- Right-click GUI for collecting individual drops and collecting everything.
- Optional Vault shop through `/spawners buy`; when disabled, shop commands and GUI opens are blocked.
- Configurable generation particles that only spawn when loot is actually generated.
- Admin commands for giving items, linking blocks, setting stacks, saving, and reloading.

## Requirements

- Paper `26.2+`
- Java `25+`
- Optional: Vault
- Maven wrapper included

## Commands

```text
/spawners
/spawners shop
/spawners list
/spawners buy <type> [amount]
/spawners info
/spawners collect [drop|all] [amount|all]
/spawners upgrade <storage|speed|range|collect|cosmetic>
/spawners remote [list [page]|all|index]
/spawners help

/spawnersplus stats
/spawnersplus reload
/spawnersplus save
/spawnersplus give <player> <type> [amount]
/spawnersplus setblock <type> [stack]
/spawnersplus removeblock
/spawnersplus setstack <amount>
/spawnersplus list [type]
/spawnersplus info <type>
```

Aliases: `/spawner`, `/spawneradmin`

`/spawners` and `/spawners shop` only open the shop while `shop.enabled` is true. `/spawners list` remains available for browsing configured types.

Placed spawner menus, collection, upgrades, and stored-loot info are owner/admin actions. `/spawners remote list [page]` shows owned spawners in pages of 12, and `/spawners remote <index>` collects the listed spawner when its collect tier allows it.

## Permissions

```text
spawnersplus.use       - open the shop and owned spawner menus
spawnersplus.buy       - buy configured spawners
spawnersplus.place     - place SpawnersPlus spawner items
spawnersplus.break     - break your own Spawners+ spawners
spawnersplus.dump      - admin/emergency dump of stored loot into the world
spawnersplus.upgrade   - buy storage, speed, range, remote collect, stack permit, and cosmetic upgrades
spawnersplus.admin     - manage all spawners and admin commands
```

## Upgrades

Spawners are grouped into `starter`, `utility`, and `premium` classes. Default config maps zombie, cow, spider, and skeleton to starter; blaze and creeper to utility; and iron golem to premium.

The first upgrade version focuses on economy-safe sinks:

- Storage tiers increase virtual capacity only. They do not increase drop rate or sell value.
- Stack permits are charged once per spawner added to an existing stack. Players still need the matching spawner item.
- Speed tiers reduce generation interval, with starter, utility, and premium caps configured separately.
- Range tiers increase the nearby-player activation distance.
- Collect tiers unlock remote collection. Tier 1 collects by listed index in the same world, tier 2 collects by index from anywhere, and tier 3 allows `/spawners remote all` for owned tier-3 spawners.
- Cosmetic tiers are prestige unlocks gated by lifetime generated drops and money.

Upgraded or stacked spawner blocks drop as a single tagged spawner item when broken, preserving stack size, storage, speed, range, collect, cosmetic tiers, and lifetime drop stats. Place that item to restore the saved block state. It cannot be used as stack fuel on another spawner, which prevents duplicating upgrades.

## GUI Configuration

The shop and placed-spawner menus are configurable under `gui.shop` and `gui.spawner`.

- `size` controls inventory size and is rounded to a valid chest size.
- `spawner-slots` and `drop-slots` control paginated content slots. Ranges such as `"0-44"` and comma-separated values such as `"10-16,19-25"` are supported.
- Each button controls its own `slot`, `material`, `name`, and `lore`.
- Set a button slot outside the inventory, or below zero, to hide that control.

Existing lore templates such as `shop-spawner-lore`, `stored-drop-lore`, `status-lore`, `storage-upgrade-lore`, `speed-upgrade-lore`, `range-upgrade-lore`, `collect-upgrade-lore`, and `cosmetic-upgrade-lore` still work and support placeholders.

## Build

```powershell
.\mvnw.cmd package
```

The jar is written to `target/SpawnersPlus-0.1.0.jar`.

## Vanilla Spawners

SpawnersPlus only controls blocks that are tracked in `spawners-data.yml`. A block becomes tracked when a player places a tagged Spawners+ item or an admin runs `/spawnersplus setblock <type> [stack]`.

Naturally generated dungeon spawners and untagged spawner items remain vanilla. The plugin does not convert them, does not cancel their spawn attempts, and does not protect their break behavior.

## Performance Notes

Spawner generation runs on a configurable tick interval, caches online player locations once per tick for range checks, and only emits particles when stored loot was actually added. Particle type, count, offsets, speed, and height are controlled under `generation.particles`.

## Auction House Compatibility

SpawnersPlus stores custom spawner identity in Bukkit `PersistentDataContainer` item metadata. The local Auctions+ plugin clones and YAML-serializes the full `ItemStack`, so listed, sold, expired, cancelled, and claimed Spawners+ items keep their custom spawner type and still place as Spawners+ blocks.

Default Auctions+ config does not blacklist `SPAWNER`, so custom spawners can be listed unless a server owner adds `SPAWNER` to `listings.blacklisted-materials`.

## License

SpawnersPlus is licensed under the Apache License, Version 2.0.
