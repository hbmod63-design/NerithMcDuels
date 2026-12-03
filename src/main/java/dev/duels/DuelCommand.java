package dev.duels;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DuelCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("queue", "leave", "draw", "accept", "deny");

    private final DuelsPlugin plugin;

    public DuelCommand(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.error(sender, "Only players can use this command.");
            return true;
        }
        if (args.length == 0) {
            Msg.info(player, "Usage: /duel <player|queue|leave|draw|accept|deny>");
            return true;
        }

        DuelManager manager = plugin.getDuelManager();
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "queue" -> manager.queue(player);
            case "leave" -> {
                if (!manager.leaveQueue(player, true)) {
                    Msg.error(player, "You are not in the queue.");
                }
            }
            case "draw" -> manager.draw(player);
            case "accept" -> manager.accept(player);
            case "deny" -> manager.deny(player);
            default -> manager.challenge(player, args[0]);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.equals(sender) && online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                result.add(online.getName());
            }
        }
        for (String sub : SUBCOMMANDS) {
            if (sub.startsWith(prefix)) {
                result.add(sub);
            }
        }
        return result;
    }
}
