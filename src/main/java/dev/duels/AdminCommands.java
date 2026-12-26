package dev.duels;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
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
            case "duelmenu" -> duelMenu(sender, args);
            case "duelback" -> duelBack(sender);
            case "duelset" -> duelSet(sender, args);
            case "duelitemset" -> duelItemSet(sender, args);
            case "duelrem" -> duelRem(sender, args);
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
        String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        plugin.getConfig().set("glass-names." + slot, name);
        plugin.saveConfig();
        Msg.ok(sender, "Glass pane " + slot + " renamed.");
    }

    private void duelMenu(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "Only players can use this command.");
            return;
        }
        if (args.length == 0) {
            Msg.info(player, "Usage: /duelmenu pane <1-7> | time <5|10|15> | reset | preview");
            Msg.info(player, "Hold the item you want in your hand, then run pane or time.");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "pane" -> {
                if (args.length != 2) {
                    Msg.info(player, "Usage: /duelmenu pane <1-7>  (hold the item in your hand)");
                    return;
                }
                int slot = parseInt(args[1]);
                if (slot < 1 || slot > 7) {
                    Msg.error(player, "The pane must be a number from 1 to 7.");
                    return;
                }
                Material type = heldItem(player);
                if (type == null) {
                    return;
                }
                plugin.getConfig().set("menu.panes." + slot, type.name());
                plugin.saveConfig();
                Msg.ok(player, "Pane " + slot + " item set to " + type.name() + ".");
            }
            case "time" -> {
                if (args.length != 2) {
                    Msg.info(player, "Usage: /duelmenu time <5|10|15>  (hold the item in your hand)");
                    return;
                }
                int minutes = parseInt(args[1]);
                if (minutes != 5 && minutes != 10 && minutes != 15) {
                    Msg.error(player, "The time must be 5, 10 or 15.");
                    return;
                }
                Material type = heldItem(player);
                if (type == null) {
                    return;
                }
                plugin.getConfig().set("menu.time." + minutes, type.name());
                plugin.saveConfig();
                Msg.ok(player, minutes + " Minutes item set to " + type.name() + ".");
            }
            case "reset" -> {
                plugin.getConfig().set("menu", null);
                plugin.saveConfig();
                Msg.ok(player, "Menu items were reset to default.");
            }
            case "preview" -> DuelMenu.open(plugin, player, player);
            default -> Msg.info(player, "Usage: /duelmenu pane <1-7> | time <5|10|15> | reset | preview");
        }
    }

    private int parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private Material heldItem(Player player) {
        Material type = player.getInventory().getItemInMainHand().getType();
        if (type.isAir() || !type.isItem()) {
            Msg.error(player, "Hold the item you want to use in your main hand.");
            return null;
        }
        return type;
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
        if (args.length < 1) {
            Msg.info(player, "Usage: /duelset <arena number> [name]  (run it twice: left side, then right side)");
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
        DuelManager manager = plugin.getDuelManager();
        if (manager.isArenaInUse(id)) {
            Msg.error(player, "Arena " + id + " is currently in use.");
            return;
        }

        String name = null;
        if (args.length > 1) {
            name = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
            if (name.matches("\\d+")) {
                Msg.error(player, "The arena name cannot be only a number.");
                return;
            }
            Arena existing = manager.findArena(name);
            if (existing != null && existing.id != id) {
                Msg.error(player, "Another arena already uses that name.");
                return;
            }
        }

        String point = manager.setPoint(id, player.getLocation(), name);
        Arena arena = manager.getArena(id);
        Msg.ok(player, "Arena " + id + " (" + arena.plainName() + "): point " + point + " saved.");
    }

    private void duelItemSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "Only players can use this command.");
            return;
        }
        if (args.length == 0) {
            ArenaMenu.open(plugin, player);
            return;
        }
        DuelManager manager = plugin.getDuelManager();
        Arena arena = manager.findArena(String.join(" ", args));
        if (arena == null) {
            Msg.error(player, "Arena not found.");
            return;
        }
        Material type = player.getInventory().getItemInMainHand().getType();
        if (type.isAir() || !type.isItem()) {
            Msg.error(player, "Hold the block or item you want to use as the arena icon.");
            return;
        }
        manager.setIcon(arena.id, type);
        Msg.ok(player, "Icon of " + arena.plainName() + " set to " + type.name() + ".");
    }

    private void duelRem(CommandSender sender, String[] args) {
        if (args.length < 1) {
            Msg.info(sender, "Usage: /duelrem <arena name or number>");
            return;
        }
        DuelManager manager = plugin.getDuelManager();
        Arena arena = manager.findArena(String.join(" ", args));
        if (arena == null) {
            Msg.error(sender, "Arena not found.");
            return;
        }
        if (manager.isArenaInUse(arena.id)) {
            Msg.error(sender, "Arena " + arena.id + " is currently in use.");
            return;
        }
        String label = arena.plainName();
        manager.removeArena(arena.id);
        Msg.ok(sender, "Arena " + arena.id + " (" + label + ") was deleted.");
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
            switch (name) {
                case "duelnames" -> {
                    for (int i = 1; i <= 7; i++) {
                        result.add(String.valueOf(i));
                    }
                }
                case "duelmenu" -> result.addAll(List.of("pane", "time", "reset", "preview"));
                case "duelset" -> {
                    for (int id : plugin.getDuelManager().getArenaIds()) {
                        result.add(String.valueOf(id));
                    }
                }
                case "duelitemset", "duelrem" -> {
                    for (Arena arena : plugin.getDuelManager().getArenas()) {
                        result.add(String.valueOf(arena.id));
                        if (arena.name != null && !arena.name.isBlank()) {
                            result.add(arena.name);
                        }
                    }
                }
                case "itemdrop" -> result.addAll(List.of("0", "1", "2", "3", "5", "8", "10"));
                default -> {
                }
            }
        } else if (args.length == 2 && name.equals("duelmenu")) {
            if (args[0].equalsIgnoreCase("pane")) {
                for (int i = 1; i <= 7; i++) {
                    result.add(String.valueOf(i));
                }
            } else if (args[0].equalsIgnoreCase("time")) {
                result.addAll(List.of("5", "10", "15"));
            }
        }
        return result;
    }
}
