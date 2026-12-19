package me.rexsystems.rexJobs.booster;

import java.util.UUID;

/**
 * A timed bonus to money and/or XP.
 *
 * @param job       job id, or {@code *} for every job
 * @param target    the player it belongs to, or {@code null} for a server-wide booster
 * @param percent   extra percent, 50 means +50%
 * @param expiresAt epoch millis
 */
public record Booster(String id, String job, BoosterType type, double percent, long expiresAt, UUID target,
                      String createdBy) {

    public static final String ALL_JOBS = "*";

    public boolean global() {
        return target == null;
    }

    public boolean appliesTo(UUID player, String jobId, long now) {
        if (now >= expiresAt) {
            return false;
        }
        if (target != null && !target.equals(player)) {
            return false;
        }
        return ALL_JOBS.equals(job) || job.equals(jobId);
    }

    public long remainingMillis(long now) {
        return Math.max(0, expiresAt - now);
    }

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
