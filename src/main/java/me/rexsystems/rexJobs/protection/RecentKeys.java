package me.rexsystems.rexJobs.protection;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers keys for a short time: blocks broken recently (so placing there again doesn't pay), cows milked, and so on.
 */
public final class RecentKeys {

    private final Map<String, Long> until = new ConcurrentHashMap<>();
    private final int maxSize;

    public RecentKeys(int maxSize) {
        this.maxSize = Math.max(16, maxSize);
    }

    public void mark(String key, long now, long durationMillis) {
        if (durationMillis <= 0) {
            return;
        }
        if (until.size() >= maxSize) {
            purge(now);
            if (until.size() >= maxSize) {
                // Still full of live entries: drop everything rather than grow without bound.
                until.clear();
            }
        }
        until.put(key, now + durationMillis);
    }

    public boolean active(String key, long now) {
        Long end = until.get(key);
        if (end == null) {
            return false;
        }
        if (now >= end) {
            until.remove(key, end);
            return false;
        }
        return true;
    }

    public void purge(long now) {
        until.values().removeIf(end -> now >= end);
    }

    public int size() {
        return until.size();
    }
}
