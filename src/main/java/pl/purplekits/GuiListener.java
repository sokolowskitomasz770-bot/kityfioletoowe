package pl.purplekits;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

// Celowo bez InventoryView: od 1.21 zmienił się z klasy w interfejs.
public final class GuiListener implements Listener {
    private final PurpleKits plugin;
    private final GuiManager gui;
    private final KitManager kits;
    private final ConfigManager configs;

    public GuiListener(PurpleKits plugin, GuiManager gui, KitManager kits, ConfigManager configs) {
        this.plugin = plugin;
        this.gui = gui;
        this.kits = kits;
        this.configs = configs;
    }

    private static boolean isBar(int rawSlot) {
        return rawSlot >= KitManager.CONTENT_SIZE && rawSlot < 54;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Menu menu)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();

        if (menu.type == Menu.Type.EDIT) {
            // DOUBLE_CLICK mógłby zebrać szyby z paska na kursor
            if (isBar(slot) || event.getClick() == ClickType.DOUBLE_CLICK) event.setCancelled(true);
            if (slot == GuiManager.BUTTON_SLOT) later(player, player::closeInventory);
            return;
        }

        event.setCancelled(true);
        if (menu.type == Menu.Type.PREVIEW) {
            if (slot == GuiManager.BUTTON_SLOT) later(player, () -> gui.openMain(player));
            return;
        }

        String name = menu.kitSlots.get(slot);
        if (name == null) return;
        ClickType click = event.getClick();
        boolean left = click == ClickType.LEFT || click == ClickType.SHIFT_LEFT;
        if (!left && !click.isRightClick()) return;
        later(player, () -> {
            Kit kit = kits.get(name);
            if (kit == null) {
                configs.send(player, "unknown-kit", "{kit}", name);
            } else if (left) {
                kits.claim(player, kit);
                gui.refreshMain();
            } else {
                gui.openPreview(player, kit);
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof Menu menu)) return;
        if (menu.type != Menu.Type.EDIT || event.getRawSlots().stream().anyMatch(GuiListener::isBar)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu menu && event.getPlayer() instanceof Player player) {
            gui.closed(player, menu);
        }
    }

    /** Okien nie wolno otwierać/zamykać wewnątrz zdarzenia kliknięcia. */
    private void later(Player player, Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) task.run();
        });
    }
}
