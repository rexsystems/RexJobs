package me.rexsystems.rexJobs.job;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * One job as loaded from {@code jobs/<id>.yml}. Immutable, so it is safe to read from any thread.
 */
public final class JobDefinition {

    /** Key used in an action table for "anything not listed". */
    public static final String WILDCARD = "*";

    private final String id;
    private final String displayName;
    private final List<String> description;
    private final String icon;
    private final String color;
    private final int maxLevel;
    private final String permission;
    private final Map<String, Integer> requirements;
    private final List<String> disabledWorlds;
    private final Formula xpCurve;
    private final Formula income;
    private final Formula xpGain;
    private final Map<String, Map<String, ActionReward>> actions;
    private final Map<Integer, LevelReward> levelRewards;
    private final Map<Integer, LevelReward> repeatingRewards;
    private final List<Perk> perks;
    private final int menuSlot;

    private JobDefinition(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName == null ? builder.id : builder.displayName;
        this.description = List.copyOf(builder.description);
        this.icon = builder.icon;
        this.color = builder.color;
        this.maxLevel = Math.max(1, builder.maxLevel);
        this.permission = builder.permission == null ? "" : builder.permission;
        this.requirements = Map.copyOf(builder.requirements);
        this.disabledWorlds = builder.disabledWorlds.stream().map(w -> w.toLowerCase(Locale.ROOT)).toList();
        this.xpCurve = builder.xpCurve;
        this.income = builder.income;
        this.xpGain = builder.xpGain;
        Map<String, Map<String, ActionReward>> copy = new HashMap<>();
        builder.actions.forEach((type, table) -> copy.put(type, Map.copyOf(table)));
        this.actions = Map.copyOf(copy);
        this.levelRewards = new TreeMap<>(builder.levelRewards);
        this.repeatingRewards = new TreeMap<>(builder.repeatingRewards);
        this.perks = List.copyOf(builder.perks);
        this.menuSlot = builder.menuSlot;
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    /**
     * Job ids are lower case letters, digits and dashes, so placeholders like {@code level_miner} parse cleanly.
     */
    public static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9-]{1,32}");
    }

    /**
     * @return what this job pays for the action on that target, or {@code null} when it pays nothing
     */
    public ActionReward reward(String actionType, String target) {
        Map<String, ActionReward> table = actions.get(actionType);
        if (table == null) {
            return null;
        }
        ActionReward exact = target == null ? null : table.get(target.toLowerCase(Locale.ROOT));
        return exact != null ? exact : table.get(WILDCARD);
    }

    public boolean paysFor(String actionType) {
        return actions.containsKey(actionType);
    }

    /**
     * XP needed to go from {@code level} to {@code level + 1}.
     */
    public double xpToNext(int level, int prestige) {
        return Math.max(1.0D, xpCurve.eval(level, prestige));
    }

    public double scaleMoney(double base, int level, int prestige) {
        return income.eval(base, level, prestige);
    }

    public double scaleXp(double base, int level, int prestige) {
        return xpGain.eval(base, level, prestige);
    }

    /**
     * Rewards for reaching {@code level}: the exact entry, plus every repeating entry that divides it.
     */
    public List<LevelReward> rewardsFor(int level) {
        java.util.ArrayList<LevelReward> out = new java.util.ArrayList<>();
        LevelReward exact = levelRewards.get(level);
        if (exact != null) {
            out.add(exact);
        }
        repeatingRewards.forEach((every, reward) -> {
            if (every > 0 && level % every == 0) {
                out.add(reward);
            }
        });
        return out;
    }

    public boolean enabledIn(String world) {
        return world == null || !disabledWorlds.contains(world.toLowerCase(Locale.ROOT));
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public List<String> description() {
        return description;
    }

    public String icon() {
        return icon;
    }

    public String color() {
        return color;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public String permission() {
        return permission;
    }

    public Map<String, Integer> requirements() {
        return requirements;
    }

    public Map<String, Map<String, ActionReward>> actions() {
        return actions;
    }

    public Map<Integer, LevelReward> levelRewards() {
        return levelRewards;
    }

    public Map<Integer, LevelReward> repeatingRewards() {
        return repeatingRewards;
    }

    public List<Perk> perks() {
        return perks;
    }

    public int menuSlot() {
        return menuSlot;
    }

    public static final class Builder {
        private final String id;
        private String displayName;
        private List<String> description = List.of();
        private String icon = "paper";
        private String color = "<white>";
        private int maxLevel = 100;
        private String permission;
        private Map<String, Integer> requirements = Map.of();
        private List<String> disabledWorlds = List.of();
        private Formula xpCurve = Formula.compile("100 * level ^ 1.4 + 50", "level", "prestige");
        private Formula income = Formula.compile("base * (1 + (level - 1) * 0.02)", "base", "level", "prestige");
        private Formula xpGain = Formula.compile("base", "base", "level", "prestige");
        private final Map<String, Map<String, ActionReward>> actions = new HashMap<>();
        private final Map<Integer, LevelReward> levelRewards = new HashMap<>();
        private final Map<Integer, LevelReward> repeatingRewards = new HashMap<>();
        private final java.util.ArrayList<Perk> perks = new java.util.ArrayList<>();
        private int menuSlot = -1;

        private Builder(String id) {
            this.id = id;
        }

        public Builder displayName(String value) { this.displayName = value; return this; }
        public Builder description(List<String> value) { this.description = value == null ? List.of() : value; return this; }
        public Builder icon(String value) { this.icon = value; return this; }
        public Builder color(String value) { this.color = value; return this; }
        public Builder maxLevel(int value) { this.maxLevel = value; return this; }
        public Builder permission(String value) { this.permission = value; return this; }
        public Builder requirements(Map<String, Integer> value) { this.requirements = value == null ? Map.of() : value; return this; }
        public Builder disabledWorlds(List<String> value) { this.disabledWorlds = value == null ? List.of() : value; return this; }
        public Builder xpCurve(Formula value) { this.xpCurve = value; return this; }
        public Builder income(Formula value) { this.income = value; return this; }
        public Builder xpGain(Formula value) { this.xpGain = value; return this; }
        public Builder menuSlot(int value) { this.menuSlot = value; return this; }

        public Builder action(String type, String target, ActionReward reward) {
            actions.computeIfAbsent(ActionType.normalize(type), k -> new HashMap<>())
                    .put(target.toLowerCase(Locale.ROOT), reward);
            return this;
        }

        public Builder levelReward(int level, LevelReward reward) {
            levelRewards.put(level, reward);
            return this;
        }

        public Builder repeatingReward(int every, LevelReward reward) {
            repeatingRewards.put(every, reward);
            return this;
        }

        public Builder perk(Perk perk) {
            perks.add(perk);
            return this;
        }

        public JobDefinition build() {
            if (!validId(id)) {
                throw new IllegalArgumentException("job id '" + id + "' must be lower case letters, digits or dashes");
            }
            return new JobDefinition(this);
        }
    }
}
