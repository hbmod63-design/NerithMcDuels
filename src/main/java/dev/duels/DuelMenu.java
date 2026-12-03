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

    private static final int SLOT_5 = 11;
    private static final int SLOT_10 = 13;
    private static final int SLOT_15 = 15;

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
        Inventory inventory = Bukkit.createInventory(holder, 27,
                Component.text("Duel Menu", NamedTextColor.DARK_GREEN));
        holder.inventory = inventory;

        // 7 glass panes (slots 1-7), renamed with /duelnames.
        // Pane N = arena N: green when free, red while two players are dueling there.
        DuelManager manager = plugin.getDuelManager();
        for (int i = 1; i <= 7; i++) {
            Material material = manager.isArenaBusy(i)
                    ? Material.RED_STAINED_GLASS_PANE
                    : Material.LIME_STAINED_GLASS_PANE;
            ItemStack pane = new ItemStack(material);
            ItemMeta meta = pane.getItemMeta();
            meta.displayName(LegacyComponentSerializer.legacyAmpersand()
                    .deserialize(plugin.getGlassName(i))
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            pane.setItemMeta(meta);
            inventory.setItem(i, pane);
        }

        inventory.setItem(SLOT_5, timeItem(5));
        inventory.setItem(SLOT_10, timeItem(10));
        inventory.setItem(SLOT_15, timeItem(15));

        player.openInventory(inventory);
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
