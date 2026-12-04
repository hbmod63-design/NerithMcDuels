package dev.duels;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuelsPlugin extends JavaPlugin {

    private DuelManager duelManager;
    private WorldGuardHook worldGuardHook;
    private double itemDropLevel;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        itemDropLevel = getConfig().getDouble("item-drop-level", 1.0);

        if (getServer().getPluginManager().getPlugin("WorldGuard") != null) {
            worldGuardHook = new WorldGuardHook();
        } else {
            getLogger().warning("WorldGuard not found - the spawn region check is disabled.");
        }

        duelManager = new DuelManager(this);

        DuelCommand duelCommand = new DuelCommand(this);
        getCommand("duel").setExecutor(duelCommand);
        getCommand("duel").setTabCompleter(duelCommand);

        AdminCommands admin = new AdminCommands(this);
        for (String name : new String[]{"duelnames", "duelback", "duelset", "itemdrop"}) {
            getCommand(name).setExecutor(admin);
            getCommand(name).setTabCompleter(admin);
        }

        DuelMenuEditor menuEditor = new DuelMenuEditor(this);
        getCommand("duelsgui").setExecutor(menuEditor);

        getServer().getPluginManager().registerEvents(new DuelMenu(this), this);
        getServer().getPluginManager().registerEvents(menuEditor, this);
        getServer().getPluginManager().registerEvents(new DuelListener(this), this);
        getServer().getPluginManager().registerEvents(new DropListener(this), this);
    }

    @Override
    public void onDisable() {
        if (duelManager != null) {
            duelManager.shutdown();
        }
    }

    public DuelManager getDuelManager() {
        return duelManager;
    }

    public double getItemDropLevel() {
        return itemDropLevel;
    }

    public void setItemDropLevel(double level) {
        this.itemDropLevel = level;
        getConfig().set("item-drop-level", level);
        saveConfig();
    }

    public String getGlassName(int slot) {
        return getConfig().getString("glass-names." + slot, "&aSlot " + slot);
    }

    public boolean isInSpawn(Player player) {
        if (worldGuardHook == null) {
            return true;
        }
        try {
            return worldGuardHook.isInRegion(player, getConfig().getString("spawn-region", "spawn"));
        } catch (Throwable t) {
            getLogger().warning("WorldGuard region check failed: " + t.getMessage());
            return false;
        }
    }
}
