package me.rexsystems.rexJobs.api.event;

import me.rexsystems.rexJobs.job.JobDefinition;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A player is about to leave a job. Cancel to stop it.
 */
public final class JobLeaveEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();
    private final JobDefinition job;
    private boolean cancelled;

    public JobLeaveEvent(@NotNull Player player, JobDefinition job) {
        super(player);
        this.job = job;
    }

    public JobDefinition getJob() {
        return job;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
