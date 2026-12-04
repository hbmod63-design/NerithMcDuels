package dev.duels;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.Locale;
import java.util.UUID;

public final class DuelListener implements Listener {

    private final DuelsPlugin plugin;

    public DuelListener(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        DuelManager manager = plugin.getDuelManager();

        Duel duel = manager.getDuel(id);
        if (duel != null) {
            if (plugin.getConfig().getBoolean("keep-items-on-duel-death", true)) {
                event.setKeepInventory(true);
                event.setKeepLevel(true);
                event.getDrops().clear();
                event.setDroppedExp(0);
            }
            manager.markRespawnBack(id);
            manager.end(duel, duel.other(id), null);
            return;
        }

        if (manager.leaveQueue(player, false)) {
            manager.markRespawnBack(id);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (plugin.getDuelManager().consumeRespawnBack(event.getPlayer().getUniqueId())) {
            event.setRespawnLocation(plugin.getDuelManager().getBackLocation());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        DuelManager manager = plugin.getDuelManager();

        Duel duel = manager.getDuel(id);
        if (duel != null) {
            manager.teleportBack(player);
            manager.end(duel, duel.other(id), null);
        } else {
            manager.leaveQueue(player, true);
        }
        manager.clearRequests(id);
    }

    /** Blocks /spawn (from any plugin) while the player is in a duel or the queue. */
    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getDuelManager().isBusy(player.getUniqueId())) {
            return;
        }
        String label = event.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1); // handles /essentials:spawn etc.
        }
        if (!label.equals("spawn")) {
            return;
        }
        event.setCancelled(true);
        Msg.error(player, "You cannot use /spawn while in a duel or the queue.");
    }

    /** Cancels the queue automatically if a queued player leaves the spawn area. */
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) {
            return;
        }
        Player player = event.getPlayer();
        DuelManager manager = plugin.getDuelManager();
        if (!manager.isQueued(player.getUniqueId()) || plugin.isInSpawn(player)) {
            return;
        }
        manager.leaveQueue(player, false);
        Msg.error(player, "Queue cancelled: you left the spawn area.");
    }
}
