package pl.purplekits;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.regex.Pattern;

public final class KitManager {
    public static final int CONTENT_SIZE = 45;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    private final PurpleKits plugin;
    private final ConfigManager configs;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    /** gracz -> (kit -> koniec cooldownu w ms) */
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private boolean healthy;

    public KitManager(PurpleKits plugin, ConfigManager configs) {
        this.plugin = plugin;
        this.configs = configs;
    }

    public void load() {
        kits.clear();
        cooldowns.clear();
        YamlConfiguration kitFile = configs.load("kits.yml");
        YamlConfiguration cdFile = configs.load("cooldowns.yml");
        healthy = kitFile != null && cdFile != null;
        if (!healthy) return;

        ConfigurationSection all = kitFile.getConfigurationSection("kits");
        if (all != null) {
            for (String name : all.getKeys(false)) {
                ConfigurationSection s = all.getConfigurationSection(name);
                if (s == null) continue;
                Kit kit = new Kit(name, s.getInt("slot"));
                kit.cooldown = s.getLong("cooldown");
                kit.rank = s.getString("rank", kit.rank);
                ItemStack icon = s.getItemStack("icon");
                if (icon != null) kit.icon = icon;
                ConfigurationSection items = s.getConfigurationSection("items");
                if (items != null) {
                    for (String key : items.getKeys(false)) {
                        ItemStack item = items.getItemStack(key);
                        try {
                            int slot = Integer.parseInt(key);
                            if (item != null && slot >= 0 && slot < CONTENT_SIZE) kit.items.put(slot, item);
                        } catch (NumberFormatException e) {
                            plugin.getLogger().warning("Zły slot w kicie " + name + ": " + key);
                        }
                    }
                }
                kits.put(name, kit);
            }
        }

        ConfigurationSection players = cdFile.getConfigurationSection("players");
        if (players == null) return;
        long now = System.currentTimeMillis();
        for (String id : players.getKeys(false)) {
            ConfigurationSection s = players.getConfigurationSection(id);
            if (s == null) continue;
            try {
                UUID uuid = UUID.fromString(id);
                for (String kit : s.getKeys(false)) {
                    long until = s.getLong(kit);
                    if (until > now) cooldowns.computeIfAbsent(uuid, k -> new HashMap<>()).put(kit, until);
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Zły UUID w cooldowns.yml: " + id);
            }
        }
    }

    public void saveKits() {
        if (!healthy) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Kit kit : kits.values()) {
            String path = "kits." + kit.name + ".";
            yaml.set(path + "slot", kit.slot);
            yaml.set(path + "cooldown", kit.cooldown);
            yaml.set(path + "rank", kit.rank);
            yaml.set(path + "icon", kit.icon);
            kit.items.forEach((slot, item) -> yaml.set(path + "items." + slot, item));
        }
        configs.save("kits.yml", yaml);
    }

    private void saveCooldowns() {
        if (!healthy) return;
        long now = System.currentTimeMillis();
        cooldowns.values().forEach(m -> m.values().removeIf(until -> until <= now));
        cooldowns.values().removeIf(Map::isEmpty);
        YamlConfiguration yaml = new YamlConfiguration();
        cooldowns.forEach((uuid, m) -> m.forEach((kit, until) -> yaml.set("players." + uuid + "." + kit, until)));
        configs.save("cooldowns.yml", yaml);
    }

    public boolean isHealthy() { return healthy; }
    public Kit get(String name) { return kits.get(name.toLowerCase(Locale.ROOT)); }
    public Collection<Kit> all() { return kits.values(); }
    public static boolean validName(String name) { return NAME.matcher(name).matches(); }

    public Kit atSlot(int slot) {
        for (Kit kit : kits.values()) if (kit.slot == slot) return kit;
        return null;
    }

    /** Najpierw środek menu, potem ramka. Zwraca null, gdy brak miejsca. */
    public Kit create(String name) {
        for (boolean frame : new boolean[]{false, true}) {
            for (int slot = 0; slot < 54; slot++) {
                if (GuiManager.isFrame(slot) == frame && atSlot(slot) == null) {
                    Kit kit = new Kit(name, slot);
                    kits.put(name, kit);
                    saveKits();
                    return kit;
                }
            }
        }
        return null;
    }

    public void delete(Kit kit) {
        kits.remove(kit.name);
        cooldowns.values().forEach(m -> m.remove(kit.name));
        saveKits();
        saveCooldowns();
    }

    /** Pozostałe sekundy, zaokrąglone w górę. */
    public long remaining(Player player, Kit kit) {
        if (player.hasPermission("purplekits.cooldown.bypass")) return 0;
        Long until = cooldowns.getOrDefault(player.getUniqueId(), Map.of()).get(kit.name);
        if (until == null) return 0;
        return Math.max(0, (until - System.currentTimeMillis() + 999) / 1000);
    }

    public void claim(Player player, Kit kit) {
        if (!healthy) {
            configs.send(player, "data-error");
            return;
        }
        if (!player.hasPermission(kit.permission())) {
            configs.send(player, "no-permission", "{kit}", kit.name, "{rank}", ConfigManager.color(kit.rank));
            return;
        }
        long left = remaining(player, kit);
        if (left > 0) {
            configs.send(player, "cooldown", "{kit}", kit.name, "{time}", formatTime(left));
            return;
        }
        if (kit.items.isEmpty()) {
            configs.send(player, "empty-kit", "{kit}", kit.name);
            return;
        }

        // Cooldown przed wydaniem przedmiotów
        if (kit.cooldown > 0 && !player.hasPermission("purplekits.cooldown.bypass")) {
            cooldowns.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
                    .put(kit.name, System.currentTimeMillis() + kit.cooldown * 1000);
            saveCooldowns();
        }

        boolean dropped = false;
        for (ItemStack item : kit.items.values()) {
            for (ItemStack rest : player.getInventory().addItem(item.clone()).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
                dropped = true;
            }
        }
        player.playSound(player.getLocation(),
                plugin.getConfig().getString("claim-sound", "entity.player.levelup"), 1f, 1f);
        configs.send(player, "claimed", "{kit}", kit.name);
        if (dropped) configs.send(player, "inventory-full");
    }

    public static String formatTime(long seconds) {
        if (seconds <= 0) return "0s";
        long d = seconds / 86400, h = seconds % 86400 / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        StringBuilder out = new StringBuilder();
        if (d > 0) out.append(d).append("d ");
        if (h > 0) out.append(h).append("g ");
        if (m > 0) out.append(m).append("m ");
        if (s > 0) out.append(s).append("s");
        return out.toString().trim();
    }
}
