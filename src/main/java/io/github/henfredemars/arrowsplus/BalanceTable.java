package io.github.henfredemars.arrowsplus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * The rebalanced arrow durations (in ticks, 20 per second), documented in the README.
 *
 * <p>The rows are deliberately plain data that only reference {@link PotionType}. That enum
 * loads in a plain JVM, whereas {@link PotionEffectType} constants require a live server
 * registry. Keeping this table server-free lets the JUnit tests check the balance data,
 * README sync and design invariants without a Minecraft server or a mocking dependency.
 * {@link #resolve()} fills in each row's effect type and amplifier from the server-backed
 * Paper API when the plugin enables.
 */
final class BalanceTable {

    record Row(PotionType potionType, int ticks) {}

    /** The runtime effect and duration applied for one base potion type. */
    record Balance(PotionEffectType effect, int ticks, int amplifier) {}

    // Long variants use vanilla's 120:44 long-to-normal ratio on their base, except
    // Regeneration, which is capped at 2x its base because the 120:44 version is too strong.
    static final int NORMAL_TICKS = 60 * 20;
    static final int LONG_TICKS = 3273;                    // 163.6 s
    static final int REGEN_NORMAL_TICKS = 15 * 20;
    static final int REGEN_LONG_TICKS = 30 * 20;           // 30 s
    static final int BOOSTED_NORMAL_TICKS = 120 * 20;      // Water Breathing, Night Vision, Slow Falling
    static final int BOOSTED_LONG_TICKS = 6546;            // 327.3 s
    static final int LEAPING_NORMAL_TICKS = 300 * 20;
    static final int LEAPING_LONG_TICKS = 16364;           // 818.2 s

    // Strong variants keep their vanilla strong-to-normal arrow duration ratio:
    // half of the rebalanced normal duration for Swiftness, Strength, Leaping and
    // Regeneration.
    static final int STRONG_NORMAL_TICKS = NORMAL_TICKS / 2;          // 30 s
    static final int STRONG_LEAPING_TICKS = LEAPING_NORMAL_TICKS / 2; // 150 s
    static final int STRONG_REGEN_TICKS = REGEN_NORMAL_TICKS / 2;     // 7.5 s

    // Base potion type of a player-shot arrow -> rebalanced duration. Its effect and
    // amplifier are derived from PotionType by resolve(). Poison, Slowness and Turtle
    // Master (including their variants) keep vanilla durations on purpose. Luck is not
    // craftable in survival, so it is not listed.
    //
    // IMPORTANT: Every duration below must be strictly longer than the effect the
    // matching vanilla arrow applies (potion duration / 8) at the same amplifier.
    // onArrowHit applies the effect directly and vanilla applies its own shorter arrow
    // effect later; vanilla's merge only keeps the longer effect at equal amplifier.
    // That invariant is what stops the later vanilla effect from shortening ours.
    // If a duration here is ever shorter than its vanilla arrow effect, this design no
    // longer works.
    static final List<Row> ROWS = List.of(
            new Row(PotionType.WATER_BREATHING, BOOSTED_NORMAL_TICKS),
            new Row(PotionType.LONG_WATER_BREATHING, BOOSTED_LONG_TICKS),
            new Row(PotionType.NIGHT_VISION, BOOSTED_NORMAL_TICKS),
            new Row(PotionType.LONG_NIGHT_VISION, BOOSTED_LONG_TICKS),
            new Row(PotionType.INVISIBILITY, NORMAL_TICKS),
            new Row(PotionType.LONG_INVISIBILITY, LONG_TICKS),
            new Row(PotionType.LEAPING, LEAPING_NORMAL_TICKS),
            new Row(PotionType.LONG_LEAPING, LEAPING_LONG_TICKS),
            new Row(PotionType.STRONG_LEAPING, STRONG_LEAPING_TICKS),
            new Row(PotionType.FIRE_RESISTANCE, NORMAL_TICKS),
            new Row(PotionType.LONG_FIRE_RESISTANCE, LONG_TICKS),
            new Row(PotionType.SWIFTNESS, NORMAL_TICKS),
            new Row(PotionType.LONG_SWIFTNESS, LONG_TICKS),
            new Row(PotionType.STRONG_SWIFTNESS, STRONG_NORMAL_TICKS),
            new Row(PotionType.REGENERATION, REGEN_NORMAL_TICKS),
            new Row(PotionType.LONG_REGENERATION, REGEN_LONG_TICKS),
            new Row(PotionType.STRONG_REGENERATION, STRONG_REGEN_TICKS),
            new Row(PotionType.STRENGTH, NORMAL_TICKS),
            new Row(PotionType.LONG_STRENGTH, LONG_TICKS),
            new Row(PotionType.STRONG_STRENGTH, STRONG_NORMAL_TICKS),
            new Row(PotionType.WEAKNESS, NORMAL_TICKS),
            new Row(PotionType.LONG_WEAKNESS, LONG_TICKS),
            new Row(PotionType.SLOW_FALLING, BOOSTED_NORMAL_TICKS),
            new Row(PotionType.LONG_SLOW_FALLING, BOOSTED_LONG_TICKS));

    private BalanceTable() {}

    /**
     * Builds the runtime lookup from {@link #ROWS}. Each listed potion type must resolve
     * to exactly one vanilla effect, whose amplifier is reused for the rebalanced arrow.
     */
    static Map<PotionType, Balance> resolve() {
        EnumMap<PotionType, Balance> map = new EnumMap<>(PotionType.class);
        for (Row row : ROWS) {
            List<PotionEffect> effects = new ArrayList<>(row.potionType().getPotionEffects());
            if (effects.size() != 1) {
                throw new IllegalStateException("Expected one effect for " + row.potionType()
                        + " but found " + effects.size());
            }
            PotionEffect vanilla = effects.getFirst();
            map.put(row.potionType(),
                    new Balance(vanilla.getType(), row.ticks(), vanilla.getAmplifier()));
        }
        return Collections.unmodifiableMap(map);
    }
}
