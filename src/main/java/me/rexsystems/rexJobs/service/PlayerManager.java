package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.data.StorageExecutor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Keeps data for online players in memory. Data is loaded before the player finishes logging in, so the first
 * block they break already counts, and saved in the background.
 */
public final class PlayerManager {

    private final RexJobs plugin;
    private final StorageExecutor storage;
    private final Map<UUID, PlayerData> online = new ConcurrentHashMap<>();
    private final Map<UUID, Long> loadedAt = new ConcurrentHashMap<>();

    public PlayerManager(RexJobs plugin, StorageExecutor storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    /**
     * Blocks the calling (async login) thread for up to a few seconds while the data loads.
     */
    public void preload(UUID uuid, String name) {
        if (online.containsKey(uuid)) {
            return;
        }
        try {
            PlayerData data = storage.submit("loading " + name,
                    s -> s.load(uuid, name, plugin.settings().defaultDisplay())).get(10, TimeUnit.SECONDS);
            online.putIfAbsent(uuid, data);
            loadedAt.put(uuid, System.currentTimeMillis());
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not load job data for " + name + " in time; trying again on join.");
        }
    }

    /**
     * Makes sure a player who joined has data, loading it now if the login step missed it.
     */
    public void ensureLoaded(Player player) {
        PlayerData data = online.get(player.getUniqueId());
        if (data != null) {
            data.setName(player.getName());
            return;
        }
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        storage.submit("loading " + name, s -> s.load(uuid, name, plugin.settings().defaultDisplay()))
                .thenAccept(loaded -> {
                    if (Bukkit.getPlayer(uuid) != null) {
                        online.putIfAbsent(uuid, loaded);
                    }
                });
    }

    public PlayerData get(UUID uuid) {
        return online.get(uuid);
    }

    public PlayerData get(Player player) {
        return player == null ? null : online.get(player.getUniqueId());
    }

    public Collection<PlayerData> all() {
        return online.values();
    }

    /**
     * Saves and forgets a player who left. The save is queued before any later load, so a quick rejoin is safe.
     */
    public void unload(UUID uuid) {
        loadedAt.remove(uuid);
        PlayerData data = online.remove(uuid);
        if (data != null && data.dirty()) {
            save(data);
        }
    }

    public CompletableFuture<Void> save(PlayerData data) {
        // Snapshot now, on the calling thread, so later changes don't race the writer.
        String name = data.name();
        var mode = data.displayMode();
        var jobs = data.snapshot();
        data.markClean();
        return storage.run("saving " + name, s -> {
            s.save(data.uuid(), name, mode, jobs, List.of());
            return null;
        }).whenComplete((ok, failure) -> {
            if (failure != null) {
                data.markDirty();
            }
        });
    }

    public void saveChanged() {
        long now = System.currentTimeMillis();
        for (PlayerData data : new ArrayList<>(online.values())) {
            if (data.dirty()) {
                save(data);
            }
            // Data loaded for a login that never finished (kicked by another plugin) is dropped after a minute.
            Long loaded = loadedAt.get(data.uuid());
            if (Bukkit.getPlayer(data.uuid()) == null && (loaded == null || now - loaded > 60_000L)) {
                unload(data.uuid());
            }
        }
    }

    public void saveAllBlocking() {
        List<CompletableFuture<Void>> pending = new ArrayList<>();
        for (PlayerData data : online.values()) {
            if (data.dirty()) {
                pending.add(save(data));
            }
        }
        try {
            CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).get(15, TimeUnit.SECONDS);
        } catch (Exception ex) {
            plugin.getLogger().warning("Some job data could not be saved on shutdown: " + ex.getMessage());
        }
    }

    /**
     * Changes a player's data whether they are online or not. Offline players are loaded, changed and saved on
     * the storage thread; {@code done} is called with whether the player was online.
     */
    public void edit(UUID uuid, String name, Consumer<PlayerData> change, Consumer<Boolean> done) {
        PlayerData live = online.get(uuid);
        if (live != null) {
            change.accept(live);
            done.accept(true);
            return;
        }
        storage.run("changing " + name, s -> {
            PlayerData data = s.load(uuid, name, plugin.settings().defaultDisplay());
            change.accept(data);
            s.save(data);
            return null;
        }).whenComplete((ok, failure) -> {
            if (failure == null) {
                done.accept(false);
            }
        });
    }

    /**
     * Reads a player's data, online or not. The callback may run on the storage thread.
     */
    public void read(UUID uuid, String name, Consumer<PlayerData> callback) {
        PlayerData live = online.get(uuid);
        if (live != null) {
            callback.accept(live);
            return;
        }
        storage.submit("reading " + name, s -> s.load(uuid, name, plugin.settings().defaultDisplay()))
                .thenAccept(callback);
    }
}
