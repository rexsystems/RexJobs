package me.rexsystems.rexJobs.data;

import java.util.UUID;

/**
 * One line of a leaderboard.
 */
public record TopEntry(UUID uuid, String name, int level, int prestige, double xp) {
}
