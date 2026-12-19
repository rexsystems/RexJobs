package me.rexsystems.rexJobs.api.event;

import me.rexsystems.rexJobs.job.JobDefinition;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A player reached a new level in a job. Fired once per level, after rewards are given.
 */
public final class JobLevelUpEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();
    private final JobDefinition job;
    private final int level;

    public JobLevelUpEvent(@NotNull Player player, JobDefinition job, int level) {
        super(player);
        this.job = job;
        this.level = level;
    }

    public JobDefinition getJob() {
        return job;
    }

    public int getLevel() {
        return level;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
