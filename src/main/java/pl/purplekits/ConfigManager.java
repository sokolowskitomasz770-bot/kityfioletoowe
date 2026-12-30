package pl.purplekits;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pliki YAML i wiadomości. Zapis na dysk idzie w osobnym wątku, w kolejności zleceń. */
public final class ConfigManager {
    private static final Pattern HEX = Pattern.compile("&(#[0-9a-fA-F]{6})");

    private final PurpleKits plugin;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    public ConfigManager(PurpleKits plugin) {
        this.plugin = plugin;
    }

    public static String color(String text) {
        Matcher m = HEX.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, ChatColor.of(m.group(1)).toString());
        m.appendTail(out);
        return ChatColor.translateAlternateColorCodes('&', out.toString());
    }

    /** replacements: pary "{klucz}", "wartość" */
    public void send(CommandSender to, String key, String... replacements) {
        String text = plugin.getConfig().getString("messages.prefix", "")
                + plugin.getConfig().getString("messages." + key, key);
        text = color(text);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(replacements[i], replacements[i + 1]);
        }
        to.sendMessage(text);
    }

    /** Zwraca null, gdy plik jest uszkodzony (wtedy nie wolno go nadpisać). */
    public YamlConfiguration load(String name) {
        File file = new File(plugin.getDataFolder(), name);
        YamlConfiguration yaml = new YamlConfiguration();
        if (!file.exists()) return yaml;
        try {
            yaml.load(file);
            return yaml;
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, "Nie można wczytać " + name, e);
            return null;
        }
    }

    public void save(String name, YamlConfiguration yaml) {
        String data = yaml.saveToString(); // serializacja w wątku głównym
        Path target = plugin.getDataFolder().toPath().resolve(name);
        writer.execute(() -> {
            try {
                Files.createDirectories(target.getParent());
                Path tmp = target.resolveSibling(name + ".tmp");
                Files.writeString(tmp, data, StandardCharsets.UTF_8);
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Nie można zapisać " + name, e);
            }
        });
    }

    public void flush() {
        try {
            writer.submit(() -> { }).get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Zapis plików nie zdążył się zakończyć", e);
        }
    }

    public void shutdown() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Zapis plików nie zdążył się zakończyć");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
