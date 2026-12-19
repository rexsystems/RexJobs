package me.rexsystems.rexJobs.job;

/**
 * A bonus that switches on from a job level while the job is active.
 *
 * @param type      what the perk does
 * @param level     the job level it unlocks at
 * @param effect    potion effect key for {@link Type#EFFECT}, such as {@code haste}
 * @param amplifier effect amplifier, 0 is level I
 * @param chance    for {@link Type#DOUBLE_DROPS}: percent chance, a formula of {@code level} and {@code prestige}
 */
public record Perk(String id, Type type, int level, String effect, int amplifier, Formula chance, String name) {

    public enum Type {
        EFFECT,
        DOUBLE_DROPS
    }

    public boolean unlocked(int jobLevel) {
        return jobLevel >= level;
    }

    /**
     * @return the chance in percent, clamped to 0..100
     */
    public double chancePercent(int jobLevel, int prestige) {
        if (chance == null) {
            return 0;
        }
        return Math.max(0, Math.min(100, chance.eval(jobLevel, prestige)));
    }
}
