package dev.duels;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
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

import java.util.UUID;

public final class DuelMenu implements Listener {

    static final int MENU_SIZE = 27;
    static final int EDITABLE_SIZE = 18; // slots 0-17 can be customised with /duelsGui
    static final int SLOT_5 = 11;
    static final int SLOT_10 = 13;
    static final int SLOT_15 = 15;

    private static final class Holder implements InventoryHolder {
        private final UUID target;
        private Inventory inventory;

        private Holder(UUID target) {
            this.target = target;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final DuelsPlugin plugin;

    public DuelMenu(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    public static void open(DuelsPlugin plugin, Player player, Player target) {
        Holder holder = new Holder(target.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, MENU_SIZE,
                Component.text("Duel Menu", NamedTextColor.DARK_GREEN));
        holder.inventory = inventory;
        fill(plugin, inventory);
        player.openInventory(inventory);
    }

    /** Fills slots 0-17 from the saved layout (red/green panes follow the arena state). */
    public static void fill(DuelsPlugin plugin, Inventory inventory) {
        DuelManager manager = plugin.getDuelManager();
        for (int slot = 0; slot < EDITABLE_SIZE; slot++) {
            inventory.setItem(slot, menuItem(plugin, slot, manager.isArenaBusy(slot)));
        }
    }

    /** The item for a slot: saved item, default if never saved, or null if the slot was left empty. */
    public static ItemStack menuItem(DuelsPlugin plugin, int slot, boolean busy) {
        ItemStack item = savedItem(plugin, slot);
        if (item == null) {
            return null;
        }
        if (slot >= 1 && slot <= 7 && isPane(item)) {
            item.setType(busy ? Material.RED_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE);
            ItemMeta meta = item.getItemMeta();
            if (meta != null && !meta.hasDisplayName()) {
                meta.displayName(LegacyComponentSerializer.legacyAmpersand()
                        .deserialize(plugin.getGlassName(slot))
                        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
                item.setItemMeta(meta);
            }
        }
        return item;
    }

    static boolean isPane(ItemStack item) {
        return item.getType().name().endsWith("_STAINED_GLASS_PANE");
    }

    private static ItemStack savedItem(DuelsPlugin plugin, int slot) {
        Object raw = plugin.getConfig().get("duel-menu." + slot);
        if (raw == null) {
            return defaultItem(slot);
        }
        if (raw instanceof ItemStack stack) {
            return stack.clone();
        }
        return null; // "none" = the slot was left empty when saved
    }

    private static ItemStack defaultItem(int slot) {
        if (slot >= 1 && slot <= 7) {
            return new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        }
        if (slot == SLOT_5) {
            return timeItem(5);
        }
        if (slot == SLOT_10) {
            return timeItem(10);
        }
        if (slot == SLOT_15) {
            return timeItem(15);
        }
        return null;
    }

    private static ItemStack timeItem(int minutes) {
        ItemStack item = new ItemStack(Material.CLOCK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(minutes + " Minutes", NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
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
        int minutes = switch (event.getRawSlot()) {
            case SLOT_5 -> 5;
            case SLOT_10 -> 10;
            case SLOT_15 -> 15;
            default -> 0;
        };
        if (minutes == 0) {
            return;
        }
        player.closeInventory();
        Player target = Bukkit.getPlayer(holder.target);
        if (target == null) {
            Msg.error(player, "That player is no longer online.");
            return;
        }
        plugin.getDuelManager().sendRequest(player, target, minutes);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }
}
