package me.rexsystems.rexJobs.job;

/**
 * Base pay for one action on one target, before level scaling and boosters.
 */
public record ActionReward(double money, double xp) {

    public static final ActionReward NONE = new ActionReward(0, 0);

    public boolean isEmpty() {
        return money == 0 && xp == 0;
    }
}
