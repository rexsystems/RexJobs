package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.api.event.JobJoinEvent;
import me.rexsystems.rexJobs.api.event.JobLeaveEvent;
import me.rexsystems.rexJobs.api.event.JobLevelUpEvent;
import me.rexsystems.rexJobs.api.event.JobPrestigeEvent;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.config.Settings;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.economy.VaultHook;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.job.LevelReward;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import me.rexsystems.rexJobs.util.TextParser;
import me.rexsystems.rexJobs.util.TimeFormat;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

/**
 * Joining, leaving, levelling and prestige. Every player-facing rule (max jobs, permissions, requirements,
 * cooldowns) is checked here, so the menu, commands and API behave the same.
 */
public final class JobService {

    /** Why a player can't join a job right now. */
    public enum JoinBlock {
        NONE,
        LOADING,
        ALREADY,
        MAX_JOBS,
        PERMISSION,
        REQUIREMENT,
        COOLDOWN
    }

    private final RexJobs plugin;

    public JobService(RexJobs plugin) {
        this.plugin = plugin;
    }

    /**
     * Highest job count the player may hold: rexjobs.max.unlimited, the highest rexjobs.max.N, or the default.
     */
    public int maxJobs(Player player) {
        int max = plugin.settings().maxJobs();
        if (player.hasPermission("rexjobs.max.unlimited")) {
            return Integer.MAX_VALUE;
        }
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (info.getValue() && perm.startsWith("rexjobs.max.")) {
                try {
                    max = Math.max(max, Integer.parseInt(perm.substring("rexjobs.max.".length())));
                } catch (NumberFormatException ignored) {
                    // Not a number (for example rexjobs.max.unlimited, handled above).
                }
            }
        }
        return max;
    }

    public String maxJobsText(Player player) {
        int max = maxJobs(player);
        return max == Integer.MAX_VALUE ? "∞" : String.valueOf(max);
    }

    public JoinBlock canJoin(Player player, JobDefinition job) {
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            return JoinBlock.LOADING;
        }
        if (data.isActive(job.id())) {
            return JoinBlock.ALREADY;
        }
        if (!job.permission().isBlank() && !player.hasPermission(job.permission())) {
            return JoinBlock.PERMISSION;
        }
        if (missingRequirement(data, job) != null) {
            return JoinBlock.REQUIREMENT;
        }
        if (data.activeCount() >= maxJobs(player)) {
            return JoinBlock.MAX_JOBS;
        }
        if (cooldownLeft(player, data, job) > 0) {
            return JoinBlock.COOLDOWN;
        }
        return JoinBlock.NONE;
    }

    /**
     * @return the first unmet requirement as {jobId, level}, or {@code null}
     */
    public Map.Entry<String, Integer> missingRequirement(PlayerData data, JobDefinition job) {
        for (Map.Entry<String, Integer> requirement : job.requirements().entrySet()) {
            if (plugin.config().job(requirement.getKey()) == null) {
                continue;
            }
            if (data.level(requirement.getKey()) < requirement.getValue()) {
                return requirement;
            }
        }
        return null;
    }

    private long cooldownLeft(Player player, PlayerData data, JobDefinition job) {
        if (player.hasPermission("rexjobs.bypass.cooldown")) {
            return 0;
        }
        long cooldown = plugin.settings().rejoinCooldownMinutes() * 60_000L;
        long leftAt = data.leftAt(job.id());
        if (cooldown <= 0 || leftAt <= 0) {
            return 0;
        }
        return Math.max(0, leftAt + cooldown - System.currentTimeMillis());
    }

    /**
     * Joins a job with every check and message. Returns whether the player joined.
     */
    public boolean join(Player player, JobDefinition job) {
        Messages messages = plugin.messages();
        PlayerData data = plugin.players().get(player);
        JoinBlock block = canJoin(player, job);
        switch (block) {
            case LOADING -> messages.send(player, "loading");
            case ALREADY -> messages.send(player, "already-joined", "job", job.displayName());
            case MAX_JOBS -> messages.send(player, "max-jobs", "max", maxJobsText(player));
            case PERMISSION -> messages.send(player, "job-locked-permission", "job", job.displayName());
            case REQUIREMENT -> {
                Map.Entry<String, Integer> missing = missingRequirement(data, job);
                messages.send(player, "job-locked-requirement", "job", job.displayName(),
                        "required", requiredName(missing.getKey()), "level", String.valueOf(missing.getValue()));
            }
            case COOLDOWN -> messages.send(player, "rejoin-cooldown", "job", job.displayName(),
                    "time", TimeFormat.format(Duration.ofMillis(cooldownLeft(player, data, job))));
            case NONE -> {
                JobJoinEvent event = new JobJoinEvent(player, job);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled()) {
                    return false;
                }
                boolean keep = plugin.settings().keepProgress();
                JobProgress before = data.progress(job.id());
                data.join(job.id(), keep, System.currentTimeMillis());
                plugin.settings().sound("join").play(player);
                if (keep && before != null && (before.level() > 1 || before.prestigeLevel() > 0)) {
                    messages.send(player, "joined-continue", "job", job.displayName(), "id", job.id(),
                            "level", String.valueOf(before.level()));
                } else {
                    messages.send(player, "joined", "job", job.displayName(), "id", job.id());
                }
                plugin.perks().refresh(player);
                return true;
            }
        }
        plugin.settings().sound("error").play(player);
        return false;
    }

    public boolean leave(Player player, JobDefinition job) {
        Messages messages = plugin.messages();
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            messages.send(player, "loading");
            return false;
        }
        if (!data.isActive(job.id())) {
            messages.send(player, "not-joined", "job", job.displayName());
            return false;
        }
        JobLeaveEvent event = new JobLeaveEvent(player, job);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return false;
        }
        Settings settings = plugin.settings();
        data.leave(job.id(), settings.xpLossPercent(), System.currentTimeMillis());
        settings.sound("leave").play(player);
        messages.send(player, settings.keepProgress() ? "left" : "left-reset", "job", job.displayName());
        plugin.display().forget(player, job.id());
        plugin.perks().refresh(player);
        return true;
    }

    public boolean prestige(Player player, JobDefinition job) {
        Messages messages = plugin.messages();
        Settings settings = plugin.settings();
        PlayerData data = plugin.players().get(player);
        if (!settings.prestigeEnabled()) {
            messages.send(player, "prestige-disabled");
            return false;
        }
        if (data == null) {
            messages.send(player, "loading");
            return false;
        }
        JobProgress progress = data.progress(job.id());
        if (progress == null || !progress.active()) {
            messages.send(player, "not-joined", "job", job.displayName());
            return false;
        }
        if (settings.prestigeMax() > 0 && progress.prestigeLevel() >= settings.prestigeMax()) {
            messages.send(player, "prestige-limit", "job", job.displayName());
            return false;
        }
        if (progress.level() < job.maxLevel()) {
            messages.send(player, "prestige-not-max", "job", job.displayName(), "max", String.valueOf(job.maxLevel()));
            return false;
        }
        int prestige = data.edit(job.id(), p -> {
            p.prestige();
            return p.prestigeLevel();
        });
        String bonus = BoosterService.trim(settings.prestigeMoneyBonus() * prestige);
        messages.send(player, "prestige-done", "job", job.displayName(), "prestige", String.valueOf(prestige),
                "bonus", bonus);
        if (settings.prestigeBroadcast()) {
            messages.broadcast("prestige-broadcast", "player", player.getName(), "job", job.displayName(),
                    "prestige", String.valueOf(prestige));
        }
        settings.sound("prestige").play(player);
        for (String command : settings.prestigeCommands()) {
            runConsole(Messages.fill(command, "player", player.getName(), "job", job.id(),
                    "prestige", String.valueOf(prestige)));
        }
        Bukkit.getPluginManager().callEvent(new JobPrestigeEvent(player, job, prestige));
        plugin.perks().refresh(player);
        return true;
    }

    /**
     * Rewards, messages and effects for each level gained. {@code newLevel} is the level reached last.
     */
    public void onLevelUp(Player player, JobDefinition job, int fromLevel, int newLevel) {
        Messages messages = plugin.messages();
        Settings settings = plugin.settings();
        for (int level = fromLevel + 1; level <= newLevel; level++) {
            for (LevelReward reward : job.rewardsFor(level)) {
                give(player, job, level, reward);
            }
            if (settings.broadcastEvery() > 0 && level % settings.broadcastEvery() == 0) {
                messages.broadcast("level-broadcast", "player", player.getName(), "job", job.displayName(),
                        "level", String.valueOf(level));
            }
            Bukkit.getPluginManager().callEvent(new JobLevelUpEvent(player, job, level));
        }
        String level = String.valueOf(newLevel);
        messages.send(player, "level-up", "job", job.displayName(), "level", level);
        if (settings.levelUpTitle()) {
            player.showTitle(Title.title(messages.component("level-up-title", "job", job.displayName(), "level", level),
                    messages.component("level-up-subtitle", "job", job.displayName(), "level", level)));
        }
        settings.sound("level-up").play(player);
        if (newLevel >= job.maxLevel()) {
            String hint = settings.prestigeEnabled() ? Messages.fill(messages.raw("prestige-hint"), "id", job.id()) : "";
            messages.send(player, "max-level", "job", job.displayName(), "prestige-hint", hint);
        }
        plugin.perks().refresh(player);
    }

    private void give(Player player, JobDefinition job, int level, LevelReward reward) {
        String[] tokens = {"player", player.getName(), "job", job.id(), "level", String.valueOf(level)};
        if (reward.money() > 0) {
            VaultHook.deposit(player, BigDecimal.valueOf(reward.money()));
        }
        for (String command : reward.commands()) {
            runConsole(Messages.fill(command, tokens));
        }
        if (!reward.message().isBlank()) {
            player.sendMessage(TextParser.parse(Messages.fill(reward.message(),
                    "player", player.getName(), "job", job.displayName(), "level", String.valueOf(level))));
        }
    }

    private void runConsole(String command) {
        String line = command.startsWith("/") ? command.substring(1) : command;
        if (line.isBlank()) {
            return;
        }
        // Console commands must run on the global thread on Folia.
        SchedulerUtils.runSync(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line));
    }

    public String requiredName(String jobId) {
        JobDefinition job = plugin.config().job(jobId);
        return job == null ? jobId : job.displayName();
    }
}
