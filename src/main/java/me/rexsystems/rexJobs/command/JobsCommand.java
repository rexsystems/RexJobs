package me.rexsystems.rexJobs.command;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.booster.Booster;
import me.rexsystems.rexJobs.booster.BoosterType;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.data.DisplayMode;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.data.SqlStorage;
import me.rexsystems.rexJobs.data.TopEntry;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.menu.InfoMenu;
import me.rexsystems.rexJobs.menu.JobsMenu;
import me.rexsystems.rexJobs.menu.TopMenu;
import me.rexsystems.rexJobs.service.DisplayService;
import me.rexsystems.rexJobs.service.LeaderboardService;
import me.rexsystems.rexJobs.util.Money;
import me.rexsystems.rexJobs.util.ProgressBar;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import me.rexsystems.rexJobs.util.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /jobs and every subcommand, for players and admins.
 */
public final class JobsCommand implements TabExecutor {

    private static final List<String> PLAYER_SUBS = List.of("join", "leave", "info", "stats", "top", "prestige",
            "boosters", "display", "help");
    private static final List<String> ADMIN_SUBS = List.of("reload", "join", "leave", "setlevel", "addxp",
            "setprestige", "reset", "booster", "migrate");

    private final RexJobs plugin;

    public JobsCommand(RexJobs plugin) {
        this.plugin = plugin;
    }

    private Messages messages() {
        return plugin.messages();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        if (!sender.hasPermission("rexjobs.use")) {
            messages().send(sender, "no-permission");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("browse") || args[0].equalsIgnoreCase("menu")) {
            if (sender instanceof Player player) {
                JobsMenu.open(plugin, player);
            } else {
                messages().sendList(sender, "help");
            }
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "join" -> playerJob(sender, args, (p, job) -> plugin.jobs().join(p, job));
            case "leave" -> playerJob(sender, args, (p, job) -> plugin.jobs().leave(p, job));
            case "prestige" -> playerJob(sender, args, (p, job) -> plugin.jobs().prestige(p, job));
            case "info" -> info(sender, args);
            case "stats" -> stats(sender, args);
            case "top" -> top(sender, args);
            case "boosters" -> boosters(sender);
            case "display" -> display(sender, args);
            case "admin" -> admin(sender, Arrays.copyOfRange(args, 1, args.length));
            default -> {
                messages().sendList(sender, "help");
                if (sender.hasPermission("rexjobs.admin")) {
                    messages().sendList(sender, "admin-help");
                }
            }
        }
        return true;
    }

    private interface JobAction {
        void run(Player player, JobDefinition job);
    }

    private void playerJob(CommandSender sender, String[] args, JobAction action) {
        if (!(sender instanceof Player player)) {
            messages().send(sender, "players-only");
            return;
        }
        if (args.length < 2) {
            messages().sendList(sender, "help");
            return;
        }
        JobDefinition job = job(sender, args[1]);
        if (job != null) {
            action.run(player, job);
        }
    }

    private JobDefinition job(CommandSender sender, String id) {
        JobDefinition job = plugin.config().job(id);
        if (job == null) {
            messages().send(sender, "unknown-job", "job", Messages.esc(id),
                    "jobs", String.join(", ", plugin.config().jobIds()));
        }
        return job;
    }

    private void info(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages().sendList(sender, "help");
            return;
        }
        JobDefinition job = job(sender, args[1]);
        if (job == null) {
            return;
        }
        if (sender instanceof Player player) {
            InfoMenu.open(plugin, player, job, 0);
            return;
        }
        messages().send(sender, "info-header", "job", job.displayName());
        for (InfoMenu.Entry entry : InfoMenu.entries(job)) {
            messages().send(sender, "info-line",
                    "action", messages().action(entry.action()),
                    "target", JobDefinition.WILDCARD.equals(entry.target()) ? messages().raw("any-target") : entry.target(),
                    "money", Money.format(BigDecimal.valueOf(entry.reward().money()), false),
                    "xp", DisplayService.number(entry.reward().xp()));
        }
    }

    private void stats(CommandSender sender, String[] args) {
        if (args.length >= 2 && !args[1].equalsIgnoreCase(sender.getName())) {
            if (!sender.hasPermission("rexjobs.stats.others")) {
                messages().send(sender, "no-permission");
                return;
            }
            OfflinePlayer target = resolve(sender, args[1]);
            if (target == null) {
                return;
            }
            String name = target.getName() == null ? args[1] : target.getName();
            plugin.players().read(target.getUniqueId(), name, data ->
                    SchedulerUtils.runSync(plugin, () -> printStats(sender, name, data, null)));
            return;
        }
        if (!(sender instanceof Player player)) {
            messages().send(sender, "players-only");
            return;
        }
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            messages().send(sender, "loading");
            return;
        }
        printStats(sender, player.getName(), data, player);
    }

    private void printStats(CommandSender sender, String name, PlayerData data, Player online) {
        List<String> active = data.activeJobs();
        String max = online != null ? plugin.jobs().maxJobsText(online) : String.valueOf(plugin.settings().maxJobs());
        if (active.isEmpty()) {
            messages().send(sender, "stats-none", "player", name);
            return;
        }
        messages().send(sender, "stats-header", "player", name, "count", String.valueOf(active.size()), "max", max);
        String prestigeFormat = plugin.getConfig().getString("menus.main.job.prestige-format", "");
        for (String id : active) {
            JobDefinition job = plugin.config().job(id);
            JobProgress progress = data.progress(id);
            if (job == null || progress == null) {
                continue;
            }
            String prestige = progress.prestigeLevel() > 0
                    ? Messages.fill(prestigeFormat, "prestige", String.valueOf(progress.prestigeLevel())) : "";
            if (progress.level() >= job.maxLevel()) {
                messages().send(sender, "stats-line-max", "job", job.displayName(),
                        "level", String.valueOf(progress.level()), "prestige", prestige);
                continue;
            }
            double needed = job.xpToNext(progress.level(), progress.prestigeLevel());
            messages().send(sender, "stats-line",
                    "job", job.displayName(),
                    "level", String.valueOf(progress.level()),
                    "max", String.valueOf(job.maxLevel()),
                    "prestige", prestige,
                    "bar", ProgressBar.render((long) progress.xp(), (long) needed, 10, "|", "<green>", "<dark_gray>"),
                    "percent", String.valueOf(ProgressBar.percent((long) progress.xp(), (long) needed)),
                    "xp", DisplayService.number(progress.xp()),
                    "needed", DisplayService.number(needed));
        }
    }

    private void top(CommandSender sender, String[] args) {
        String board = LeaderboardService.TOTAL;
        if (args.length >= 2 && !args[1].equalsIgnoreCase("total")) {
            JobDefinition job = job(sender, args[1]);
            if (job == null) {
                return;
            }
            board = job.id();
        }
        if (sender instanceof Player player && args.length < 3) {
            TopMenu.open(plugin, player, board);
            return;
        }
        List<TopEntry> entries = plugin.leaderboards().top(board);
        if (entries.isEmpty()) {
            messages().send(sender, "top-empty");
            return;
        }
        String title = LeaderboardService.TOTAL.equals(board) ? messages().raw("top-total-name")
                : plugin.config().job(board).displayName();
        messages().send(sender, "top-header", "job", title);
        String prestigeFormat = plugin.getConfig().getString("menus.main.job.prestige-format", "");
        int rank = 1;
        for (TopEntry entry : entries) {
            messages().send(sender, "top-line", "rank", String.valueOf(rank++), "player", entry.name(),
                    "level", String.valueOf(entry.level()),
                    "prestige", entry.prestige() > 0
                            ? Messages.fill(prestigeFormat, "prestige", String.valueOf(entry.prestige())) : "");
        }
    }

    private void boosters(CommandSender sender) {
        List<Booster> list = sender instanceof Player player
                ? plugin.boosters().visibleTo(player.getUniqueId()) : plugin.boosters().all();
        if (list.isEmpty()) {
            messages().send(sender, "boosters-none");
            return;
        }
        messages().send(sender, "boosters-header");
        long now = System.currentTimeMillis();
        for (Booster booster : list) {
            messages().send(sender, "boosters-line", plugin.boosters().tokens(booster, now));
        }
    }

    private void display(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages().send(sender, "players-only");
            return;
        }
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            messages().send(sender, "loading");
            return;
        }
        DisplayMode mode = args.length >= 2 ? DisplayMode.parse(args[1], null)
                : DisplayMode.values()[(data.displayMode().ordinal() + 1) % DisplayMode.values().length];
        if (mode == null) {
            messages().sendList(sender, "help");
            return;
        }
        data.setDisplayMode(mode);
        if (mode != DisplayMode.BOSSBAR) {
            plugin.display().clear(player);
        }
        messages().send(sender, "display-set", "mode", plugin.display().modeName(mode));
    }

    // ---- Admin --------------------------------------------------------------------------------------------

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("rexjobs.admin")) {
            messages().send(sender, "no-permission");
            return;
        }
        if (args.length == 0) {
            messages().sendList(sender, "admin-help");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadPlugin();
                messages().send(sender, "reload", "count", String.valueOf(plugin.config().jobs().size()));
                if (plugin.config().problems() > 0) {
                    messages().send(sender, "reload-errors", "count", String.valueOf(plugin.config().problems()));
                }
            }
            case "join", "leave" -> adminJoinLeave(sender, args);
            case "setlevel", "addxp", "setprestige" -> adminProgress(sender, args);
            case "reset" -> adminReset(sender, args);
            case "booster" -> adminBooster(sender, args);
            case "migrate" -> migrate(sender, args);
            default -> messages().sendList(sender, "admin-help");
        }
    }

    private void adminJoinLeave(CommandSender sender, String[] args) {
        if (args.length < 3) {
            messages().sendList(sender, "admin-help");
            return;
        }
        OfflinePlayer target = resolve(sender, args[1]);
        JobDefinition job = target == null ? null : job(sender, args[2]);
        if (job == null) {
            return;
        }
        boolean join = args[0].equalsIgnoreCase("join");
        String name = target.getName() == null ? args[1] : target.getName();
        long now = System.currentTimeMillis();
        boolean keep = plugin.settings().keepProgress();
        double loss = plugin.settings().xpLossPercent();
        plugin.players().edit(target.getUniqueId(), name, data -> {
            if (join) {
                data.join(job.id(), keep, now);
            } else {
                data.leave(job.id(), loss, now);
            }
        }, online -> done(sender, name, online, join ? "admin-joined" : "admin-left", "job", job.displayName()));
    }

    private void adminProgress(CommandSender sender, String[] args) {
        if (args.length < 4) {
            messages().sendList(sender, "admin-help");
            return;
        }
        OfflinePlayer target = resolve(sender, args[1]);
        JobDefinition job = target == null ? null : job(sender, args[2]);
        if (job == null) {
            return;
        }
        double value;
        try {
            value = Double.parseDouble(args[3]);
        } catch (NumberFormatException ex) {
            messages().send(sender, "invalid-number", "value", Messages.esc(args[3]));
            return;
        }
        String name = target.getName() == null ? args[1] : target.getName();
        String mode = args[0].toLowerCase(Locale.ROOT);
        switch (mode) {
            case "setlevel" -> plugin.players().edit(target.getUniqueId(), name,
                    data -> data.edit(job.id(), p -> {
                        p.setLevel((int) value, job);
                        return null;
                    }),
                    online -> done(sender, name, online, "admin-level-set", "job", job.displayName(),
                            "level", String.valueOf(Math.max(1, Math.min(job.maxLevel(), (int) value)))));
            case "setprestige" -> plugin.players().edit(target.getUniqueId(), name,
                    data -> data.edit(job.id(), p -> {
                        p.setPrestige((int) value);
                        return null;
                    }),
                    online -> done(sender, name, online, "admin-prestige-set", "job", job.displayName(),
                            "prestige", String.valueOf(Math.max(0, (int) value))));
            default -> {
                Player online = target.getPlayer();
                if (online != null) {
                    // Online players level up properly, with rewards and messages.
                    SchedulerUtils.runForPlayer(plugin, online, () -> {
                        PlayerData data = plugin.players().get(online);
                        if (data == null) {
                            return;
                        }
                        if (!data.isActive(job.id())) {
                            data.join(job.id(), true, System.currentTimeMillis());
                        }
                        int from = data.level(job.id());
                        int gained = data.addXp(job, value);
                        if (gained > 0) {
                            plugin.jobs().onLevelUp(online, job, from, from + gained);
                        }
                    });
                    messages().send(sender, "admin-xp-added", "player", name, "amount", DisplayService.number(value),
                            "job", job.displayName());
                    return;
                }
                plugin.players().edit(target.getUniqueId(), name, data -> data.edit(job.id(), p -> p.addXp(value, job)),
                        wasOnline -> done(sender, name, wasOnline, "admin-xp-added", "amount",
                                DisplayService.number(value), "job", job.displayName()));
            }
        }
    }

    private void adminReset(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages().sendList(sender, "admin-help");
            return;
        }
        OfflinePlayer target = resolve(sender, args[1]);
        if (target == null) {
            return;
        }
        JobDefinition job = null;
        if (args.length >= 3) {
            job = job(sender, args[2]);
            if (job == null) {
                return;
            }
        }
        String name = target.getName() == null ? args[1] : target.getName();
        JobDefinition only = job;
        String what = only == null ? messages().raw("admin-reset-all") : only.displayName();
        UUID uuid = target.getUniqueId();
        plugin.players().edit(uuid, name, data -> {
            for (JobProgress progress : data.snapshot()) {
                if (only == null || progress.jobId().equals(only.id())) {
                    data.remove(progress.jobId());
                }
            }
        }, online -> {
            // Removed rows must also go from storage, which a normal save (an upsert) doesn't do.
            String jobId = only == null ? null : only.id();
            plugin.storage().run("resetting " + name, s -> {
                if (jobId == null) {
                    s.deleteProgress(uuid);
                } else {
                    s.deleteJob(uuid, jobId);
                }
                return null;
            });
            done(sender, name, online, "admin-reset", "what", what);
        });
    }

    private void adminBooster(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages().sendList(sender, "admin-help");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            List<Booster> all = plugin.boosters().all();
            if (all.isEmpty()) {
                messages().send(sender, "boosters-none");
                return;
            }
            messages().send(sender, "boosters-header");
            long now = System.currentTimeMillis();
            for (Booster booster : all) {
                messages().send(sender, "boosters-line", plugin.boosters().tokens(booster, now));
            }
            return;
        }
        if (action.equals("remove") && args.length >= 3) {
            messages().send(sender, "booster-removed", "count", String.valueOf(plugin.boosters().remove(args[2])));
            return;
        }
        // booster give <global|player> <job|all> <money|xp|both> <percent> <time>
        if (!action.equals("give") || args.length < 7) {
            messages().sendList(sender, "admin-help");
            return;
        }
        UUID target = null;
        if (!args[2].equalsIgnoreCase("global")) {
            OfflinePlayer player = resolve(sender, args[2]);
            if (player == null) {
                return;
            }
            target = player.getUniqueId();
        }
        String job = Booster.ALL_JOBS;
        if (!args[3].equalsIgnoreCase("all") && !args[3].equals("*")) {
            JobDefinition definition = job(sender, args[3]);
            if (definition == null) {
                return;
            }
            job = definition.id();
        }
        BoosterType type = BoosterType.parse(args[4]);
        double percent;
        try {
            percent = Double.parseDouble(args[5].replace("%", ""));
        } catch (NumberFormatException ex) {
            percent = -1;
        }
        Duration duration = TimeFormat.parse(args[6]);
        if (type == null || percent <= 0 || duration == null) {
            messages().send(sender, "invalid-number", "value", Messages.esc(String.join(" ", args)));
            return;
        }
        Booster booster = plugin.boosters().start(job, type, percent, duration, target, sender.getName());
        messages().send(sender, "booster-given", plugin.boosters().tokens(booster, System.currentTimeMillis()));
    }

    private void migrate(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages().sendList(sender, "admin-help");
            return;
        }
        String target = args[1].toLowerCase(Locale.ROOT);
        if (!target.equals("sqlite") && !target.equals("mysql")) {
            messages().sendList(sender, "admin-help");
            return;
        }
        if (target.equals(plugin.settings().storageType())) {
            messages().send(sender, "migrate-same", "target", target);
            return;
        }
        plugin.players().saveChanged();
        messages().send(sender, "migrate-start", "target", target);
        SqlStorage destination = plugin.createStorage(target);
        plugin.storage().submit("migrating to " + target, s -> {
            try (SqlStorage to = destination) {
                to.init();
                return s.copyTo(to, plugin.settings().defaultDisplay());
            }
        }).whenComplete((count, failure) -> SchedulerUtils.runSync(plugin, () -> {
            if (failure != null) {
                messages().send(sender, "migrate-failed", "error", Messages.esc(String.valueOf(failure.getMessage())));
            } else {
                messages().send(sender, "migrate-done", "count", String.valueOf(count), "target", target);
            }
        }));
    }

    private void done(CommandSender sender, String name, boolean online, String key, String... extra) {
        String[] tokens = new String[extra.length + 2];
        tokens[0] = "player";
        tokens[1] = name;
        System.arraycopy(extra, 0, tokens, 2, extra.length);
        SchedulerUtils.runSync(plugin, () -> {
            messages().send(sender, key, tokens);
            if (!online) {
                messages().send(sender, "admin-offline-done", "player", name);
            }
        });
    }

    private OfflinePlayer resolve(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        // Only players who have been on this server: no blocking lookup of unknown names.
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached == null || (!cached.hasPlayedBefore() && !cached.isOnline())) {
            messages().send(sender, "unknown-player", "player", Messages.esc(name));
            return null;
        }
        return cached;
    }

    // ---- Tab completion -----------------------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        boolean admin = sender.hasPermission("rexjobs.admin");
        if (args.length == 1) {
            options.addAll(PLAYER_SUBS);
            if (admin) {
                options.add("admin");
            }
        } else if (args[0].equalsIgnoreCase("admin") && admin) {
            options.addAll(adminComplete(Arrays.copyOfRange(args, 1, args.length)));
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "join" -> {
                    PlayerData data = sender instanceof Player p ? plugin.players().get(p) : null;
                    for (String id : plugin.config().jobIds()) {
                        if (data == null || !data.isActive(id)) {
                            options.add(id);
                        }
                    }
                }
                case "leave", "prestige" -> {
                    PlayerData data = sender instanceof Player p ? plugin.players().get(p) : null;
                    options.addAll(data == null ? plugin.config().jobIds() : data.activeJobs());
                }
                case "info" -> options.addAll(plugin.config().jobIds());
                case "top" -> {
                    options.add("total");
                    options.addAll(plugin.config().jobIds());
                }
                case "stats" -> Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
                case "display" -> {
                    for (DisplayMode mode : DisplayMode.values()) {
                        options.add(mode.name().toLowerCase(Locale.ROOT));
                    }
                }
                default -> {
                }
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).distinct().toList();
    }

    private List<String> adminComplete(String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            return ADMIN_SUBS;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("migrate") && args.length == 2) {
            return List.of("sqlite", "mysql");
        }
        if (sub.equals("booster")) {
            switch (args.length) {
                case 2 -> out.addAll(List.of("give", "list", "remove"));
                case 3 -> {
                    if (args[1].equalsIgnoreCase("give")) {
                        out.add("global");
                        Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                    } else if (args[1].equalsIgnoreCase("remove")) {
                        out.add("all");
                        plugin.boosters().all().forEach(b -> out.add(b.id()));
                    }
                }
                case 4 -> {
                    out.add("all");
                    out.addAll(plugin.config().jobIds());
                }
                case 5 -> out.addAll(List.of("money", "xp", "both"));
                case 6 -> out.addAll(List.of("25", "50", "100"));
                case 7 -> out.addAll(List.of("30m", "1h", "2h", "1d"));
                default -> {
                }
            }
            return out;
        }
        if (args.length == 2 && !sub.equals("reload")) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args.length == 3 && !sub.equals("reload")) {
            out.addAll(plugin.config().jobIds());
        } else if (args.length == 4 && sub.equals("setlevel")) {
            out.addAll(List.of("1", "10", "50", "100"));
        }
        return out;
    }
}
