package me.rexsystems.rexJobs.config;

import me.rexsystems.rexJobs.job.ActionReward;
import me.rexsystems.rexJobs.job.ActionType;
import me.rexsystems.rexJobs.job.Formula;
import me.rexsystems.rexJobs.job.JobDefinition;
import me.rexsystems.rexJobs.job.LevelReward;
import me.rexsystems.rexJobs.job.Perk;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Reads every {@code jobs/*.yml}. A broken file is skipped with a clear console line; the rest still load.
 *
 * <p>Targets in an action table can be exact names ({@code stone}), vanilla tags ({@code #logs}, which also picks
 * up wood types added in later Minecraft versions), or patterns ({@code *_ore}). Exact names win over tags and
 * patterns, and {@code *} pays for anything not listed.</p>
 */
public final class JobLoader {

    public static final String[] DEFAULT_JOBS = JobLoaderNames.DEFAULTS;

    private final Logger logger;
    private final Settings settings;
    private int problems;

    public JobLoader(Logger logger, Settings settings) {
        this.logger = logger;
        this.settings = settings;
    }

    public int problems() {
        return problems;
    }

    public Map<String, JobDefinition> load(File folder) {
        Map<String, JobDefinition> jobs = new LinkedHashMap<>();
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            return jobs;
        }
        List<Map.Entry<Integer, JobDefinition>> ordered = new ArrayList<>();
        for (File file : files) {
            String id = file.getName().substring(0, file.getName().length() - 4).toLowerCase(Locale.ROOT);
            if (!JobDefinition.validId(id)) {
                warn(file.getName() + ": file names must be lower case letters, digits or dashes. Skipped.");
                continue;
            }
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            if (!yaml.getBoolean("enabled", true)) {
                continue;
            }
            try {
                ordered.add(Map.entry(yaml.getInt("order", 100), parse(id, yaml)));
            } catch (IllegalArgumentException ex) {
                warn(file.getName() + ": " + ex.getMessage() + ". This job was skipped.");
            }
        }
        ordered.sort(Comparator.<Map.Entry<Integer, JobDefinition>>comparingInt(Map.Entry::getKey)
                .thenComparing(e -> e.getValue().id()));
        for (Map.Entry<Integer, JobDefinition> entry : ordered) {
            jobs.put(entry.getValue().id(), entry.getValue());
        }
        return jobs;
    }

    JobDefinition parse(String id, ConfigurationSection yaml) {
        JobDefinition.Builder builder = JobDefinition.builder(id)
                .displayName(yaml.getString("display-name", id))
                .description(yaml.getStringList("description"))
                .icon(yaml.getString("icon", "paper"))
                .color(yaml.getString("color", "<white>"))
                .maxLevel(yaml.getInt("max-level", settings.defaultMaxLevel()))
                .permission(yaml.getString("permission", ""))
                .disabledWorlds(yaml.getStringList("disabled-worlds"))
                .menuSlot(yaml.getInt("menu-slot", -1));

        builder.xpCurve(formula(yaml.getString("xp-curve", settings.xpCurve()), "xp-curve", "level", "prestige"));
        builder.income(formula(yaml.getString("income-formula", settings.incomeFormula()), "income-formula",
                "base", "level", "prestige"));
        builder.xpGain(formula(yaml.getString("xp-formula", settings.xpFormula()), "xp-formula",
                "base", "level", "prestige"));

        ConfigurationSection requirements = yaml.getConfigurationSection("requirements");
        if (requirements != null) {
            Map<String, Integer> map = new HashMap<>();
            for (String job : requirements.getKeys(false)) {
                map.put(job.toLowerCase(Locale.ROOT), requirements.getInt(job));
            }
            builder.requirements(map);
        }

        ConfigurationSection actions = yaml.getConfigurationSection("actions");
        if (actions == null || actions.getKeys(false).isEmpty()) {
            throw new IllegalArgumentException("it has no actions: section, so it would never pay");
        }
        for (String rawType : actions.getKeys(false)) {
            String type = ActionType.normalize(rawType);
            ConfigurationSection table = actions.getConfigurationSection(rawType);
            if (table == null) {
                warn(id + ".yml: actions." + rawType + " must be a list of targets");
                continue;
            }
            readActions(id, type, table, builder);
        }

        ConfigurationSection rewards = yaml.getConfigurationSection("rewards");
        if (rewards != null) {
            for (String key : rewards.getKeys(false)) {
                ConfigurationSection entry = rewards.getConfigurationSection(key);
                if (entry == null) {
                    continue;
                }
                LevelReward reward = new LevelReward(entry.getDouble("money"), entry.getStringList("commands"),
                        entry.getString("message", ""));
                String lower = key.toLowerCase(Locale.ROOT);
                try {
                    if (lower.startsWith("every-")) {
                        builder.repeatingReward(Integer.parseInt(lower.substring(6)), reward);
                    } else {
                        builder.levelReward(Integer.parseInt(lower), reward);
                    }
                } catch (NumberFormatException ex) {
                    warn(id + ".yml: reward key '" + key + "' must be a level number or every-<number>");
                }
            }
        }

        ConfigurationSection perks = yaml.getConfigurationSection("perks");
        if (perks != null) {
            for (String key : perks.getKeys(false)) {
                ConfigurationSection perk = perks.getConfigurationSection(key);
                if (perk == null) {
                    continue;
                }
                String type = perk.getString("type", "effect").toLowerCase(Locale.ROOT).replace('_', '-');
                String name = perk.getString("name", key);
                int level = Math.max(1, perk.getInt("level", 1));
                switch (type) {
                    case "effect" -> builder.perk(new Perk(key, Perk.Type.EFFECT, level,
                            perk.getString("effect", "haste").toLowerCase(Locale.ROOT),
                            Math.max(0, perk.getInt("amplifier", 0)), null, name));
                    case "double-drops" -> builder.perk(new Perk(key, Perk.Type.DOUBLE_DROPS, level, null, 0,
                            formula(perk.getString("chance", "level * 0.2"), "perks." + key + ".chance",
                                    "level", "prestige"), name));
                    default -> warn(id + ".yml: perk '" + key + "' has unknown type '" + type
                            + "' (use effect or double-drops)");
                }
            }
        }
        return builder.build();
    }

    private void readActions(String job, String type, ConfigurationSection table, JobDefinition.Builder builder) {
        Map<String, ActionReward> exact = new LinkedHashMap<>();
        List<Map.Entry<String, ActionReward>> patterns = new ArrayList<>();
        for (String target : table.getKeys(false)) {
            ActionReward reward = reward(table, target);
            if (reward == null) {
                warn(job + ".yml: actions." + type.toLowerCase(Locale.ROOT) + "." + target
                        + " needs money and xp, like {money: 0.5, xp: 2} or \"0.5 2\"");
                continue;
            }
            String key = target.toLowerCase(Locale.ROOT).trim();
            if (key.equals("*") || (!key.startsWith("#") && !key.contains("*"))) {
                exact.put(key, reward);
            } else {
                patterns.add(Map.entry(key, reward));
            }
        }
        // Tags and patterns first, so an exact line for one block can override its tag.
        for (Map.Entry<String, ActionReward> pattern : patterns) {
            List<String> names = expand(type, pattern.getKey());
            if (names.isEmpty()) {
                warn(job + ".yml: '" + pattern.getKey() + "' in " + type.toLowerCase(Locale.ROOT)
                        + " matches nothing on this server version");
            }
            for (String name : names) {
                builder.action(type, name, pattern.getValue());
            }
        }
        exact.forEach((target, reward) -> builder.action(type, target, reward));
    }

    private static ActionReward reward(ConfigurationSection table, String target) {
        if (table.isConfigurationSection(target)) {
            ConfigurationSection entry = table.getConfigurationSection(target);
            return new ActionReward(entry.getDouble("money"), entry.getDouble("xp"));
        }
        String inline = table.getString(target);
        if (inline == null) {
            if (table.isDouble(target) || table.isInt(target)) {
                return new ActionReward(table.getDouble(target), 0);
            }
            return null;
        }
        String[] parts = inline.trim().split("[\\s,]+");
        try {
            double money = Double.parseDouble(parts[0]);
            double xp = parts.length > 1 ? Double.parseDouble(parts[1]) : 0;
            return new ActionReward(money, xp);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * Turns {@code #tag} or {@code *_pattern} into concrete lower-case names for the action's kind of target.
     */
    private static List<String> expand(String type, String key) {
        Kind kind = Kind.of(type);
        List<String> out = new ArrayList<>();
        if (key.startsWith("#")) {
            String tagName = key.substring(1);
            NamespacedKey tagKey = tagName.contains(":") ? NamespacedKey.fromString(tagName)
                    : NamespacedKey.minecraft(tagName);
            if (tagKey == null) {
                return out;
            }
            for (Tag<?> tag : tags(kind, tagKey)) {
                for (Object value : tag.getValues()) {
                    if (value instanceof Keyed keyed) {
                        out.add(keyed.getKey().getKey());
                    }
                }
            }
            return out.stream().distinct().toList();
        }
        Pattern regex = Pattern.compile("^" + Arrays.stream(key.split("\\*", -1))
                .map(Pattern::quote).reduce((a, b) -> a + ".*" + b).orElse("") + "$");
        if (kind == Kind.ENTITY) {
            for (EntityType entity : EntityType.values()) {
                String name;
                try {
                    name = entity.getKey().getKey();
                } catch (RuntimeException noKey) {
                    continue;
                }
                if (regex.matcher(name).matches()) {
                    out.add(name);
                }
            }
        } else {
            for (Material material : Material.values()) {
                if (material.name().startsWith("LEGACY_")) {
                    continue;
                }
                if (kind == Kind.BLOCK && !material.isBlock()) {
                    continue;
                }
                if (kind == Kind.ITEM && !material.isItem()) {
                    continue;
                }
                String name = material.getKey().getKey();
                if (regex.matcher(name).matches()) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    private static List<Tag<?>> tags(Kind kind, NamespacedKey key) {
        List<Tag<?>> out = new ArrayList<>();
        try {
            switch (kind) {
                case BLOCK -> add(out, Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class));
                case ITEM -> {
                    add(out, Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class));
                    if (out.isEmpty()) {
                        add(out, Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class));
                    }
                }
                case ENTITY -> add(out, Bukkit.getTag(Tag.REGISTRY_ENTITY_TYPES, key, EntityType.class));
            }
        } catch (IllegalArgumentException ignored) {
            // Unknown registry on this version.
        }
        return out;
    }

    private static void add(List<Tag<?>> out, Tag<?> tag) {
        if (tag != null) {
            out.add(tag);
        }
    }

    private Formula formula(String expression, String where, String... variables) {
        try {
            return Formula.compile(expression, variables);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(where + " '" + expression + "' is not valid: " + ex.getMessage());
        }
    }

    private void warn(String message) {
        problems++;
        logger.warning(message);
    }

    /** What kind of name an action's targets are. */
    enum Kind {
        BLOCK,
        ITEM,
        ENTITY;

        static Kind of(String type) {
            return switch (type) {
                case "BREAK", "PLACE", "HARVEST" -> BLOCK;
                case "KILL", "BREED", "TAME", "SHEAR", "MILK" -> ENTITY;
                default -> ITEM;
            };
        }
    }
}
