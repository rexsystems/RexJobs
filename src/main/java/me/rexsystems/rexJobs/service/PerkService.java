package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.job.Perk;
import me.rexsystems.rexJobs.util.SchedulerUtils;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Job perks: lasting potion effects and a chance for double drops, unlocked by level.
 */
public final class PerkService {

    private static final int EFFECT_TICKS = 20 * 15;
    private static final int REFRESH_BELOW_TICKS = 20 * 8;

    private final RexJobs plugin;

    public PerkService(RexJobs plugin) {
        this.plugin = plugin;
    }

    /**
     * Re-applies effect perks for everyone online. Runs every few seconds.
     */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            SchedulerUtils.runForPlayer(plugin, player, () -> refresh(player));
        }
    }

    /**
     * Gives the player the effects their jobs unlock. Effects are short and refreshed, so leaving a job or losing a
     * level simply lets them run out, and effects from beacons or potions are never removed.
     */
    public void refresh(Player player) {
        PlayerData data = plugin.players().get(player);
        if (data == null || !player.isOnline()) {
            return;
        }
        Map<PotionEffectType, Integer> wanted = new HashMap<>();
        for (String jobId : data.activeJobs()) {
            JobDefinition job = plugin.config().job(jobId);
            if (job == null || !job.enabledIn(player.getWorld().getName())) {
                continue;
            }
            int level = data.level(jobId);
            for (Perk perk : job.perks()) {
                if (perk.type() != Perk.Type.EFFECT || !perk.unlocked(level)) {
                    continue;
                }
                PotionEffectType type = effect(perk.effect());
                if (type != null) {
                    wanted.merge(type, perk.amplifier(), Math::max);
                }
            }
        }
        for (Map.Entry<PotionEffectType, Integer> entry : wanted.entrySet()) {
            PotionEffect current = player.getPotionEffect(entry.getKey());
            if (current != null && (current.getAmplifier() > entry.getValue()
                    || (current.getAmplifier() == entry.getValue()
                    && (current.getDuration() > REFRESH_BELOW_TICKS || current.isInfinite())))) {
                continue;
            }
            player.addPotionEffect(new PotionEffect(entry.getKey(), EFFECT_TICKS, entry.getValue(), true, false, true));
        }
    }

    /**
     * Rolls the double drop perks of every active job that pays for breaking this block.
     */
    public boolean rollDoubleDrops(Player player, String target) {
        PlayerData data = plugin.players().get(player);
        if (data == null) {
            return false;
        }
        double best = 0;
        for (String jobId : data.activeJobs()) {
            JobDefinition job = plugin.config().job(jobId);
            if (job == null || job.reward("BREAK", target) == null) {
                continue;
            }
            JobProgress progress = data.progress(jobId);
            if (progress == null) {
                continue;
            }
            for (Perk perk : job.perks()) {
                if (perk.type() == Perk.Type.DOUBLE_DROPS && perk.unlocked(progress.level())) {
                    best = Math.max(best, perk.chancePercent(progress.level(), progress.prestigeLevel()));
                }
            }
        }
        return best > 0 && ThreadLocalRandom.current().nextDouble(100) < best;
    }

    public static PotionEffectType effect(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        NamespacedKey namespaced = key.contains(":") ? NamespacedKey.fromString(key) : NamespacedKey.minecraft(key);
        return namespaced == null ? null : Registry.EFFECT.get(namespaced);
    }
}
