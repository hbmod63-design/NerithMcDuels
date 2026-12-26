package dev.duels;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.UUID;

public final class DuelListener implements Listener {

    private final DuelsPlugin plugin;

    public DuelListener(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    private double margin() {
        return plugin.getConfig().getDouble("arena-boundary-margin", 30.0);
    }

    private void killForLeaving(Player player) {
        Msg.error(player, "You left the arena and died!");
        player.setHealth(0.0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) {
            return;
        }
        Player player = event.getPlayer();
        Duel duel = plugin.getDuelManager().getDuel(player.getUniqueId());
        if (duel == null) {
            return;
        }
        if (!duel.arena.contains(event.getTo(), margin())) {
            killForLeaving(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        Duel duel = plugin.getDuelManager().getDuel(player.getUniqueId());
        if (duel == null) {
            return;
        }
        Location to = event.getTo();
        if (duel.arena.contains(to, margin())) {
            return;
        }
        // Teleporting out of the arena mid-duel: cancel it and kill the player where they stand.
        event.setCancelled(true);
        killForLeaving(player);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        DuelManager manager = plugin.getDuelManager();

        Duel duel = manager.getDuel(id);
        if (duel != null) {
            if (plugin.getConfig().getBoolean("keep-items-on-duel-death", false)) {
                event.setKeepInventory(true);
                event.setKeepLevel(true);
                event.getDrops().clear();
                event.setDroppedExp(0);
            }
            manager.markRespawnBack(id);
            // The winner stays a few seconds to collect the loot.
            manager.end(duel, duel.other(id), null, true);
            return;
        }

        // Dying while queued just removes the player from the queue (they were never moved).
        manager.leaveQueue(player, false);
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
            // end() teleports both players back and gives the win to the opponent.
            manager.end(duel, duel.other(id), null);
        } else {
            manager.leaveQueue(player, false);
            manager.finishCollecting(id);
        }
        manager.clearRequests(id);
    }
}
