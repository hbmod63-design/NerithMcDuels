package dev.duels;

import org.bukkit.Location;
import org.bukkit.Material;

import java.util.UUID;

public final class Arena {

    public enum State {FREE, WAITING, BUSY}

    public final int id;
    public Location a;
    public Location b;
    public String name;
    public Material icon = Material.GRASS_BLOCK;
    public State state = State.FREE;
    public UUID waiting;

    public Arena(int id) {
        this.id = id;
    }

    public boolean isComplete() {
        return a != null && b != null;
    }

    /** Name with & color codes (or "Arena N" when no name was set). */
    public String displayName() {
        return name != null && !name.isBlank() ? name : "Arena " + id;
    }

    /** Name without color codes. */
    public String plainName() {
        return displayName().replaceAll("(?i)&[0-9a-fk-or]", "");
    }

    /** True when the location is inside the box around both spawn points, expanded by margin blocks. */
    public boolean contains(Location loc, double margin) {
        if (!isComplete() || loc == null || loc.getWorld() == null || !loc.getWorld().equals(a.getWorld())) {
            return false;
        }
        double minX = Math.min(a.getX(), b.getX()) - margin;
        double maxX = Math.max(a.getX(), b.getX()) + margin;
        double minY = Math.min(a.getY(), b.getY()) - margin;
        double maxY = Math.max(a.getY(), b.getY()) + margin;
        double minZ = Math.min(a.getZ(), b.getZ()) - margin;
        double maxZ = Math.max(a.getZ(), b.getZ()) + margin;
        return loc.getX() >= minX && loc.getX() <= maxX
                && loc.getY() >= minY && loc.getY() <= maxY
                && loc.getZ() >= minZ && loc.getZ() <= maxZ;
    }
}
