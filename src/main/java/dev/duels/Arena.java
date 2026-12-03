package dev.duels;

import org.bukkit.Location;

import java.util.UUID;

public final class Arena {

    public enum State {FREE, WAITING, BUSY}

    public final int id;
    public Location a;
    public Location b;
    public State state = State.FREE;
    public UUID waiting;

    public Arena(int id) {
        this.id = id;
    }

    public boolean isComplete() {
        return a != null && b != null;
    }
}
