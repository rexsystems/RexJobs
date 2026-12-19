package me.rexsystems.rexJobs.api.event;

import me.rexsystems.rexJobs.job.JobDefinition;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * A job is about to pay for an action. Change the money or XP, or cancel to pay nothing. Fired on the thread that
 * handled the action (the player's region thread on Folia).
 */
public final class JobPaymentEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();
    private final JobDefinition job;
    private final String action;
    private final String target;
    private double money;
    private double xp;
    private boolean cancelled;

    public JobPaymentEvent(@NotNull Player player, JobDefinition job, String action, String target,
                           double money, double xp) {
        super(player);
        this.job = job;
        this.action = action;
        this.target = target;
        this.money = money;
        this.xp = xp;
    }

    public JobDefinition getJob() {
        return job;
    }

    /** Action name, such as BREAK or SHOP_SELL. */
    public String getAction() {
        return action;
    }

    /** Lower-case target name, such as diamond_ore or zombie. */
    public String getTarget() {
        return target;
    }

    public double getMoney() {
        return money;
    }

    public void setMoney(double money) {
        this.money = money;
    }

    public double getXp() {
        return xp;
    }

    public void setXp(double xp) {
        this.xp = Math.max(0, xp);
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
