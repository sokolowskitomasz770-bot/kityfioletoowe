package pl.purplekits;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public final class GuiManager {
    public static final int BUTTON_SLOT = 49;

    private final PurpleKits plugin;
    private final KitManager kits;
    private final ConfigManager configs;
    private final Map<UUID, Menu> open = new HashMap<>();

    public GuiManager(PurpleKits plugin, KitManager kits, ConfigManager configs) {
        this.plugin = plugin;
        this.kits = kits;
        this.configs = configs;
    }

    static boolean isFrame(int slot) {
        return slot < 9 || slot >= 45 || slot % 9 == 0 || slot % 9 == 8;
    }

    private static ItemStack pane(int slot) {
        return item(slot % 2 == 0 ? Material.PURPLE_STAINED_GLASS_PANE : Material.MAGENTA_STAINED_GLASS_PANE, " ");
    }

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(ConfigManager.color(name));
        meta.setLore(Arrays.stream(lore).map(ConfigManager::color).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    public void openMain(Player player) {
        Menu menu = new Menu(Menu.Type.MAIN, null);
        menu.inventory = Bukkit.createInventory(menu, 54, ConfigManager.color("&5&lPurpleKits &8» &dZestawy"));
        renderMain(player, menu);
        show(player, menu);
    }

    private void renderMain(Player player, Menu menu) {
        ItemStack[] contents = new ItemStack[54];
        for (int slot = 0; slot < 54; slot++) {
            if (isFrame(slot)) contents[slot] = pane(slot);
        }
        menu.kitSlots.clear();
        for (Kit kit : kits.all()) {
            if (kit.slot < 0 || kit.slot >= 54) continue;
            contents[kit.slot] = icon(player, kit);
            menu.kitSlots.put(kit.slot, kit.name);
        }
        menu.inventory.setContents(contents);
    }

    private ItemStack icon(Player player, Kit kit) {
        ItemStack stack = kit.icon.clone();
        ItemMeta meta = stack.getItemMeta();
        if (!meta.hasDisplayName()) meta.setDisplayName(ConfigManager.color("&#B266FF&lKit " + kit.name));

        List<String> lore = new ArrayList<>();
        lore.add("&7Cooldown: &f" + (kit.cooldown > 0 ? KitManager.formatTime(kit.cooldown) : "brak"));
        lore.add("");
        long left = kits.remaining(player, kit);
        if (!player.hasPermission(kit.permission())) {
            lore.add("&#FF55AA✖ Brak dostępu");
            lore.add("&7Wymagana ranga: &f" + kit.rank);
        } else if (left > 0) {
            lore.add("&d⌛ Dostępny za: &f" + KitManager.formatTime(left));
        } else {
            lore.add("&#D9A6FF✔ Gotowy do odbioru");
        }
        lore.add("");
        lore.add("&dLPM &8» &fodbierz");
        lore.add("&5PPM &8» &fpodgląd");
        meta.setLore(lore.stream().map(ConfigManager::color).toList());
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    public void openPreview(Player player, Kit kit) {
        Menu menu = contentMenu(Menu.Type.PREVIEW, kit, "&5&lPodgląd &8» &d");
        menu.inventory.setItem(BUTTON_SLOT, item(Material.ARROW, "&d&lPowrót", "&7Wróć do listy kitów"));
        show(player, menu);
    }

    public void openEditor(Player player, Kit kit) {
        if (isEdited(kit.name)) {
            configs.send(player, "being-edited", "{kit}", kit.name);
            return;
        }
        Menu menu = contentMenu(Menu.Type.EDIT, kit, "&5&lEdycja &8» &d");
        menu.inventory.setItem(BUTTON_SLOT, item(Material.LIME_DYE, "&d&lZapisz",
                "&7Zamknięcie okna też zapisuje"));
        show(player, menu);
    }

    private Menu contentMenu(Menu.Type type, Kit kit, String title) {
        Menu menu = new Menu(type, kit.name);
        menu.inventory = Bukkit.createInventory(menu, 54, ConfigManager.color(title + kit.name));
        kit.items.forEach((slot, stack) -> menu.inventory.setItem(slot, stack.clone()));
        for (int slot = KitManager.CONTENT_SIZE; slot < 54; slot++) menu.inventory.setItem(slot, pane(slot));
        return menu;
    }

    private void show(Player player, Menu menu) {
        // openInventory najpierw zamyka poprzednie okno, dlatego put jest po nim
        if (player.openInventory(menu.inventory) != null) open.put(player.getUniqueId(), menu);
    }

    public boolean isEdited(String kit) {
        return open.values().stream().anyMatch(m -> m.type == Menu.Type.EDIT && m.kit.equals(kit));
    }

    public void closed(Player player, Menu menu) {
        if (open.remove(player.getUniqueId(), menu) && menu.type == Menu.Type.EDIT) save(player, menu);
    }

    private void save(Player player, Menu menu) {
        Kit kit = kits.get(menu.kit);
        if (kit == null) return;
        kit.items.clear();
        for (int slot = 0; slot < KitManager.CONTENT_SIZE; slot++) {
            ItemStack stack = menu.inventory.getItem(slot);
            if (stack != null && !stack.getType().isAir()) kit.items.put(slot, stack.clone());
        }
        kits.saveKits();
        configs.send(player, "saved", "{kit}", kit.name);
    }

    public void refreshMain() {
        open.forEach((uuid, menu) -> {
            Player player = plugin.getServer().getPlayer(uuid);
            if (player != null && menu.type == Menu.Type.MAIN) renderMain(player, menu);
        });
    }

    /** Zamyka podglądy usuwanego kitu. */
    public void closePreviews(String kit) {
        for (UUID uuid : List.copyOf(open.keySet())) {
            Menu menu = open.get(uuid);
            Player player = plugin.getServer().getPlayer(uuid);
            if (player != null && menu != null && menu.type == Menu.Type.PREVIEW && menu.kit.equals(kit)) {
                player.closeInventory();
            }
        }
    }

    public void closeAll() {
        for (UUID uuid : List.copyOf(open.keySet())) {
            Player player = plugin.getServer().getPlayer(uuid);
            Menu menu = open.get(uuid);
            if (player == null || menu == null) continue;
            closed(player, menu);
            player.closeInventory();
        }
        open.clear();
    }
}
