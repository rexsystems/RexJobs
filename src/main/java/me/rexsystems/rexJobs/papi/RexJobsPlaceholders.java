package me.rexsystems.rexJobs.papi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.data.TopEntry;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.service.BoosterService;
import me.rexsystems.rexJobs.service.DisplayService;
import me.rexsystems.rexJobs.service.LeaderboardService;
import me.rexsystems.rexJobs.util.Money;
import me.rexsystems.rexJobs.util.ProgressBar;
import me.rexsystems.rexJobs.util.TextParser;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * %rexjobs_...% placeholders. Everything is read from memory (player cache and leaderboard cache), so they are
 * cheap for scoreboards that refresh often.
 */
public final class RexJobsPlaceholders extends PlaceholderExpansion {

    private final RexJobs plugin;

    public RexJobsPlaceholders(RexJobs plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "rexjobs";
    }

    @Override
    public @NotNull String getAuthor() {
        return "RexSystems";
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offline, @NotNull String params) {
        String p = params.toLowerCase(java.util.Locale.ROOT);
        if (p.startsWith("top_")) {
            return top(p.substring(4));
        }
        PlayerData data = offline == null ? null : plugin.players().get(offline.getUniqueId());
        if (data == null) {
            return "";
        }
        switch (p) {
            case "jobs" -> {
                List<String> names = new ArrayList<>();
                for (String id : data.activeJobs()) {
                    JobDefinition job = plugin.config().job(id);
                    names.add(job == null ? id : TextParser.plain(job.displayName()));
                }
                return String.join(", ", names);
            }
            case "jobs_ids" -> {
                return String.join(",", data.activeJobs());
            }
            case "jobs_count" -> {
                return String.valueOf(data.activeCount());
            }
            case "max_jobs" -> {
                Player player = offline.getPlayer();
                return player == null ? String.valueOf(plugin.settings().maxJobs()) : plugin.jobs().maxJobsText(player);
            }
            case "total_level" -> {
                return String.valueOf(data.totalLevel());
            }
            case "earned_total" -> {
                double total = 0;
                for (JobProgress progress : data.snapshot()) {
                    total += progress.totalMoney();
                }
                return Money.format(BigDecimal.valueOf(total), false);
            }
            case "display" -> {
                return plugin.display().modeName(data.displayMode());
            }
            default -> {
                return perJob(offline, data, p);
            }
        }
    }

    private String perJob(OfflinePlayer offline, PlayerData data, String p) {
        int split = p.lastIndexOf('_');
        if (split <= 0) {
            return null;
        }
        // Field names may contain underscores (xp_needed), job ids never do.
        String jobId = p.substring(split + 1);
        String field = p.substring(0, split);
        JobDefinition job = plugin.config().job(jobId);
        if (job == null) {
            return null;
        }
        JobProgress progress = data.progress(job.id());
        int level = progress == null ? 0 : progress.level();
        int prestige = progress == null ? 0 : progress.prestigeLevel();
        double xp = progress == null ? 0 : progress.xp();
        double needed = job.xpToNext(Math.max(1, level), prestige);
        boolean max = level >= job.maxLevel();
        return switch (field) {
            case "joined" -> String.valueOf(progress != null && progress.active());
            case "level" -> String.valueOf(level);
            case "prestige" -> String.valueOf(prestige);
            case "xp" -> DisplayService.number(xp);
            case "xp_needed" -> max ? "0" : DisplayService.number(needed);
            case "xp_left" -> max ? "0" : DisplayService.number(Math.max(0, needed - xp));
            case "progress" -> String.valueOf(max ? 100 : ProgressBar.percent((long) xp, (long) needed));
            case "progressbar" -> bar(xp, needed, max);
            case "maxlevel" -> String.valueOf(job.maxLevel());
            case "name" -> TextParser.plain(job.displayName());
            case "earned" -> Money.format(BigDecimal.valueOf(progress == null ? 0 : progress.totalMoney()), false);
            case "money_boost", "xp_boost" -> {
                Player player = offline.getPlayer();
                if (player == null) {
                    yield "0";
                }
                BoosterSet.Bonus bonus = plugin.boosters().bonus(player, job.id(), prestige);
                yield BoosterService.trim(field.equals("money_boost") ? bonus.money() : bonus.xp());
            }
            default -> null;
        };
    }

    private static String bar(double xp, double needed, boolean max) {
        // Legacy colour codes, which every scoreboard plugin understands.
        int size = 10;
        int filled = max ? size : (int) Math.max(0, Math.min(size, xp / needed * size));
        return "§a" + "■".repeat(filled) + "§7" + "■".repeat(size - filled);
    }

    /**
     * top_<job|total>_<rank>_<name|level|prestige>
     */
    private String top(String rest) {
        String[] parts = rest.split("_");
        if (parts.length != 3) {
            return null;
        }
        String board = parts[0].equals("total") ? LeaderboardService.TOTAL : parts[0];
        int rank;
        try {
            rank = Integer.parseInt(parts[1]);
        } catch (NumberFormatException ex) {
            return null;
        }
        TopEntry entry = plugin.leaderboards().at(board, rank);
        if (entry == null) {
            return parts[2].equals("name") ? "-" : "0";
        }
        return switch (parts[2]) {
            case "name" -> entry.name();
            case "level" -> String.valueOf(entry.level());
            case "prestige" -> String.valueOf(entry.prestige());
            default -> null;
        };
    }
}
