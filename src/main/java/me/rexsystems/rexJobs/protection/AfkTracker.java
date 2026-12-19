package me.rexsystems.rexJobs.protection;

import me.rexsystems.rexJobs.RexJobs;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers when each player last moved or turned their head.
 */
public final class AfkTracker {

    private final RexJobs plugin;
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();

    public AfkTracker(RexJobs plugin) {
        this.plugin = plugin;
    }

    public void active(UUID uuid) {
        lastActive.put(uuid, System.currentTimeMillis());
    }

    public boolean isAfk(Player player) {
        int minutes = plugin.settings().afkMinutes();
        if (minutes <= 0 || player.hasPermission("rexjobs.bypass.afk")) {
            return false;
        }
        Long last = lastActive.get(player.getUniqueId());
        return last != null && System.currentTimeMillis() - last > minutes * 60_000L;
    }

    public void forget(UUID uuid) {
        lastActive.remove(uuid);
    }
}
