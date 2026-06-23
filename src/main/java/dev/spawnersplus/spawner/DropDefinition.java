package dev.spawnersplus.spawner;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public record DropDefinition(
        String id,
        String displayName,
        ItemStack item,
        int minAmount,
        int maxAmount,
        double chance
) {
    public Material material() {
        return item.getType();
    }

    public ItemStack itemWithAmount(int amount) {
        ItemStack copy = item.clone();
        copy.setAmount(Math.max(1, Math.min(amount, copy.getMaxStackSize())));
        return copy;
    }
}

