package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.api.event.JobPaymentEvent;
import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.config.Settings;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.economy.VaultHook;
import me.rexsystems.rexJobs.job.ActionReward;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.payment.MoneyBuffer;
import me.rexsystems.rexJobs.payment.Payment;
import me.rexsystems.rexJobs.payment.PaymentCalculator;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import me.rexsystems.rexJobs.util.TimeFormat;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The heart of RexJobs: turns an action into XP right away and money in batches.
 */
public final class PaymentService {

    private final RexJobs plugin;
    private final Map<UUID, MoneyBuffer> buffers = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> afkWarned = new ConcurrentHashMap<>();

    public PaymentService(RexJobs plugin) {
        this.plugin = plugin;
    }

    /**
     * Pays every active job of the player that pays for this action.
     *
     * @param action     action name, such as BREAK
     * @param target     lower-case target, such as stone
     * @param amount     how many times it happened (items crafted, enchantment level...)
     * @param multiplier extra factor, for example the farm mob share
     * @return whether at least one job paid something
     */
    public boolean handle(Player player, String action, String target, int amount, double multiplier) {
        if (player == null || amount <= 0 || multiplier <= 0) {
            return false;
        }
        Settings settings = plugin.settings();
        PlayerData data = plugin.players().get(player);
        if (data == null || data.activeCount() == 0) {
            return false;
        }
        if (!settings.payInCreative() && player.getGameMode() == GameMode.CREATIVE) {
            return false;
        }
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }
        String world = player.getWorld().getName();
        if (settings.worldDisabled(world)) {
            return false;
        }
        if (plugin.afk().isAfk(player)) {
            if (afkWarned.putIfAbsent(player.getUniqueId(), Boolean.TRUE) == null) {
                plugin.messages().send(player, "afk-warning");
            }
            return false;
        }
        afkWarned.remove(player.getUniqueId());

        String key = target == null ? "" : target.toLowerCase(Locale.ROOT);
        boolean paid = false;
        for (String jobId : data.activeJobs()) {
            JobDefinition job = plugin.config().job(jobId);
            if (job == null || !job.enabledIn(world)) {
                continue;
            }
            ActionReward reward = job.reward(action, key);
            if (reward == null || reward.isEmpty()) {
                continue;
            }
            paid |= pay(player, data, job, action, key, reward, amount, multiplier);
        }
        return paid;
    }

    private boolean pay(Player player, PlayerData data, JobDefinition job, String action, String target,
                        ActionReward reward, int amount, double multiplier) {
        JobProgress progress = data.progress(job.id());
        if (progress == null) {
            return false;
        }
        BoosterSet.Bonus bonus = plugin.boosters().bonus(player, job.id(), progress.prestigeLevel());
        Payment payment = PaymentCalculator.calculate(job, reward, progress.level(), progress.prestigeLevel(),
                bonus, multiplier, amount);
        if (payment.isZero()) {
            return false;
        }
        JobPaymentEvent event = new JobPaymentEvent(player, job, action, target, payment.money(), payment.xp());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return false;
        }
        Settings settings = plugin.settings();
        long now = System.currentTimeMillis();
        double[] capped = data.applyHourlyCap(event.getMoney(), event.getXp(), settings.capMoneyPerHour(),
                settings.capXpPerHour(), now);
        double money = capped[0];
        double xp = capped[1];
        if (capped[2] > 0) {
            plugin.messages().send(player, "cap-reached",
                    "time", TimeFormat.format(Duration.ofMinutes(data.capMinutesLeft(now))));
        }
        if (money == 0 && xp <= 0) {
            return false;
        }
        int fromLevel = progress.level();
        int gained = data.addXp(job, xp);
        if (money != 0) {
            data.addEarned(job.id(), money);
        }
        buffers.computeIfAbsent(player.getUniqueId(), k -> new MoneyBuffer()).add(job.id(), money, xp);
        plugin.display().gained(player, job, money);
        if (gained > 0) {
            plugin.jobs().onLevelUp(player, job, fromLevel, fromLevel + gained);
        }
        return true;
    }

    /**
     * Pays out what each player collected since the last call. Runs on the global thread every few seconds.
     */
    public void flush() {
        for (Map.Entry<UUID, MoneyBuffer> entry : buffers.entrySet()) {
            MoneyBuffer.Drain drain = entry.getValue().drain();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (drain == null) {
                if (player == null) {
                    buffers.remove(entry.getKey(), entry.getValue());
                }
                continue;
            }
            BigDecimal money = drain.money();
            if (money.signum() > 0) {
                VaultHook.deposit(player != null ? player : Bukkit.getOfflinePlayer(entry.getKey()), money);
            } else if (money.signum() < 0) {
                VaultHook.withdraw(player != null ? player : Bukkit.getOfflinePlayer(entry.getKey()), money.negate());
            }
            if (player != null) {
                SchedulerUtils.runForPlayer(plugin, player, () -> plugin.display().summary(player, drain));
            }
        }
    }

    public void forget(UUID uuid) {
        afkWarned.remove(uuid);
    }

    /**
     * Money and XP one action would give this player right now, for the info menu.
     */
    public Payment preview(Player player, JobDefinition job, ActionReward reward) {
        PlayerData data = plugin.players().get(player);
        JobProgress progress = data == null ? null : data.progress(job.id());
        int level = progress == null ? 1 : progress.level();
        int prestige = progress == null ? 0 : progress.prestigeLevel();
        return PaymentCalculator.calculate(job, reward, level, prestige,
                plugin.boosters().bonus(player, job.id(), prestige), 1, 1);
    }

    /**
     * Current income multiplier compared with the base reward, for menus (x1.24).
     */
    public double incomeMultiplier(Player player, JobDefinition job, int level, int prestige) {
        Payment one = PaymentCalculator.calculate(job, new ActionReward(1, 0), level, prestige,
                plugin.boosters().bonus(player, job.id(), prestige), 1, 1);
        return one.money();
    }

    public List<UUID> pendingPlayers() {
        return List.copyOf(buffers.keySet());
    }
}
