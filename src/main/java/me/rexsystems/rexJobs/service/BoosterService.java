package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.booster.Booster;
import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.booster.BoosterType;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.config.Settings;
import me.rexsystems.rexJobs.data.StorageExecutor;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.util.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Timed boosters (stored, so they survive restarts) plus permanent permission and prestige bonuses.
 */
public final class BoosterService {

    private final RexJobs plugin;
    private final StorageExecutor storage;
    private final BoosterSet boosters = new BoosterSet();

    public BoosterService(RexJobs plugin, StorageExecutor storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void load() {
        boosters.setStacking(plugin.settings().stacking());
        long now = System.currentTimeMillis();
        storage.submit("loading boosters", s -> {
            s.deleteExpiredBoosters(now);
            return s.loadBoosters();
        }).thenAccept(boosters::replaceAll);
    }

    public void applySettings() {
        boosters.setStacking(plugin.settings().stacking());
    }

    public BoosterSet set() {
        return boosters;
    }

    public Booster start(String job, BoosterType type, double percent, Duration duration, UUID target,
                         String createdBy) {
        Booster booster = new Booster(Booster.newId(), job, type, percent,
                System.currentTimeMillis() + duration.toMillis(), target, createdBy);
        boosters.add(booster);
        storage.run("saving booster", s -> {
            s.saveBooster(booster);
            return null;
        });
        announceStart(booster);
        return booster;
    }

    public int remove(String idOrAll) {
        int removed;
        if ("all".equalsIgnoreCase(idOrAll)) {
            List<Booster> all = boosters.active(System.currentTimeMillis());
            removed = 0;
            for (Booster booster : all) {
                if (boosters.remove(booster.id())) {
                    removed++;
                    String id = booster.id();
                    storage.run("deleting booster", s -> {
                        s.deleteBooster(id);
                        return null;
                    });
                }
            }
            return removed;
        }
        if (!boosters.remove(idOrAll)) {
            return 0;
        }
        storage.run("deleting booster", s -> {
            s.deleteBooster(idOrAll);
            return null;
        });
        return 1;
    }

    /**
     * Called every few seconds: drops boosters that ran out and tells players.
     */
    public void tick() {
        long now = System.currentTimeMillis();
        List<Booster> ended = boosters.expire(now);
        if (ended.isEmpty()) {
            return;
        }
        storage.run("cleaning boosters", s -> s.deleteExpiredBoosters(now));
        Messages messages = plugin.messages();
        for (Booster booster : ended) {
            String[] tokens = tokens(booster, now);
            if (booster.global()) {
                messages.broadcast("booster-ended", tokens);
            } else {
                Player player = Bukkit.getPlayer(booster.target());
                if (player != null) {
                    messages.send(player, "booster-ended", tokens);
                }
            }
        }
    }

    /**
     * Total bonus percent for this player in this job right now: boosters, permission boosts and prestige.
     */
    public BoosterSet.Bonus bonus(Player player, String job, int prestige) {
        Settings settings = plugin.settings();
        double money = settings.prestigeMoneyBonus() * prestige;
        double xp = settings.prestigeXpBonus() * prestige;
        for (Settings.PermissionBoost boost : settings.permissionBoosts()) {
            if (player.hasPermission(boost.permission())) {
                money += boost.money();
                xp += boost.xp();
            }
        }
        return boosters.bonus(player.getUniqueId(), job, System.currentTimeMillis(), money, xp);
    }

    public List<Booster> visibleTo(UUID player) {
        long now = System.currentTimeMillis();
        return boosters.active(now).stream().filter(b -> b.global() || b.target().equals(player)).toList();
    }

    public List<Booster> all() {
        return boosters.active(System.currentTimeMillis());
    }

    private void announceStart(Booster booster) {
        Messages messages = plugin.messages();
        String[] tokens = tokens(booster, System.currentTimeMillis());
        if (booster.global()) {
            if (plugin.settings().boosterBroadcast()) {
                messages.broadcast("booster-started", tokens);
            }
            return;
        }
        Player player = Bukkit.getPlayer(booster.target());
        if (player != null) {
            messages.send(player, "booster-personal", tokens);
        }
    }

    /**
     * Message tokens describing a booster: percent, type, job, time, id, scope.
     */
    public String[] tokens(Booster booster, long now) {
        Messages messages = plugin.messages();
        String job = Booster.ALL_JOBS.equals(booster.job()) ? messages.raw("all-jobs") : jobName(booster.job());
        String scope;
        if (booster.global()) {
            scope = messages.raw("scope-global");
        } else {
            String name = Bukkit.getOfflinePlayer(booster.target()).getName();
            scope = Messages.fill(messages.raw("scope-personal"), "player", name == null ? "?" : name);
        }
        return new String[]{
                "percent", trim(booster.percent()),
                "type", messages.raw("booster-types." + booster.type().name().toLowerCase(Locale.ROOT)),
                "job", job,
                "time", TimeFormat.format(Duration.ofMillis(booster.remainingMillis(now))),
                "id", booster.id(),
                "scope", scope
        };
    }

    private String jobName(String id) {
        JobDefinition job = plugin.config().job(id);
        return job == null ? id : job.displayName();
    }

    public static String trim(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
