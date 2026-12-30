package pl.purplekits;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class PurpleKits extends JavaPlugin {
    private ConfigManager configs;
    private KitManager kits;
    private GuiManager gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        configs = new ConfigManager(this);
        kits = new KitManager(this, configs);
        kits.load();
        gui = new GuiManager(this, kits, configs);

        Commands commands = new Commands(this, kits, gui, configs);
        for (String name : new String[]{"kit", "akit"}) {
            PluginCommand command = getCommand(name);
            command.setExecutor(commands);
            command.setTabCompleter(commands);
        }
        getServer().getPluginManager().registerEvents(new GuiListener(this, gui, kits, configs), this);
        // Odliczanie w otwartych menu, co sekundę
        getServer().getScheduler().runTaskTimer(this, gui::refreshMain, 20L, 20L);
    }

    @Override
    public void onDisable() {
        if (gui != null) gui.closeAll();
        if (configs != null) configs.shutdown();
    }

    public void reload() {
        gui.closeAll();      // otwarte edytory najpierw się zapisują
        configs.flush();
        reloadConfig();
        kits.load();
    }
}
