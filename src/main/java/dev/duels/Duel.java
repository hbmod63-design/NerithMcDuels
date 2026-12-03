package dev.duels;

import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

public final class Duel {

    public final Arena arena;
    public final UUID p1;
    public final UUID p2;
    public BukkitTask task;
    public UUID drawOffer;
    public boolean ended;

    public Duel(Arena arena, UUID p1, UUID p2) {
        this.arena = arena;
        this.p1 = p1;
        this.p2 = p2;
    }

    public UUID other(UUID id) {
        return id.equals(p1) ? p2 : p1;
    }
}
