package dev.duels;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AdminCommands implements CommandExecutor, TabCompleter {

    private final DuelsPlugin plugin;

    public AdminCommands(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "duelnames" -> duelNames(sender, args);
            case "duelback" -> duelBack(sender);
            case "duelset" -> duelSet(sender, args);
            case "itemdrop" -> itemDrop(sender, args);
            default -> {
            }
        }
        return true;
    }

    private void duelNames(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Msg.info(sender, "Usage: /duelnames <1-7> <name>  (supports & color codes)");
            return;
        }
        int slot;
        try {
            slot = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            Msg.error(sender, "The slot must be a number from 1 to 7.");
            return;
        }
        if (slot < 1 || slot > 7) {
            Msg.error(sender, "The slot must be a number from 1 to 7.");
            return;
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        plugin.getConfig().set("glass-names." + slot, name);
        plugin.saveConfig();
        Msg.ok(sender, "Glass pane " + slot + " renamed.");
    }

    private void duelBack(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "Only players can use this command.");
            return;
        }
        plugin.getConfig().set("back-location", player.getLocation());
        plugin.saveConfig();
        Msg.ok(player, "Duel return location set to your current position.");
    }

    private void duelSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "Only players can use this command.");
            return;
        }
        if (args.length != 1) {
            Msg.info(player, "Usage: /duelset <arena number>  (run it twice: left side, then right side)");
            return;
        }
        int id;
        try {
            id = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            Msg.error(player, "The arena must be a number.");
            return;
        }
        if (id < 1) {
            Msg.error(player, "The arena must be 1 or higher.");
            return;
        }
        if (plugin.getDuelManager().isArenaInUse(id)) {
            Msg.error(player, "Arena " + id + " is currently in use.");
            return;
        }
        String point = plugin.getDuelManager().setPoint(id, player.getLocation());
        Msg.ok(player, "Arena " + id + ": point " + point + " saved.");
    }

    private void itemDrop(CommandSender sender, String[] args) {
        if (args.length != 1) {
            Msg.info(sender, "Current item drop level: " + plugin.getItemDropLevel()
                    + "  |  Usage: /itemdrop <0-100>  (5 = vanilla, 1 = low, higher = stronger scatter)");
            return;
        }
        double level;
        try {
            level = Double.parseDouble(args[0]);
        } catch (NumberFormatException e) {
            Msg.error(sender, "The level must be a number.");
            return;
        }
        level = Math.max(0, Math.min(100, level));
        plugin.setItemDropLevel(level);
        Msg.ok(sender, "Item drop level set to " + level + " (5 = vanilla).");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            if (name.equals("duelnames")) {
                for (int i = 1; i <= 7; i++) {
                    result.add(String.valueOf(i));
                }
            } else if (name.equals("duelset")) {
                for (int id : plugin.getDuelManager().getArenaIds()) {
                    result.add(String.valueOf(id));
                }
            } else if (name.equals("itemdrop")) {
                result.addAll(List.of("0", "1", "2", "3", "5", "8", "10"));
            }
        }
        return result;
    }
}
