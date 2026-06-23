package dev.spawnersplus.gui;

import dev.spawnersplus.spawner.LocationKey;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class SpawnerMenuHolder implements InventoryHolder {
    private final MenuType type;
    private final int page;
    private final LocationKey location;
    private final Map<Integer, String> mappedValues = new HashMap<>();
    private Inventory inventory;

    public SpawnerMenuHolder(MenuType type, int page, LocationKey location) {
        this.type = type;
        this.page = page;
        this.location = location;
    }

    public MenuType type() {
        return type;
    }

    public int page() {
        return page;
    }

    public LocationKey location() {
        return location;
    }

    public void attach(Inventory inventory) {
        this.inventory = inventory;
    }

    public void map(int slot, String value) {
        mappedValues.put(slot, value);
    }

    public String mappedValue(int slot) {
        return mappedValues.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}

