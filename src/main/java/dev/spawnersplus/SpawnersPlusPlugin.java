package dev.spawnersplus;

import dev.spawnersplus.command.SpawnersCommand;
import dev.spawnersplus.command.SpawnersPlusCommand;
import dev.spawnersplus.config.ConfigReferenceWriter;
import dev.spawnersplus.config.SpawnersPlusConfig;
import dev.spawnersplus.economy.EconomyService;
import dev.spawnersplus.gui.SpawnerMenuListener;
import dev.spawnersplus.gui.SpawnersGui;
import dev.spawnersplus.listener.SpawnerListener;
import dev.spawnersplus.spawner.SpawnerDataStore;
import dev.spawnersplus.spawner.SpawnerService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class SpawnersPlusPlugin extends JavaPlugin {
    private SpawnersPlusConfig spawnersConfig;
    private SpawnerDataStore dataStore;
    private EconomyService economyService;
    private SpawnerService spawnerService;
    private SpawnersGui gui;

    @Override
    public void onEnable() {
        ConfigReferenceWriter.saveDefaultAndReferenceIfNeeded(this);

        spawnersConfig = new SpawnersPlusConfig(this);
        dataStore = new SpawnerDataStore(this);
        economyService = new EconomyService(this);
        spawnerService = new SpawnerService(this, spawnersConfig, dataStore, economyService);
        gui = new SpawnersGui(spawnerService);

        registerCommands();
        getServer().getPluginManager().registerEvents(new SpawnerListener(spawnerService, gui), this);
        getServer().getPluginManager().registerEvents(new SpawnerMenuListener(spawnerService, gui), this);

        spawnerService.start();
        if (!economyService.available()) {
            getLogger().warning("No Vault economy provider is available. Free/admin spawners still work.");
        } else {
            getLogger().info("Hooked Vault economy provider: " + economyService.providerName());
        }
        getLogger().info("Loaded " + spawnersConfig.spawners().size() + " spawner types and "
                + dataStore.placedCount() + " placed spawners.");
    }

    @Override
    public void onDisable() {
        if (spawnerService != null) {
            spawnerService.stop();
        }
    }

    private void registerCommands() {
        SpawnersCommand spawnersCommand = new SpawnersCommand(spawnerService, gui);
        PluginCommand spawners = getCommand("spawners");
        if (spawners != null) {
            spawners.setExecutor(spawnersCommand);
            spawners.setTabCompleter(spawnersCommand);
        }

        SpawnersPlusCommand adminCommand = new SpawnersPlusCommand(spawnerService);
        PluginCommand admin = getCommand("spawnersplus");
        if (admin != null) {
            admin.setExecutor(adminCommand);
            admin.setTabCompleter(adminCommand);
        }
    }
}

