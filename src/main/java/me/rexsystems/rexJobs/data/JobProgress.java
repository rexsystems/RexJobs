package me.rexsystems.rexJobs.data;

import me.rexsystems.rexJobs.job.JobDefinition;

/**
 * A player's progress in one job. Kept even after leaving, so rejoining can continue where they stopped.
 * Not thread safe on its own: {@link PlayerData} guards every change.
 */
public final class JobProgress {

    private final String jobId;
    private int level;
    private double xp;
    private int prestige;
    private boolean active;
    private double totalMoney;
    private double totalXp;
    private long joinedAt;
    private long leftAt;

    public JobProgress(String jobId) {
        this(jobId, 1, 0, 0, false, 0, 0, 0, 0);
    }

    public JobProgress(String jobId, int level, double xp, int prestige, boolean active, double totalMoney,
                       double totalXp, long joinedAt, long leftAt) {
        this.jobId = jobId;
        this.level = Math.max(1, level);
        this.xp = Math.max(0, xp);
        this.prestige = Math.max(0, prestige);
        this.active = active;
        this.totalMoney = totalMoney;
        this.totalXp = Math.max(0, totalXp);
        this.joinedAt = joinedAt;
        this.leftAt = leftAt;
    }

    public JobProgress copy() {
        return new JobProgress(jobId, level, xp, prestige, active, totalMoney, totalXp, joinedAt, leftAt);
    }

    /**
     * Adds XP and levels up as many times as it covers.
     *
     * @return how many levels were gained
     */
    public int addXp(double amount, JobDefinition job) {
        if (amount <= 0) {
            return 0;
        }
        totalXp += amount;
        if (level >= job.maxLevel()) {
            xp = 0;
            return 0;
        }
        xp += amount;
        int gained = 0;
        double needed = job.xpToNext(level, prestige);
        while (xp >= needed && level < job.maxLevel()) {
            xp -= needed;
            level++;
            gained++;
            needed = job.xpToNext(level, prestige);
        }
        if (level >= job.maxLevel()) {
            xp = 0;
        }
        return gained;
    }

    /**
     * Takes away a share of the XP towards the next level, never dropping a level.
     */
    public void loseXpPercent(double percent) {
        if (percent <= 0) {
            return;
        }
        xp = Math.max(0, xp * (1 - Math.min(100, percent) / 100.0D));
    }

    public void setLevel(int value, JobDefinition job) {
        this.level = Math.max(1, Math.min(job.maxLevel(), value));
        this.xp = 0;
    }

    public void reset() {
        level = 1;
        xp = 0;
        prestige = 0;
    }

    public void prestige() {
        prestige++;
        level = 1;
        xp = 0;
    }

    public void addMoney(double amount) {
        totalMoney += amount;
    }

    public String jobId() { return jobId; }
    public int level() { return level; }
    public double xp() { return xp; }
    public int prestigeLevel() { return prestige; }
    public boolean active() { return active; }
    public double totalMoney() { return totalMoney; }
    public double totalXp() { return totalXp; }
    public long joinedAt() { return joinedAt; }
    public long leftAt() { return leftAt; }

    public void setActive(boolean active, long now) {
        if (active && !this.active) {
            joinedAt = now;
        } else if (!active && this.active) {
            leftAt = now;
        }
        this.active = active;
    }

    public void setPrestige(int value) {
        this.prestige = Math.max(0, value);
    }
}
