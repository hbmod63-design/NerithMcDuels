package dev.duels;

import org.bukkit.Material;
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
        for (String name : new String[]{"duelnames", "duelmenu", "duelback", "duelset", "duelitemset", "duelrem", "itemdrop"}) {
            getCommand(name).setExecutor(admin);
            getCommand(name).setTabCompleter(admin);
        }

        getServer().getPluginManager().registerEvents(new DuelMenu(this), this);
        getServer().getPluginManager().registerEvents(new ArenaMenu(this), this);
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

    public Material getPaneMaterial(int slot) {
        return readMaterial("menu.panes." + slot, Material.LIME_STAINED_GLASS_PANE);
    }

    public Material getTimeMaterial(int minutes) {
        return readMaterial("menu.time." + minutes, Material.CLOCK);
    }

    private Material readMaterial(String path, Material fallback) {
        String value = getConfig().getString(path);
        if (value == null) {
            return fallback;
        }
        Material material = Material.matchMaterial(value);
        if (material == null || material.isAir() || !material.isItem()) {
            return fallback;
        }
        return material;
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
