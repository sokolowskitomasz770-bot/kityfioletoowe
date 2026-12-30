package pl.purplekits;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Znacznik naszych GUI - rozpoznajemy je po holderze, nie po tytule. */
public final class Menu implements InventoryHolder {
    enum Type { MAIN, PREVIEW, EDIT }

    final Type type;
    final String kit;
    final Map<Integer, String> kitSlots = new HashMap<>();
    Inventory inventory;

    Menu(Type type, String kit) {
        this.type = type;
        this.kit = kit;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
