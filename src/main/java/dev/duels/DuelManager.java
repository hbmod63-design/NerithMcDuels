package dev.duels;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class DuelManager {

    private record Request(UUID from, int minutes, long expiresAt) {
    }

    /** A winner who is still collecting loot before being teleported back. */
    private record Pending(UUID winner, BukkitTask task, Runnable action) {
    }

    private final DuelsPlugin plugin;
    private final Map<Integer, Arena> arenas = new TreeMap<>();
    private final Map<Integer, Integer> nextPoint = new HashMap<>(); // 0 = point A, 1 = point B
    private final Map<UUID, Duel> duels = new HashMap<>();
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Set<UUID> respawnBack = new HashSet<>();
    private final Set<UUID> collecting = new HashSet<>();
    private final List<Pending> pending = new ArrayList<>();
    private boolean shuttingDown;

    public DuelManager(DuelsPlugin plugin) {
        this.plugin = plugin;
        loadArenas();
    }

    // ------------------------------------------------------------------ arenas

    private void loadArenas() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("arenas");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            try {
                int id = Integer.parseInt(key);
                Arena arena = new Arena(id);
                arena.a = section.getLocation(key + ".a");
                arena.b = section.getLocation(key + ".b");
                arena.name = section.getString(key + ".name");
                Material icon = Material.matchMaterial(section.getString(key + ".icon", "GRASS_BLOCK"));
                if (icon != null && icon.isItem() && !icon.isAir()) {
                    arena.icon = icon;
                }
                arenas.put(id, arena);
                nextPoint.put(id, arena.a != null && arena.b == null ? 1 : 0);
            } catch (NumberFormatException ignored) {
                // not an arena id
            }
        }
    }

    public boolean isArenaInUse(int id) {
        Arena arena = arenas.get(id);
        return arena != null && arena.state != Arena.State.FREE;
    }

    public Set<Integer> getArenaIds() {
        return new LinkedHashSet<>(arenas.keySet());
    }

    public List<Arena> getArenas() {
        return new ArrayList<>(arenas.values());
    }

    public Arena getArena(int id) {
        return arenas.get(id);
    }

    /** Finds an arena by its name (case-insensitive) or by its number. */
    public Arena findArena(String input) {
        for (Arena arena : arenas.values()) {
            if (arena.name != null && arena.name.equalsIgnoreCase(input)) {
                return arena;
            }
        }
        try {
            return arenas.get(Integer.parseInt(input.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Sets point A, then point B, then A again... Optionally sets the arena name.
     * Returns a description of the point that was set.
     */
    public String setPoint(int id, Location location, String name) {
        Arena arena = arenas.computeIfAbsent(id, Arena::new);
        int index = nextPoint.getOrDefault(id, 0);
        if (index == 0) {
            arena.a = location.clone();
        } else {
            arena.b = location.clone();
        }
        nextPoint.put(id, 1 - index);

        if (name != null && !name.isBlank()) {
            arena.name = name;
            plugin.getConfig().set("arenas." + id + ".name", name);
        }
        plugin.getConfig().set("arenas." + id + ".a", arena.a);
        plugin.getConfig().set("arenas." + id + ".b", arena.b);
        plugin.getConfig().set("arenas." + id + ".icon", arena.icon.name());
        plugin.saveConfig();

        return index == 0 ? "A (left side)" : "B (right side)";
    }

    public boolean setIcon(int id, Material material) {
        Arena arena = arenas.get(id);
        if (arena == null) {
            return false;
        }
        arena.icon = material;
        plugin.getConfig().set("arenas." + id + ".icon", material.name());
        plugin.saveConfig();
        return true;
    }

    public void removeArena(int id) {
        arenas.remove(id);
        nextPoint.remove(id);
        plugin.getConfig().set("arenas." + id, null);
        plugin.saveConfig();
    }

    private Arena pickFree() {
        List<Arena> free = new ArrayList<>();
        for (Arena arena : arenas.values()) {
            if (arena.state == Arena.State.FREE && arena.isComplete()) {
                free.add(arena);
            }
        }
        if (free.isEmpty()) {
            return null;
        }
        return free.get(ThreadLocalRandom.current().nextInt(free.size()));
    }

    // ------------------------------------------------------------------ helpers

    public Duel getDuel(UUID id) {
        return duels.get(id);
    }

    /** Busy = in a duel or collecting loot. Players waiting in the queue are NOT busy (they can get requests). */
    public boolean isBusy(UUID id) {
        return duels.containsKey(id) || collecting.contains(id);
    }

    public void markRespawnBack(UUID id) {
        respawnBack.add(id);
    }

    public boolean consumeRespawnBack(UUID id) {
        return respawnBack.remove(id);
    }

    public void clearRequests(UUID id) {
        requests.remove(id);
        requests.values().removeIf(r -> r.from().equals(id));
    }

    public Location getBackLocation() {
        Location back = plugin.getConfig().getLocation("back-location");
        if (back == null) {
            back = Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        return back.clone();
    }

    public void teleportBack(Player player) {
        player.teleport(getBackLocation());
    }

    private boolean checkAvailable(Player player) {
        if (duels.containsKey(player.getUniqueId())) {
            Msg.error(player, "You are already in a duel.");
            return false;
        }
        if (collecting.contains(player.getUniqueId())) {
            Msg.error(player, "Please wait until you finish collecting your loot.");
            return false;
        }
        if (!plugin.isInSpawn(player)) {
            Msg.error(player, "You are not in the spawn region.");
            return false;
        }
        return true;
    }

    private void giveRegen(Player player) {
        // High amplifier = heals every tick, so hearts fill up within ~1 second.
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20, 10, false, false, false));
    }

    // ------------------------------------------------------------------ challenges

    public void challenge(Player player, String targetName) {
        if (!checkAvailable(player)) {
            return;
        }
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            Msg.error(player, "Player not found.");
            return;
        }
        if (target.equals(player)) {
            Msg.error(player, "You cannot duel yourself.");
            return;
        }
        if (isBusy(target.getUniqueId())) {
            Msg.error(player, target.getName() + " is busy right now.");
            return;
        }
        if (!plugin.isInSpawn(target)) {
            Msg.error(player, target.getName() + " is not in the spawn region.");
            return;
        }
        DuelMenu.open(plugin, player, target);
    }

    public void sendRequest(Player from, Player to, int minutes) {
        if (from.equals(to)) {
            Msg.error(from, "You cannot duel yourself.");
            return;
        }
        if (!checkAvailable(from)) {
            return;
        }
        if (isBusy(to.getUniqueId()) || !plugin.isInSpawn(to)) {
            Msg.error(from, to.getName() + " is not available.");
            return;
        }
        long timeout = plugin.getConfig().getInt("request-timeout-seconds", 30) * 1000L;
        requests.put(to.getUniqueId(), new Request(from.getUniqueId(), minutes, System.currentTimeMillis() + timeout));

        Msg.ok(from, "Duel request (" + minutes + " minutes) sent to " + to.getName() + ".");
        to.sendMessage(Component.text(from.getName() + " challenged you to a " + minutes + " minute duel. ",
                        NamedTextColor.YELLOW)
                .append(Component.text("[ACCEPT]", NamedTextColor.GREEN, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/duel accept")))
                .append(Component.space())
                .append(Component.text("[DENY]", NamedTextColor.RED, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/duel deny"))));
    }

    public void accept(Player target) {
        Request request = requests.remove(target.getUniqueId());
        if (request == null || request.expiresAt() < System.currentTimeMillis()) {
            Msg.error(target, "You have no pending duel request.");
            return;
        }
        Player from = Bukkit.getPlayer(request.from());
        if (from == null) {
            Msg.error(target, "That player is no longer online.");
            return;
        }
        if (!checkAvailable(target)) {
            return;
        }
        if (isBusy(from.getUniqueId()) || !plugin.isInSpawn(from)) {
            Msg.error(target, from.getName() + " is no longer available.");
            return;
        }
        Arena arena = pickFree();
        if (arena == null) {
            Msg.error(target, "All arenas are busy right now.");
            Msg.error(from, "All arenas are busy right now.");
            return;
        }
        startDuel(arena, from, target, request.minutes());
    }

    public void deny(Player target) {
        Request request = requests.remove(target.getUniqueId());
        if (request == null) {
            Msg.error(target, "You have no pending duel request.");
            return;
        }
        Msg.info(target, "Duel request denied.");
        Player from = Bukkit.getPlayer(request.from());
        if (from != null) {
            Msg.error(from, target.getName() + " denied your duel request.");
        }
    }

    // ------------------------------------------------------------------ queue

    /** Joins the queue. The player stays where they are until an opponent is found. */
    public void queue(Player player) {
        if (!checkAvailable(player)) {
            return;
        }
        if (queue.contains(player.getUniqueId())) {
            Msg.error(player, "You are already in the queue. Use /duel leave to cancel.");
            return;
        }
        queue.add(player.getUniqueId());
        Msg.info(player, "You joined the queue. You will be teleported when an opponent is found. "
                + "You can still receive duel requests. (/duel leave to cancel)");
        tryMatch();
    }

    public boolean leaveQueue(Player player, boolean notify) {
        boolean removed = queue.remove(player.getUniqueId());
        if (removed && notify) {
            Msg.info(player, "You left the queue.");
        }
        return removed;
    }

    private void cleanQueue() {
        Iterator<UUID> it = queue.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline() || player.isDead() || isBusy(id)) {
                it.remove();
                continue;
            }
            if (!plugin.isInSpawn(player)) {
                it.remove();
                Msg.error(player, "You were removed from the queue because you left the spawn region.");
            }
        }
    }

    /** Matches queued players two by two while free arenas are available. */
    public void tryMatch() {
        if (shuttingDown) {
            return;
        }
        int minutes = plugin.getConfig().getInt("queue-duration-minutes", 10);
        while (true) {
            cleanQueue();
            if (queue.size() < 2) {
                return;
            }
            Arena arena = pickFree();
            if (arena == null) {
                return;
            }
            Iterator<UUID> it = queue.iterator();
            Player one = Bukkit.getPlayer(it.next());
            Player two = Bukkit.getPlayer(it.next());
            if (one == null || two == null) {
                return;
            }
            startDuel(arena, one, two, minutes);
        }
    }

    // ------------------------------------------------------------------ duel lifecycle

    private void startDuel(Arena arena, Player one, Player two, int minutes) {
        queue.remove(one.getUniqueId());
        queue.remove(two.getUniqueId());
        requests.remove(one.getUniqueId());
        requests.remove(two.getUniqueId());

        arena.state = Arena.State.BUSY;
        arena.waiting = null;

        // Teleport first, register the duel after (the arena-leave check must not see these teleports).
        boolean flip = ThreadLocalRandom.current().nextBoolean();
        one.teleport((flip ? arena.a : arena.b).clone());
        two.teleport((flip ? arena.b : arena.a).clone());

        Duel duel = new Duel(arena, one.getUniqueId(), two.getUniqueId());
        duels.put(one.getUniqueId(), duel);
        duels.put(two.getUniqueId(), duel);

        giveRegen(one);
        giveRegen(two);

        Msg.ok(one, "Duel started against " + two.getName() + " (" + minutes + " minutes).");
        Msg.ok(two, "Duel started against " + one.getName() + " (" + minutes + " minutes).");

        duel.task = Bukkit.getScheduler().runTaskLater(plugin,
                () -> end(duel, null, "Time is up! The duel ended in a draw."),
                minutes * 60L * 20L);
    }

    public void draw(Player player) {
        UUID id = player.getUniqueId();
        Duel duel = duels.get(id);
        if (duel == null) {
            Msg.error(player, "You are not in a duel.");
            return;
        }
        if (duel.drawOffer != null && !duel.drawOffer.equals(id)) {
            end(duel, null, "The duel ended in a draw by agreement.");
            return;
        }
        if (id.equals(duel.drawOffer)) {
            Msg.info(player, "You already offered a draw.");
            return;
        }
        duel.drawOffer = id;
        Msg.info(player, "Draw offer sent.");
        Player other = Bukkit.getPlayer(duel.other(id));
        if (other != null) {
            other.sendMessage(Component.text(player.getName() + " offers a draw. ", NamedTextColor.YELLOW)
                    .append(Component.text("[ACCEPT]", NamedTextColor.GREEN, TextDecoration.BOLD)
                            .clickEvent(ClickEvent.runCommand("/duel draw"))));
        }
    }

    /** Ends a duel immediately. winner == null means a draw (drawMessage is shown). */
    public void end(Duel duel, UUID winner, String drawMessage) {
        end(duel, winner, drawMessage, false);
    }

    /**
     * Ends a duel. When delayedWinner is true and there is a winner, the winner stays in the
     * arena for loot-collect-seconds before being teleported back, and the arena stays busy.
     */
    public void end(Duel duel, UUID winner, String drawMessage, boolean delayedWinner) {
        if (duel.ended) {
            return;
        }
        duel.ended = true;
        if (duel.task != null) {
            duel.task.cancel();
        }
        duels.remove(duel.p1);
        duels.remove(duel.p2);

        boolean collect = delayedWinner && winner != null;
        int seconds = Math.max(1, plugin.getConfig().getInt("loot-collect-seconds", 10));
        if (!collect) {
            duel.arena.state = Arena.State.FREE;
            duel.arena.waiting = null;
        }

        for (UUID id : new UUID[]{duel.p1, duel.p2}) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            if (winner == null) {
                Msg.info(player, drawMessage);
            } else if (id.equals(winner)) {
                Msg.ok(player, "You won the duel!");
                if (collect) {
                    Msg.info(player, "You have " + seconds + " seconds to collect the loot.");
                }
            } else {
                Msg.error(player, "You lost the duel.");
            }

            if (collect && id.equals(winner)) {
                continue; // the winner is teleported after the loot timer
            }
            if (respawnBack.contains(id) || player.isDead()) {
                respawnBack.add(id);
            } else {
                teleportBack(player);
            }
        }

        if (collect) {
            startCollecting(duel.arena, winner, seconds);
        } else {
            tryMatch();
        }
    }

    private void startCollecting(Arena arena, UUID winner, int seconds) {
        collecting.add(winner);
        Runnable finish = () -> {
            pending.removeIf(p -> p.winner().equals(winner));
            collecting.remove(winner);
            arena.state = Arena.State.FREE;
            arena.waiting = null;
            Player player = Bukkit.getPlayer(winner);
            if (player != null && player.isOnline() && !player.isDead() && !duels.containsKey(winner)) {
                teleportBack(player);
            }
            tryMatch();
        };
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, finish, seconds * 20L);
        pending.add(new Pending(winner, task, finish));
    }

    /** Immediately finishes the loot timer of a winner (e.g. when they disconnect). */
    public void finishCollecting(UUID id) {
        for (Pending p : new ArrayList<>(pending)) {
            if (p.winner().equals(id)) {
                p.task().cancel();
                p.action().run();
            }
        }
    }

    public void shutdown() {
        shuttingDown = true;
        for (Pending p : new ArrayList<>(pending)) {
            p.task().cancel();
            p.action().run();
        }
        for (Duel duel : new HashSet<>(duels.values())) {
            end(duel, null, "The server is shutting down. The duel was cancelled.");
        }
        queue.clear();
    }
}
