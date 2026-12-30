package pl.purplekits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.TreeMap;

public final class Kit {
    final String name;
    int slot;
    long cooldown; // sekundy
    String rank;
    ItemStack icon = new ItemStack(Material.CHEST);
    /** slot w edytorze (0-44) -> przedmiot */
    final Map<Integer, ItemStack> items = new TreeMap<>();

    Kit(String name, int slot) {
        this.name = name;
        this.slot = slot;
        this.rank = name.toUpperCase(java.util.Locale.ROOT);
    }

    String permission() {
        return "purplekits.kit." + name;
    }
}
