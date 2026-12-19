package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.config.Messages;
import me.rexsystems.rexJobs.data.DisplayMode;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.payment.MoneyBuffer;
import me.rexsystems.rexJobs.util.Money;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shows earnings: one quiet summary per payout in the action bar or chat, or a live boss bar per job.
 */
public final class DisplayService {

    private static final class Bar {
        final BossBar bar;
        double money;
        long lastGain;

        Bar(BossBar bar) {
            this.bar = bar;
        }
    }

    private final RexJobs plugin;
    private final Map<UUID, Map<String, Bar>> bars = new ConcurrentHashMap<>();

    public DisplayService(RexJobs plugin) {
        this.plugin = plugin;
    }

    /**
     * Called right after a job paid, on the player's thread. Only boss bars update live.
     */
    public void gained(Player player, JobDefinition job, double money) {
        PlayerData data = plugin.players().get(player);
        if (data == null || data.displayMode() != DisplayMode.BOSSBAR) {
            return;
        }
        JobProgress progress = data.progress(job.id());
        if (progress == null) {
            return;
        }
        Map<String, Bar> playerBars = bars.computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>());
        Bar bar = playerBars.computeIfAbsent(job.id(), k -> new Bar(BossBar.bossBar(net.kyori.adventure.text.Component.empty(),
                0f, color(plugin.settings().bossbarColor()), overlay(plugin.settings().bossbarOverlay()))));
        synchronized (bar) {
            boolean fresh = bar.lastGain == 0;
            bar.money += money;
            bar.lastGain = System.currentTimeMillis();
            double needed = job.xpToNext(progress.level(), progress.prestigeLevel());
            boolean max = progress.level() >= job.maxLevel();
            float value = max ? 1f : (float) Math.max(0, Math.min(1, progress.xp() / needed));
            Messages messages = plugin.messages();
            String text = messages.format(max ? "bossbar-max" : "bossbar",
                    "job", job.displayName(),
                    "level", String.valueOf(progress.level()),
                    "xp", number(progress.xp()),
                    "needed", number(needed),
                    "percent", String.valueOf((int) (value * 100)),
                    "money", Money.format(BigDecimal.valueOf(bar.money), false));
            bar.bar.name(me.rexsystems.rexJobs.util.TextParser.parse(text));
            bar.bar.progress(value);
            if (fresh) {
                player.showBossBar(bar.bar);
            }
        }
    }

    /**
     * Called once per payout with what the player earned in that window.
     */
    public void summary(Player player, MoneyBuffer.Drain drain) {
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            return;
        }
        DisplayMode mode = data.displayMode();
        if (mode != DisplayMode.ACTIONBAR && mode != DisplayMode.CHAT) {
            return;
        }
        List<String> names = new ArrayList<>();
        for (String jobId : drain.perJob().keySet()) {
            JobDefinition job = plugin.config().job(jobId);
            names.add(job == null ? jobId : job.displayName());
        }
        double money = 0;
        for (double[] sums : drain.perJob().values()) {
            money += sums[0];
        }
        if (Math.abs(money) < 0.005 && drain.xp() < 0.05) {
            return;
        }
        Messages messages = plugin.messages();
        String[] tokens = {
                "money", Money.format(BigDecimal.valueOf(money), false),
                "xp", number(drain.xp()),
                "jobs", String.join("<gray>, ", names),
                "job", names.isEmpty() ? "" : names.get(0)
        };
        if (mode == DisplayMode.CHAT) {
            messages.send(player, "earned-chat", tokens);
            return;
        }
        String key = Math.abs(money) < 0.005 ? "earned-actionbar-xp-only" : "earned-actionbar";
        player.sendActionBar(messages.component(key, tokens));
    }

    /**
     * Hides boss bars that have been quiet for the configured time. Runs every second.
     */
    public void tick() {
        long cutoff = System.currentTimeMillis() - plugin.settings().bossbarSeconds() * 1000L;
        for (Map.Entry<UUID, Map<String, Bar>> entry : bars.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                bars.remove(entry.getKey());
                continue;
            }
            for (Map.Entry<String, Bar> barEntry : entry.getValue().entrySet()) {
                Bar bar = barEntry.getValue();
                boolean hide;
                synchronized (bar) {
                    hide = bar.lastGain > 0 && bar.lastGain < cutoff;
                }
                if (hide) {
                    entry.getValue().remove(barEntry.getKey(), bar);
                    SchedulerUtils.runForPlayer(plugin, player, () -> player.hideBossBar(bar.bar));
                }
            }
        }
    }

    public void forget(Player player, String jobId) {
        Map<String, Bar> playerBars = bars.get(player.getUniqueId());
        if (playerBars == null) {
            return;
        }
        Bar bar = playerBars.remove(jobId);
        if (bar != null) {
            player.hideBossBar(bar.bar);
        }
    }

    public void clear(Player player) {
        Map<String, Bar> playerBars = bars.remove(player.getUniqueId());
        if (playerBars != null) {
            for (Bar bar : playerBars.values()) {
                player.hideBossBar(bar.bar);
            }
        }
    }

    public String modeName(DisplayMode mode) {
        return plugin.messages().raw("display-modes." + mode.name().toLowerCase(Locale.ROOT));
    }

    /**
     * Numbers for XP: whole numbers above 100, one decimal below.
     */
    public static String number(double value) {
        if (Math.abs(value) >= 100 || value == Math.rint(value)) {
            return String.format(Locale.ROOT, "%,d", Math.round(value));
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static BossBar.Color color(String name) {
        try {
            return BossBar.Color.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return BossBar.Color.YELLOW;
        }
    }

    private static BossBar.Overlay overlay(String name) {
        try {
            return BossBar.Overlay.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return BossBar.Overlay.PROGRESS;
        }
    }

}
