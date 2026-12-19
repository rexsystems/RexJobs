package me.rexsystems.rexJobs.config;

import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.data.DisplayMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Typed view of {@code settings:} in config.yml. Rebuilt on every reload and never changed afterwards.
 */
public record Settings(
        int maxJobs,
        String storageType,
        String tablePrefix,
        String mysqlHost,
        int mysqlPort,
        String mysqlDatabase,
        String mysqlUser,
        String mysqlPassword,
        String mysqlParameters,
        int saveIntervalMinutes,
        int paymentIntervalSeconds,
        int defaultMaxLevel,
        String xpCurve,
        String incomeFormula,
        String xpFormula,
        Set<String> disabledWorlds,
        boolean payInCreative,
        boolean joinConfirm,
        int rejoinCooldownMinutes,
        boolean leaveConfirm,
        boolean keepProgress,
        double xpLossPercent,
        boolean prestigeEnabled,
        int prestigeMax,
        double prestigeMoneyBonus,
        double prestigeXpBonus,
        List<String> prestigeCommands,
        boolean prestigeBroadcast,
        double capMoneyPerHour,
        double capXpPerHour,
        boolean placedBlocks,
        int maxTrackedPerChunk,
        Set<String> fullGrowthCrops,
        Set<String> generatedBlocks,
        int placePayDelaySeconds,
        Set<String> farmSpawnReasons,
        double farmMobMultiplier,
        int afkMinutes,
        int placeAfterBreakSeconds,
        int milkCooldownSeconds,
        boolean ignoreTamed,
        boolean ignoreNamed,
        BoosterSet.Stacking stacking,
        List<PermissionBoost> permissionBoosts,
        boolean boosterBroadcast,
        DisplayMode defaultDisplay,
        int bossbarSeconds,
        String bossbarColor,
        String bossbarOverlay,
        boolean levelUpTitle,
        int broadcastEvery,
        boolean showMaxLevel,
        int leaderboardRefreshMinutes,
        int leaderboardSize,
        int prestigeWeight,
        Map<String, SoundSpec> sounds) {

    public record PermissionBoost(String permission, double money, double xp) {
    }

    public static Settings from(FileConfiguration config) {
        String s = "settings.";
        List<PermissionBoost> boosts = new ArrayList<>();
        ConfigurationSection boostSection = config.getConfigurationSection(s + "boosters.permission-boosts");
        if (boostSection != null) {
            for (String key : boostSection.getKeys(false)) {
                ConfigurationSection group = boostSection.getConfigurationSection(key);
                if (group == null) {
                    continue;
                }
                String permission = group.getString("permission", "rexjobs.boost." + key);
                boosts.add(new PermissionBoost(permission, group.getDouble("money"), group.getDouble("xp")));
            }
        }
        Map<String, SoundSpec> sounds = new HashMap<>();
        ConfigurationSection soundSection = config.getConfigurationSection("sounds");
        if (soundSection != null) {
            for (String key : soundSection.getKeys(false)) {
                ConfigurationSection sound = soundSection.getConfigurationSection(key);
                if (sound != null) {
                    sounds.put(key, new SoundSpec(sound.getBoolean("enabled", true), sound.getString("sound", ""),
                            (float) sound.getDouble("volume", 1.0), (float) sound.getDouble("pitch", 1.0)));
                }
            }
        }
        BoosterSet.Stacking stacking = "highest".equalsIgnoreCase(config.getString(s + "boosters.stacking"))
                ? BoosterSet.Stacking.HIGHEST : BoosterSet.Stacking.ADD;
        return new Settings(
                Math.max(1, config.getInt(s + "max-jobs", 3)),
                config.getString(s + "storage.type", "sqlite").toLowerCase(Locale.ROOT),
                config.getString(s + "storage.table-prefix", "rexjobs_"),
                config.getString(s + "storage.mysql.host", "localhost"),
                config.getInt(s + "storage.mysql.port", 3306),
                config.getString(s + "storage.mysql.database", "minecraft"),
                config.getString(s + "storage.mysql.username", "root"),
                config.getString(s + "storage.mysql.password", ""),
                config.getString(s + "storage.mysql.parameters", ""),
                Math.max(1, config.getInt(s + "save-interval-minutes", 3)),
                Math.max(1, config.getInt(s + "payment-interval-seconds", 3)),
                Math.max(1, config.getInt(s + "max-level", 100)),
                config.getString(s + "xp-curve", "100 * level ^ 1.4 + 50"),
                config.getString(s + "income-formula", "base * (1 + (level - 1) * 0.02)"),
                config.getString(s + "xp-formula", "base"),
                lowerSet(config.getStringList(s + "disabled-worlds")),
                config.getBoolean(s + "pay-in-creative", false),
                config.getBoolean(s + "join.confirm", false),
                Math.max(0, config.getInt(s + "join.rejoin-cooldown-minutes", 30)),
                config.getBoolean(s + "leave.confirm", true),
                config.getBoolean(s + "leave.keep-progress", true),
                clamp(config.getDouble(s + "leave.xp-loss-percent", 0), 0, 100),
                config.getBoolean(s + "prestige.enabled", true),
                Math.max(0, config.getInt(s + "prestige.max", 10)),
                config.getDouble(s + "prestige.money-bonus-percent", 5),
                config.getDouble(s + "prestige.xp-bonus-percent", 0),
                config.getStringList(s + "prestige.commands"),
                config.getBoolean(s + "prestige.broadcast", true),
                Math.max(0, config.getDouble(s + "caps.money-per-hour", 0)),
                Math.max(0, config.getDouble(s + "caps.xp-per-hour", 0)),
                config.getBoolean(s + "anti-exploit.placed-blocks", true),
                Math.max(100, config.getInt(s + "anti-exploit.max-tracked-per-chunk", 25000)),
                lowerSet(config.getStringList(s + "anti-exploit.full-growth-crops")),
                lowerSet(config.getStringList(s + "anti-exploit.generated-blocks")),
                Math.max(0, config.getInt(s + "anti-exploit.place-pay-delay-seconds", 15)),
                upperSet(config.getStringList(s + "anti-exploit.farm-spawn-reasons")),
                clamp(config.getDouble(s + "anti-exploit.farm-mob-multiplier", 0), 0, 1),
                Math.max(0, config.getInt(s + "anti-exploit.afk-minutes", 5)),
                Math.max(0, config.getInt(s + "anti-exploit.place-after-break-seconds", 60)),
                Math.max(0, config.getInt(s + "anti-exploit.milk-cooldown-seconds", 60)),
                config.getBoolean(s + "anti-exploit.ignore-tamed", true),
                config.getBoolean(s + "anti-exploit.ignore-named", false),
                stacking,
                List.copyOf(boosts),
                config.getBoolean(s + "boosters.broadcast", true),
                DisplayMode.parse(config.getString(s + "display.default"), DisplayMode.ACTIONBAR),
                Math.max(1, config.getInt(s + "display.bossbar.seconds", 4)),
                config.getString(s + "display.bossbar.color", "YELLOW"),
                config.getString(s + "display.bossbar.overlay", "PROGRESS"),
                config.getBoolean(s + "display.level-up-title", true),
                Math.max(0, config.getInt(s + "display.broadcast-every", 25)),
                config.getBoolean(s + "display.show-max-level", true),
                Math.max(1, config.getInt(s + "leaderboard.refresh-minutes", 5)),
                Math.max(1, Math.min(100, config.getInt(s + "leaderboard.size", 10))),
                Math.max(0, config.getInt(s + "leaderboard.prestige-weight", 100)),
                Map.copyOf(sounds));
    }

    public SoundSpec sound(String key) {
        return sounds.getOrDefault(key, new SoundSpec(false, "", 1, 1));
    }

    public boolean worldDisabled(String world) {
        return world != null && disabledWorlds.contains(world.toLowerCase(Locale.ROOT));
    }

    private static Set<String> lowerSet(List<String> values) {
        Set<String> out = new HashSet<>();
        for (String value : values) {
            out.add(value.toLowerCase(Locale.ROOT).trim());
        }
        return Set.copyOf(out);
    }

    private static Set<String> upperSet(List<String> values) {
        Set<String> out = new HashSet<>();
        for (String value : values) {
            out.add(value.toUpperCase(Locale.ROOT).trim());
        }
        return Set.copyOf(out);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
