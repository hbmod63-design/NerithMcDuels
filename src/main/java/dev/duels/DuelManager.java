package dev.duels;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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

    private final DuelsPlugin plugin;
    private final Map<Integer, Arena> arenas = new TreeMap<>();
    private final Map<Integer, Integer> nextPoint = new HashMap<>(); // 0 = point A, 1 = point B
    private final Map<UUID, Duel> duels = new HashMap<>();
    private final Map<UUID, Arena> waiting = new HashMap<>();
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Set<UUID> respawnBack = new HashSet<>();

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

    public boolean isArenaBusy(int id) {
        Arena arena = arenas.get(id);
        return arena != null && arena.state == Arena.State.BUSY;
    }

    public Set<Integer> getArenaIds() {
        return new LinkedHashSet<>(arenas.keySet());
    }

    /** Sets point A, then point B, then A again... Returns a description of the point that was set. */
    public String setPoint(int id, Location location) {
        Arena arena = arenas.computeIfAbsent(id, Arena::new);
        int index = nextPoint.getOrDefault(id, 0);
        if (index == 0) {
            arena.a = location.clone();
        } else {
            arena.b = location.clone();
        }
        nextPoint.put(id, 1 - index);

        plugin.getConfig().set("arenas." + id + ".a", arena.a);
        plugin.getConfig().set("arenas." + id + ".b", arena.b);
        plugin.saveConfig();

        return index == 0 ? "A (left side)" : "B (right side)";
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

    public boolean isBusy(UUID id) {
        return duels.containsKey(id) || waiting.containsKey(id);
    }

    public boolean isQueued(UUID id) {
        return waiting.containsKey(id);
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
        if (waiting.containsKey(player.getUniqueId())) {
            Msg.error(player, "You are already in the queue. Use /duel leave to cancel.");
            return false;
        }
        if (!plugin.isInSpawn(player)) {
            Msg.error(player, "You are not in the spawn region.");
            return false;
        }
        return true;
    }

    private void giveRegen(Player player) {
        // Amplifier 255 (max) for 1 second (20 ticks) = instant full heal.
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20, 255, false, false, false));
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
        to.sendMessage(Component.text("Or type /duel accept or /duel deny (expires in "
                + (timeout / 1000L) + " seconds).", NamedTextColor.GRAY));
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

    public void queue(Player player) {
        if (!checkAvailable(player)) {
            return;
        }
        int minutes = plugin.getConfig().getInt("queue-duration-minutes", 10);

        for (Arena arena : new ArrayList<>(arenas.values())) {
            if (arena.state != Arena.State.WAITING) {
                continue;
            }
            Player other = arena.waiting == null ? null : Bukkit.getPlayer(arena.waiting);
            if (other == null || !other.isOnline()) {
                waiting.remove(arena.waiting);
                arena.state = Arena.State.FREE;
                arena.waiting = null;
                continue;
            }
            startDuel(arena, other, player, minutes);
            return;
        }

        Arena arena = pickFree();
        if (arena == null) {
            Msg.error(player, "All arenas are busy right now.");
            return;
        }
        // The player stays at spawn until an opponent joins the queue.
        arena.state = Arena.State.WAITING;
        arena.waiting = player.getUniqueId();
        waiting.put(player.getUniqueId(), arena);
        Msg.info(player, "You joined the queue. Waiting for an opponent... (/duel leave to cancel)");
    }

    public boolean leaveQueue(Player player, boolean teleport) {
        Arena arena = waiting.remove(player.getUniqueId());
        if (arena == null) {
            return false;
        }
        arena.state = Arena.State.FREE;
        arena.waiting = null;
        if (teleport) {
            teleportBack(player);
            Msg.info(player, "You left the queue.");
        }
        return true;
    }

    // ------------------------------------------------------------------ duel lifecycle

    private void startDuel(Arena arena, Player one, Player two, int minutes) {
        waiting.remove(one.getUniqueId());
        waiting.remove(two.getUniqueId());
        requests.remove(one.getUniqueId());
        requests.remove(two.getUniqueId());

        arena.state = Arena.State.BUSY;
        arena.waiting = null;

        Duel duel = new Duel(arena, one.getUniqueId(), two.getUniqueId());
        duels.put(one.getUniqueId(), duel);
        duels.put(two.getUniqueId(), duel);

        boolean flip = ThreadLocalRandom.current().nextBoolean();
        one.teleport((flip ? arena.a : arena.b).clone());
        two.teleport((flip ? arena.b : arena.a).clone());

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

    /** Ends a duel. winner == null means a draw (drawMessage is shown). */
    public void end(Duel duel, UUID winner, String drawMessage) {
        if (duel.ended) {
            return;
        }
        duel.ended = true;
        if (duel.task != null) {
            duel.task.cancel();
        }
        duels.remove(duel.p1);
        duels.remove(duel.p2);
        duel.arena.state = Arena.State.FREE;
        duel.arena.waiting = null;

        for (UUID id : new UUID[]{duel.p1, duel.p2}) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) {
                continue;
            }
            if (winner == null) {
                Msg.info(player, drawMessage);
            } else if (id.equals(winner)) {
                Msg.ok(player, "You won the duel!");
            } else {
                Msg.error(player, "You lost the duel.");
            }
            if (respawnBack.contains(id) || player.isDead()) {
                respawnBack.add(id);
            } else {
                teleportBack(player);
            }
        }
    }

    public void shutdown() {
        for (Duel duel : new HashSet<>(duels.values())) {
            end(duel, null, "The server is shutting down. The duel was cancelled.");
        }
        for (UUID id : new ArrayList<>(waiting.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                leaveQueue(player, true);
            }
        }
    }
    }
