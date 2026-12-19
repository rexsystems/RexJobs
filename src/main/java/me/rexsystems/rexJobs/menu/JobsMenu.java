package me.rexsystems.rexJobs.menu;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.booster.Booster;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.data.DisplayMode;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.service.BoosterService;
import me.rexsystems.rexJobs.service.DisplayService;
import me.rexsystems.rexJobs.service.JobService;
import me.rexsystems.rexJobs.util.Money;
import me.rexsystems.rexJobs.util.ProgressBar;
import me.rexsystems.rexJobs.util.TextParser;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The main jobs menu: every job with its status, plus stats, boosters, leaderboards and the display switch.
 */
public final class JobsMenu extends Menu {

    private final RexJobs plugin;

    private JobsMenu(RexJobs plugin, Player player, ConfigurationSection cfg) {
        super(cfg.getInt("rows", 6), TextParser.parse(Messages.fill(cfg.getString("title", "Jobs"),
                "player", player.getName())));
        this.plugin = plugin;
        PlayerData data = plugin.players().get(player);
        fill(MenuItems.filler(cfg.getString("filler")));
        placeJobs(player, data, cfg);
        placeStats(player, data, cfg.getConfigurationSection("stats"));
        placeBoosters(player, cfg.getConfigurationSection("boosters"));
        ConfigurationSection top = cfg.getConfigurationSection("top");
        if (top != null) {
            set(top.getInt("slot", -1), MenuItems.item(top, Material.GOLDEN_HELMET, Map.of()),
                    (p, c) -> open(plugin, p, () -> TopMenu.open(plugin, p, null)));
        }
        ConfigurationSection display = cfg.getConfigurationSection("display");
        if (display != null && data != null) {
            DisplayService ds = plugin.display();
            set(display.getInt("slot", -1), MenuItems.item(display, Material.OAK_SIGN,
                    MenuItems.tokens("mode", ds.modeName(data.displayMode()))), (p, c) -> {
                DisplayMode next = DisplayMode.values()[(data.displayMode().ordinal() + 1) % DisplayMode.values().length];
                data.setDisplayMode(next);
                if (next != DisplayMode.BOSSBAR) {
                    ds.clear(p);
                }
                plugin.settings().sound("click").play(p);
                JobsMenu.open(plugin, p);
            });
        }
        ConfigurationSection close = cfg.getConfigurationSection("close");
        if (close != null) {
            set(close.getInt("slot", -1), MenuItems.item(close, Material.BARRIER, Map.of()), (p, c) -> p.closeInventory());
        }
    }

    public static void open(RexJobs plugin, Player player) {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("menus.main");
        if (cfg == null) {
            return;
        }
        if (plugin.players().get(player) == null) {
            plugin.messages().send(player, "loading");
            return;
        }
        new JobsMenu(plugin, player, cfg).open(player);
    }

    private static void open(RexJobs plugin, Player player, Runnable action) {
        plugin.settings().sound("click").play(player);
        action.run();
    }

    private void placeJobs(Player player, PlayerData data, ConfigurationSection cfg) {
        List<Integer> slots = new ArrayList<>(cfg.getIntegerList("job-slots"));
        List<JobDefinition> jobs = plugin.config().jobs();
        Set<Integer> pinned = new HashSet<>();
        for (JobDefinition job : jobs) {
            if (job.menuSlot() >= 0) {
                pinned.add(job.menuSlot());
            }
        }
        slots.removeAll(pinned);
        int next = 0;
        ConfigurationSection jobCfg = cfg.getConfigurationSection("job");
        for (JobDefinition job : jobs) {
            int slot;
            if (job.menuSlot() >= 0) {
                slot = job.menuSlot();
            } else if (next < slots.size()) {
                slot = slots.get(next++);
            } else {
                continue;
            }
            set(slot, jobItem(player, data, job, jobCfg), (p, click) -> onJobClick(p, job, click));
        }
    }

    private ItemStack jobItem(Player player, PlayerData data, JobDefinition job, ConfigurationSection cfg) {
        Messages messages = plugin.messages();
        JobProgress progress = data == null ? null : data.progress(job.id());
        boolean joined = progress != null && progress.active();
        int level = progress == null ? 1 : progress.level();
        int prestige = progress == null ? 0 : progress.prestigeLevel();
        JobService.JoinBlock block = joined ? JobService.JoinBlock.NONE : plugin.jobs().canJoin(player, job);
        boolean locked = block == JobService.JoinBlock.PERMISSION || block == JobService.JoinBlock.REQUIREMENT;

        double needed = job.xpToNext(level, prestige);
        double xp = progress == null ? 0 : progress.xp();
        boolean max = level >= job.maxLevel();
        double income = plugin.payments().incomeMultiplier(player, job, level, prestige);
        double baseIncome = job.scaleMoney(1, level, prestige);
        String boost = income > baseIncome + 0.0001
                ? " <aqua>(+" + BoosterService.trim((income / baseIncome - 1) * 100) + "%)" : "";
        String prestigeText = prestige > 0
                ? Messages.fill(cfg.getString("prestige-format", ""), "prestige", String.valueOf(prestige)) : "";

        String[] values = {
                "level", String.valueOf(level),
                "max", String.valueOf(job.maxLevel()),
                "xp", max ? "MAX" : DisplayService.number(xp),
                "needed", max ? "MAX" : DisplayService.number(needed),
                "percent", String.valueOf(max ? 100 : ProgressBar.percent((long) xp, (long) needed)),
                "bar", ProgressBar.render(max ? 1 : (long) xp, max ? 1 : (long) needed, 20, "|", "<green>", "<dark_gray>"),
                "prestige", prestigeText,
                "income", String.format(Locale.ROOT, "%.2f", income),
                "boost", boost
        };
        String status;
        String actions;
        if (joined) {
            status = joinLines(cfg.getStringList("status-joined"), values);
            actions = joinLines(cfg.getStringList("actions-joined"), values);
        } else if (locked) {
            String reason;
            if (block == JobService.JoinBlock.PERMISSION) {
                reason = messages.raw("locked-permission");
            } else {
                Map.Entry<String, Integer> missing = plugin.jobs().missingRequirement(data, job);
                reason = Messages.fill(messages.raw("locked-requirement"),
                        "required", plugin.jobs().requiredName(missing.getKey()),
                        "level", String.valueOf(missing.getValue()));
            }
            status = joinLines(cfg.getStringList("status-locked"), "reason", reason);
            actions = joinLines(cfg.getStringList("actions-locked"), values);
        } else {
            status = joinLines(cfg.getStringList("status-available"), values);
            actions = joinLines(cfg.getStringList("actions-available"), values);
        }
        Map<String, String> tokens = MenuItems.tokens(
                "display", job.displayName(),
                "description", MenuItems.lines(job.description()),
                "status", status,
                "actions", actions,
                "level", String.valueOf(level));
        ItemStack item = MenuItems.item(MenuItems.material(job.icon(), Material.PAPER), cfg.getString("name", "{display}"),
                cfg.getStringList("lore"), tokens);
        if (joined && cfg.getBoolean("glow-when-joined", true)) {
            MenuItems.glow(item);
        }
        return item;
    }

    private static String joinLines(List<String> lines, String... values) {
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            out.add(Messages.fill(line, values));
        }
        return MenuItems.lines(out);
    }

    private void onJobClick(Player player, JobDefinition job, ClickType click) {
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            return;
        }
        boolean joined = data.isActive(job.id());
        boolean right = click.isRightClick();
        if (joined && !right) {
            InfoMenu.open(plugin, player, job, 0);
        } else if (joined) {
            if (plugin.settings().leaveConfirm()) {
                ConfirmMenu.open(plugin, player, plugin.messages().format("confirm-leave", "job", job.displayName()), job,
                        p -> {
                            plugin.jobs().leave(p, job);
                            JobsMenu.open(plugin, p);
                        }, p -> JobsMenu.open(plugin, p));
            } else {
                plugin.jobs().leave(player, job);
                JobsMenu.open(plugin, player);
            }
        } else if (right || plugin.jobs().canJoin(player, job) == JobService.JoinBlock.PERMISSION
                || plugin.jobs().canJoin(player, job) == JobService.JoinBlock.REQUIREMENT) {
            InfoMenu.open(plugin, player, job, 0);
        } else if (plugin.settings().joinConfirm()) {
            ConfirmMenu.open(plugin, player, plugin.messages().format("confirm-join", "job", job.displayName()), job,
                    p -> {
                        plugin.jobs().join(p, job);
                        JobsMenu.open(plugin, p);
                    }, p -> JobsMenu.open(plugin, p));
        } else {
            plugin.jobs().join(player, job);
            JobsMenu.open(plugin, player);
        }
    }

    private void placeStats(Player player, PlayerData data, ConfigurationSection cfg) {
        if (cfg == null || data == null) {
            return;
        }
        double earned = 0;
        for (JobProgress progress : data.snapshot()) {
            earned += progress.totalMoney();
        }
        ItemStack head = MenuItems.item(cfg, Material.PLAYER_HEAD, MenuItems.tokens(
                "player", player.getName(),
                "count", String.valueOf(data.activeCount()),
                "max", plugin.jobs().maxJobsText(player),
                "total", String.valueOf(data.totalLevel()),
                "earned", Money.format(BigDecimal.valueOf(earned), false)));
        if (head != null && head.getItemMeta() instanceof SkullMeta skull) {
            skull.setPlayerProfile(player.getPlayerProfile());
            head.setItemMeta(skull);
        }
        set(cfg.getInt("slot", -1), head, null);
    }

    private void placeBoosters(Player player, ConfigurationSection cfg) {
        if (cfg == null) {
            return;
        }
        List<Booster> boosters = plugin.boosters().visibleTo(player.getUniqueId());
        List<String> lore = new ArrayList<>();
        if (boosters.isEmpty()) {
            lore.addAll(cfg.getStringList("lore-empty"));
        } else {
            lore.add(cfg.getString("lore-header", ""));
            long now = System.currentTimeMillis();
            for (Booster booster : boosters) {
                lore.add(Messages.fill(cfg.getString("lore-line", ""), plugin.boosters().tokens(booster, now)));
            }
        }
        ItemStack item = MenuItems.item(MenuItems.material(cfg.getString("material"), Material.EXPERIENCE_BOTTLE),
                cfg.getString("name", "Boosters"), lore, Map.of());
        if (!boosters.isEmpty()) {
            MenuItems.glow(item);
        }
        set(cfg.getInt("slot", -1), item, null);
    }
}
