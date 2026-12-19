package me.rexsystems.rexJobs.data;

import me.rexsystems.rexJobs.job.JobDefinition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything RexJobs keeps about one player. Events for one player can arrive from different threads on Folia, so
 * every method locks on the object.
 */
public final class PlayerData {

    private final UUID uuid;
    private String name;
    private final Map<String, JobProgress> jobs = new LinkedHashMap<>();
    private DisplayMode displayMode;
    private boolean dirty;

    // Hourly cap window. Kept in memory only: a restart starting a fresh hour is fine.
    private long capWindowStart;
    private double capMoney;
    private double capXp;
    private boolean capWarned;

    public PlayerData(UUID uuid, String name, DisplayMode displayMode) {
        this.uuid = uuid;
        this.name = name == null ? "" : name;
        this.displayMode = displayMode;
    }

    public UUID uuid() {
        return uuid;
    }

    public synchronized String name() {
        return name;
    }

    public synchronized void setName(String name) {
        if (name != null && !name.equals(this.name)) {
            this.name = name;
            dirty = true;
        }
    }

    public synchronized DisplayMode displayMode() {
        return displayMode;
    }

    public synchronized void setDisplayMode(DisplayMode mode) {
        this.displayMode = mode;
        dirty = true;
    }

    /**
     * @return a copy of the progress for that job, or {@code null} if the player never had it
     */
    public synchronized JobProgress progress(String jobId) {
        JobProgress progress = jobs.get(jobId);
        return progress == null ? null : progress.copy();
    }

    public synchronized boolean isActive(String jobId) {
        JobProgress progress = jobs.get(jobId);
        return progress != null && progress.active();
    }

    public synchronized List<String> activeJobs() {
        List<String> out = new ArrayList<>();
        for (JobProgress progress : jobs.values()) {
            if (progress.active()) {
                out.add(progress.jobId());
            }
        }
        return out;
    }

    public synchronized int activeCount() {
        int count = 0;
        for (JobProgress progress : jobs.values()) {
            if (progress.active()) {
                count++;
            }
        }
        return count;
    }

    public synchronized int level(String jobId) {
        JobProgress progress = jobs.get(jobId);
        return progress == null ? 0 : progress.level();
    }

    /**
     * Sum of levels over active jobs.
     */
    public synchronized int totalLevel() {
        int sum = 0;
        for (JobProgress progress : jobs.values()) {
            if (progress.active()) {
                sum += progress.level();
            }
        }
        return sum;
    }

    /**
     * Runs a change on the live progress for a job, creating it when missing, and marks the data for saving.
     */
    public synchronized <T> T edit(String jobId, java.util.function.Function<JobProgress, T> change) {
        JobProgress progress = jobs.computeIfAbsent(jobId, JobProgress::new);
        T result = change.apply(progress);
        dirty = true;
        return result;
    }

    /**
     * Joins a job, keeping old progress or starting fresh.
     */
    public synchronized void join(String jobId, boolean keepProgress, long now) {
        JobProgress progress = jobs.computeIfAbsent(jobId, JobProgress::new);
        if (!keepProgress) {
            progress.reset();
        }
        progress.setActive(true, now);
        dirty = true;
    }

    public synchronized void leave(String jobId, double xpLossPercent, long now) {
        JobProgress progress = jobs.get(jobId);
        if (progress == null) {
            return;
        }
        progress.loseXpPercent(xpLossPercent);
        progress.setActive(false, now);
        dirty = true;
    }

    /**
     * Adds XP to a job and returns the levels gained. Inactive or unknown jobs gain nothing.
     */
    public synchronized int addXp(JobDefinition job, double amount) {
        JobProgress progress = jobs.get(job.id());
        if (progress == null || !progress.active()) {
            return 0;
        }
        dirty = true;
        return progress.addXp(amount, job);
    }

    public synchronized void addEarned(String jobId, double money) {
        JobProgress progress = jobs.get(jobId);
        if (progress != null) {
            progress.addMoney(money);
            dirty = true;
        }
    }

    public synchronized long leftAt(String jobId) {
        JobProgress progress = jobs.get(jobId);
        return progress == null ? 0 : progress.leftAt();
    }

    /**
     * Loads stored progress. Only the storage layer calls this.
     */
    public synchronized void put(JobProgress progress) {
        jobs.put(progress.jobId(), progress);
    }

    public synchronized void remove(String jobId) {
        if (jobs.remove(jobId) != null) {
            dirty = true;
        }
    }

    public synchronized Collection<JobProgress> snapshot() {
        List<JobProgress> out = new ArrayList<>(jobs.size());
        for (JobProgress progress : jobs.values()) {
            out.add(progress.copy());
        }
        return out;
    }

    public synchronized boolean dirty() {
        return dirty;
    }

    public synchronized void markDirty() {
        dirty = true;
    }

    public synchronized void markClean() {
        dirty = false;
    }

    /**
     * Clips a payment to what is left of this hour's caps. A cap of 0 or less means no cap.
     *
     * @return {money, xp, reachedNow}: reachedNow is 1 the first time a cap is hit in this window
     */
    public synchronized double[] applyHourlyCap(double money, double xp, double moneyCap, double xpCap, long now) {
        if (now - capWindowStart >= 3_600_000L) {
            capWindowStart = now;
            capMoney = 0;
            capXp = 0;
            capWarned = false;
        }
        double paidMoney = money;
        double paidXp = xp;
        boolean hit = false;
        if (moneyCap > 0 && money > 0) {
            paidMoney = Math.max(0, Math.min(money, moneyCap - capMoney));
            hit |= paidMoney < money;
        }
        if (xpCap > 0 && xp > 0) {
            paidXp = Math.max(0, Math.min(xp, xpCap - capXp));
            hit |= paidXp < xp;
        }
        capMoney += Math.max(0, paidMoney);
        capXp += Math.max(0, paidXp);
        boolean warnNow = hit && !capWarned;
        if (hit) {
            capWarned = true;
        }
        return new double[]{paidMoney, paidXp, warnNow ? 1 : 0};
    }

    /**
     * Minutes left in the current cap window, for messages.
     */
    public synchronized long capMinutesLeft(long now) {
        long left = 3_600_000L - (now - capWindowStart);
        return Math.max(1, (left + 59_999L) / 60_000L);
    }
}
