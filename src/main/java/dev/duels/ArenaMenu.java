package dev.duels;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Admin menu that lists every arena. Clicking an arena teleports the admin to it. */
public final class ArenaMenu implements Listener {

    private static final class Holder implements InventoryHolder {
        private final List<Integer> ids = new ArrayList<>();
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final DuelsPlugin plugin;

    public ArenaMenu(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    public static void open(DuelsPlugin plugin, Player player) {
        List<Arena> arenas = plugin.getDuelManager().getArenas();
        if (arenas.isEmpty()) {
            Msg.error(player, "No arenas have been created yet. Use /duelset <number> [name].");
            return;
        }
        Holder holder = new Holder();
        int count = Math.min(54, arenas.size());
        int size = ((count + 8) / 9) * 9;
        Inventory inventory = Bukkit.createInventory(holder, size,
                Component.text("Duel Arenas", NamedTextColor.DARK_GREEN));
        holder.inventory = inventory;

        for (Arena arena : arenas) {
            if (holder.ids.size() >= 54) {
                break;
            }
            holder.ids.add(arena.id);
            inventory.setItem(holder.ids.size() - 1, arenaItem(arena));
        }
        player.openInventory(inventory);
    }

    private static ItemStack arenaItem(Arena arena) {
        Material type = arena.icon != null && arena.icon.isItem() && !arena.icon.isAir()
                ? arena.icon : Material.GRASS_BLOCK;
        ItemStack item = new ItemStack(type);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(LegacyComponentSerializer.legacyAmpersand()
                .deserialize(arena.displayName())
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));

        String status;
        NamedTextColor statusColor;
        if (!arena.isComplete()) {
            status = "Incomplete (a point is missing)";
            statusColor = NamedTextColor.RED;
        } else if (arena.state == Arena.State.FREE) {
            status = "Free";
            statusColor = NamedTextColor.GREEN;
        } else {
            status = "In use";
            statusColor = NamedTextColor.GOLD;
        }
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Arena #" + arena.id, NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("Status: ", NamedTextColor.GRAY)
                .append(Component.text(status, statusColor))
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("Click to teleport", NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= holder.ids.size()) {
            return;
        }
        player.closeInventory();

        if (!player.hasPermission("duels.admin")) {
            Msg.error(player, "You do not have permission to do that.");
            return;
        }
        DuelManager manager = plugin.getDuelManager();
        if (manager.isBusy(player.getUniqueId())) {
            Msg.error(player, "You cannot teleport while you are in a duel or queue.");
            return;
        }
        Arena arena = manager.getArena(holder.ids.get(slot));
        if (arena == null) {
            Msg.error(player, "That arena no longer exists.");
            return;
        }
        Location target = arena.a != null ? arena.a : arena.b;
        if (target == null) {
            Msg.error(player, "That arena has no points yet.");
            return;
        }
        player.teleport(target.clone());
        Msg.ok(player, "Teleported to " + arena.plainName() + ".");
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }
}
