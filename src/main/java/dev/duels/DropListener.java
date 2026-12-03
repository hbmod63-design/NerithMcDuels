package dev.duels;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Controls how strongly items dropped on player death scatter.
 * factor = level / 5  (level 5 = vanilla, 1 = 20%, 0 = no horizontal scatter).
 */
public final class DropListener implements Listener {

    private record DeathRecord(World world, Location location, int tick) {
    }

    private final DuelsPlugin plugin;
    private final List<DeathRecord> records = new ArrayList<>();

    public DropListener(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (event.getDrops().isEmpty()) {
            return;
        }
        Location location = event.getEntity().getLocation();
        records.add(new DeathRecord(location.getWorld(), location, Bukkit.getCurrentTick()));
    }

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent event) {
        if (records.isEmpty()) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        records.removeIf(record -> now - record.tick() > 1);

        Item item = event.getEntity();
        for (DeathRecord record : records) {
            if (record.world().equals(item.getWorld())
                    && record.location().distanceSquared(item.getLocation()) <= 9.0) {
                double factor = plugin.getItemDropLevel() / 5.0;
                Vector velocity = item.getVelocity();
                item.setVelocity(new Vector(velocity.getX() * factor, velocity.getY(), velocity.getZ() * factor));
                return;
            }
        }
    }
}
