package pl.purplekits;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public final class Commands implements TabExecutor {
    private static final List<String> SUBS = List.of(
            "create", "delete", "edit", "setcooldown", "setslot", "seticon", "setrank", "reload");
    private static final long MAX_COOLDOWN = 315_360_000L; // 10 lat

    private final PurpleKits plugin;
    private final KitManager kits;
    private final GuiManager gui;
    private final ConfigManager configs;

    public Commands(PurpleKits plugin, KitManager kits, GuiManager gui, ConfigManager configs) {
        this.plugin = plugin;
        this.kits = kits;
        this.gui = gui;
        this.configs = configs;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("kit")) {
            if (sender instanceof Player player) gui.openMain(player);
            else configs.send(sender, "players-only");
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.equals("reload")) {
            plugin.reload();
            configs.send(sender, kits.isHealthy() ? "reloaded" : "data-error");
            return true;
        }
        if (!SUBS.contains(sub) || args.length < 2) {
            configs.send(sender, "help");
            return true;
        }
        if (!kits.isHealthy()) {
            configs.send(sender, "data-error");
            return true;
        }

        String name = args[1].toLowerCase(Locale.ROOT);
        Kit kit = kits.get(name);

        if (sub.equals("create")) {
            if (!KitManager.validName(name)) configs.send(sender, "bad-name");
            else if (kit != null) configs.send(sender, "exists", "{kit}", name);
            else if (kits.create(name) == null) configs.send(sender, "no-slots");
            else configs.send(sender, "created", "{kit}", name);
            gui.refreshMain();
            return true;
        }
        if (kit == null) {
            configs.send(sender, "unknown-kit", "{kit}", name);
            return true;
        }

        switch (sub) {
            case "delete" -> {
                if (gui.isEdited(name)) {
                    configs.send(sender, "being-edited", "{kit}", name);
                    return true;
                }
                gui.closePreviews(name);
                kits.delete(kit);
                configs.send(sender, "deleted", "{kit}", name);
            }
            case "edit" -> {
                if (sender instanceof Player player) gui.openEditor(player, kit);
                else configs.send(sender, "players-only");
            }
            case "setcooldown" -> {
                Long value = number(sender, args, 0, MAX_COOLDOWN);
                if (value == null) return true;
                kit.cooldown = value;
                kits.saveKits();
                configs.send(sender, "cooldown-set", "{kit}", name, "{time}", KitManager.formatTime(value));
            }
            case "setslot" -> {
                Long value = number(sender, args, 0, 53);
                if (value == null) return true;
                Kit other = kits.atSlot(value.intValue());
                if (other != null && other != kit) {
                    configs.send(sender, "slot-taken", "{kit}", other.name);
                    return true;
                }
                kit.slot = value.intValue();
                kits.saveKits();
                configs.send(sender, "slot-set", "{kit}", name, "{slot}", String.valueOf(value));
            }
            case "seticon" -> {
                if (!(sender instanceof Player player)) {
                    configs.send(sender, "players-only");
                    return true;
                }
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    configs.send(sender, "empty-hand");
                    return true;
                }
                kit.icon = hand.clone();
                kit.icon.setAmount(1);
                kits.saveKits();
                configs.send(sender, "icon-set", "{kit}", name);
            }
            case "setrank" -> {
                if (args.length < 3) {
                    configs.send(sender, "help");
                    return true;
                }
                kit.rank = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                kits.saveKits();
                configs.send(sender, "rank-set", "{kit}", name, "{rank}", ConfigManager.color(kit.rank));
            }
            default -> configs.send(sender, "help");
        }
        gui.refreshMain();
        return true;
    }

    private Long number(CommandSender sender, String[] args, long min, long max) {
        if (args.length >= 3) {
            try {
                long value = Long.parseLong(args[2]);
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException ignored) {
                // komunikat niżej
            }
        }
        configs.send(sender, "bad-number", "{min}", String.valueOf(min), "{max}", String.valueOf(max));
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equals("akit") || !sender.hasPermission("purplekits.admin")) return List.of();
        List<String> options = List.of();
        if (args.length == 1) options = SUBS;
        else if (args.length == 2 && !args[0].equalsIgnoreCase("create") && !args[0].equalsIgnoreCase("reload")) {
            options = kits.all().stream().map(k -> k.name).toList();
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(typed)).toList();
    }
}
