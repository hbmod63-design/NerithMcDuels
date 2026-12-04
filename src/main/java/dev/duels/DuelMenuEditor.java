package dev.duels;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** /duelsgui - lets an admin edit the items of the duel menu. Save applies to everyone. */
public final class DuelMenuEditor implements CommandExecutor, Listener {

    private static final int SIZE = 27;
    private static final int CANCEL_SLOT = 18; // bottom-left
    private static final int SAVE_SLOT = 26;   // bottom-right

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final DuelsPlugin plugin;

    public DuelMenuEditor(DuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        open(player);
        return true;
    }

    private void open(Player player) {
        Holder holder = new Holder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                Component.text("Edit Duel Menu", NamedTextColor.DARK_AQUA));
        holder.inventory = inventory;

        // Editable area: slots 0-17 show the current menu layout.
        for (int slot = 0; slot < CANCEL_SLOT; slot++) {
            inventory.setItem(slot, DuelMenu.menuItem(plugin, slot, false));
        }
        // Control row: gray filler, red Cancel (left), green Save (right).
        for (int slot = CANCEL_SLOT + 1; slot < SAVE_SLOT; slot++) {
            inventory.setItem(slot, control(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.DARK_GRAY));
        }
        inventory.setItem(CANCEL_SLOT, control(Material.RED_STAINED_GLASS_PANE, "Cancel", NamedTextColor.RED));
        inventory.setItem(SAVE_SLOT, control(Material.LIME_STAINED_GLASS_PANE, "Save", NamedTextColor.GREEN));

        player.openInventory(inventory);
    }

    private static ItemStack control(Material material, String name, NamedTextColor color) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, color, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return;
        }
        boolean clickedTop = event.getClickedInventory() == top;
        if (!clickedTop) {
            // Shift-clicking from the player's own inventory must not push items into the control row.
            if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                event.setCancelled(true);
            }
            return;
        }

        int slot = event.getRawSlot();
        if (slot < CANCEL_SLOT) {
            return; // editable area
        }

        event.setCancelled(true);
        if (slot == CANCEL_SLOT) {
            player.closeInventory();
            Msg.info(player, "Edit cancelled. Nothing was changed.");
        } else if (slot == SAVE_SLOT) {
            save(top);
            player.closeInventory();
            Msg.ok(player, "Duel menu saved. Everyone will see it on their next /duel.");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder)) {
            return;
        }
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < top.getSize() && rawSlot >= CANCEL_SLOT) {
                event.setCancelled(true);
                return;
            }
        }
    }

    private void save(Inventory inventory) {
        for (int slot = 0; slot < CANCEL_SLOT; slot++) {
            String path = "duel-menu." + slot;
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                plugin.getConfig().set(path, "none");
                continue;
            }
            ItemStack copy = item.clone();
            // Pane names stay controlled by /duelnames, so they are not saved.
            if (DuelMenu.isPane(copy)) {
                ItemMeta meta = copy.getItemMeta();
                if (meta != null) {
                    meta.displayName(null);
                    copy.setItemMeta(meta);
                }
            }
            plugin.getConfig().set(path, copy);
        }
        plugin.saveConfig();
    }
}
