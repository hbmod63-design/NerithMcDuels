package dev.duels;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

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
}
