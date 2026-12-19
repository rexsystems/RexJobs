package me.rexsystems.rexJobs.booster;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Every booster that is running. Read on every paid action from many threads, changed rarely, so it is a
 * copy-on-write list.
 */
public final class BoosterSet {

    /** How several boosters combine. */
    public enum Stacking {
        ADD,
        HIGHEST
    }

    /** Extra percent for money and XP. */
    public record Bonus(double money, double xp) {
        public static final Bonus NONE = new Bonus(0, 0);
    }

    private final List<Booster> boosters = new CopyOnWriteArrayList<>();
    private volatile Stacking stacking = Stacking.ADD;

    public void setStacking(Stacking stacking) {
        this.stacking = stacking == null ? Stacking.ADD : stacking;
    }

    public void add(Booster booster) {
        boosters.add(booster);
    }

    public void replaceAll(List<Booster> loaded) {
        boosters.clear();
        boosters.addAll(loaded);
    }

    public boolean remove(String id) {
        return boosters.removeIf(b -> b.id().equalsIgnoreCase(id));
    }

    /**
     * @return the boosters that ran out, already removed
     */
    public List<Booster> expire(long now) {
        List<Booster> gone = new ArrayList<>();
        for (Booster booster : boosters) {
            if (now >= booster.expiresAt()) {
                gone.add(booster);
            }
        }
        boosters.removeAll(gone);
        return gone;
    }

    public List<Booster> active(long now) {
        List<Booster> out = new ArrayList<>();
        for (Booster booster : boosters) {
            if (now < booster.expiresAt()) {
                out.add(booster);
            }
        }
        out.sort(Comparator.comparingLong(Booster::expiresAt));
        return out;
    }

    /**
     * Boosters that count for this player and job: server-wide ones and their own.
     */
    public List<Booster> applicable(UUID player, String job, long now) {
        List<Booster> out = new ArrayList<>();
        for (Booster booster : boosters) {
            if (booster.appliesTo(player, job, now)) {
                out.add(booster);
            }
        }
        return out;
    }

    /**
     * Combines the running boosters with flat percent bonuses (permission boosts, prestige).
     */
    public Bonus bonus(UUID player, String job, long now, double extraMoney, double extraXp) {
        return combine(applicable(player, job, now), stacking, extraMoney, extraXp);
    }

    static Bonus combine(List<Booster> list, Stacking stacking, double extraMoney, double extraXp) {
        double money = 0;
        double xp = 0;
        for (Booster booster : list) {
            if (booster.type().money()) {
                money = stacking == Stacking.ADD ? money + booster.percent() : Math.max(money, booster.percent());
            }
            if (booster.type().xp()) {
                xp = stacking == Stacking.ADD ? xp + booster.percent() : Math.max(xp, booster.percent());
            }
        }
        return new Bonus(money + extraMoney, xp + extraXp);
    }

    public int size() {
        return boosters.size();
    }
}
