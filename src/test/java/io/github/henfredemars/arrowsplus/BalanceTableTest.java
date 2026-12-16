package io.github.henfredemars.arrowsplus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.potion.PotionType;
import org.junit.jupiter.api.Test;

class BalanceTableTest {

    /** README row label -> base potion type it documents. */
    private static final Map<String, PotionType> README_LABELS = Map.ofEntries(
            Map.entry("Water Breathing", PotionType.WATER_BREATHING),
            Map.entry("Water Breathing (extended)", PotionType.LONG_WATER_BREATHING),
            Map.entry("Night Vision", PotionType.NIGHT_VISION),
            Map.entry("Night Vision (extended)", PotionType.LONG_NIGHT_VISION),
            Map.entry("Invisibility", PotionType.INVISIBILITY),
            Map.entry("Invisibility (extended)", PotionType.LONG_INVISIBILITY),
            Map.entry("Leaping", PotionType.LEAPING),
            Map.entry("Leaping (extended)", PotionType.LONG_LEAPING),
            Map.entry("Leaping (strong)", PotionType.STRONG_LEAPING),
            Map.entry("Fire Resistance", PotionType.FIRE_RESISTANCE),
            Map.entry("Fire Resistance (extended)", PotionType.LONG_FIRE_RESISTANCE),
            Map.entry("Swiftness", PotionType.SWIFTNESS),
            Map.entry("Swiftness (extended)", PotionType.LONG_SWIFTNESS),
            Map.entry("Swiftness (strong)", PotionType.STRONG_SWIFTNESS),
            Map.entry("Regeneration", PotionType.REGENERATION),
            Map.entry("Regeneration (extended)", PotionType.LONG_REGENERATION),
            Map.entry("Regeneration (strong)", PotionType.STRONG_REGENERATION),
            Map.entry("Strength", PotionType.STRENGTH),
            Map.entry("Strength (extended)", PotionType.LONG_STRENGTH),
            Map.entry("Strength (strong)", PotionType.STRONG_STRENGTH),
            Map.entry("Weakness", PotionType.WEAKNESS),
            Map.entry("Weakness (extended)", PotionType.LONG_WEAKNESS),
            Map.entry("Slow Falling", PotionType.SLOW_FALLING),
            Map.entry("Slow Falling (extended)", PotionType.LONG_SLOW_FALLING));

    /**
     * Vanilla potion-effect durations in ticks for the potion types above. Used to check
     * the design invariant without a server: rebalanced arrow durations must be strictly
     * longer than vanilla's arrow duration (potion duration / 8).
     */
    private static final Map<PotionType, Integer> VANILLA_POTION_TICKS = new EnumMap<>(Map.ofEntries(
            Map.entry(PotionType.WATER_BREATHING, 3600),
            Map.entry(PotionType.LONG_WATER_BREATHING, 9600),
            Map.entry(PotionType.NIGHT_VISION, 3600),
            Map.entry(PotionType.LONG_NIGHT_VISION, 9600),
            Map.entry(PotionType.INVISIBILITY, 3600),
            Map.entry(PotionType.LONG_INVISIBILITY, 9600),
            Map.entry(PotionType.LEAPING, 3600),
            Map.entry(PotionType.LONG_LEAPING, 9600),
            Map.entry(PotionType.STRONG_LEAPING, 1800),
            Map.entry(PotionType.FIRE_RESISTANCE, 3600),
            Map.entry(PotionType.LONG_FIRE_RESISTANCE, 9600),
            Map.entry(PotionType.SWIFTNESS, 3600),
            Map.entry(PotionType.LONG_SWIFTNESS, 9600),
            Map.entry(PotionType.STRONG_SWIFTNESS, 1800),
            Map.entry(PotionType.REGENERATION, 900),
            Map.entry(PotionType.LONG_REGENERATION, 1800),
            Map.entry(PotionType.STRONG_REGENERATION, 450),
            Map.entry(PotionType.STRENGTH, 3600),
            Map.entry(PotionType.LONG_STRENGTH, 9600),
            Map.entry(PotionType.STRONG_STRENGTH, 1800),
            Map.entry(PotionType.WEAKNESS, 1800),
            Map.entry(PotionType.LONG_WEAKNESS, 4800),
            Map.entry(PotionType.SLOW_FALLING, 1800),
            Map.entry(PotionType.LONG_SLOW_FALLING, 4800)));

    private static Map<PotionType, BalanceTable.Row> rowsByType() {
        Map<PotionType, BalanceTable.Row> map = new EnumMap<>(PotionType.class);
        for (BalanceTable.Row row : BalanceTable.ROWS) {
            BalanceTable.Row previous = map.put(row.potionType(), row);
            assertEquals(null, previous, "Duplicate balance row for " + row.potionType());
        }
        return map;
    }

    @Test
    void rowsCoverExactlyTheDocumentedPotionTypes() {
        Set<PotionType> expected = new HashSet<>(README_LABELS.values());
        assertEquals(expected, rowsByType().keySet());
    }

    @Test
    void untouchedPotionTypesStayOutOfBalanceTable() {
        Set<PotionType> rows = rowsByType().keySet();
        List<PotionType> untouched = List.of(
                PotionType.POISON, PotionType.LONG_POISON, PotionType.STRONG_POISON,
                PotionType.SLOWNESS, PotionType.LONG_SLOWNESS, PotionType.STRONG_SLOWNESS,
                PotionType.TURTLE_MASTER, PotionType.LONG_TURTLE_MASTER,
                PotionType.STRONG_TURTLE_MASTER, PotionType.LUCK);
        for (PotionType type : untouched) {
            assertFalse(rows.contains(type), "Unexpected balance row for untouched " + type);
        }
    }

    @Test
    void rebalancedDurationIsLongerThanVanillaArrowEffect() {
        for (BalanceTable.Row row : BalanceTable.ROWS) {
            Integer vanillaTicks = VANILLA_POTION_TICKS.get(row.potionType());
            assertTrue(vanillaTicks != null, "Missing vanilla duration fixture for " + row.potionType());
            double vanillaArrowTicks = vanillaTicks / 8.0;
            assertTrue(row.ticks() > vanillaArrowTicks,
                    row.potionType() + " rebalanced ticks " + row.ticks()
                            + " must exceed vanilla arrow effect " + vanillaArrowTicks);
        }
    }

    @Test
    void longVariantsKeepTheLongToNormalRatio() {
        Map<PotionType, BalanceTable.Row> rows = rowsByType();
        List<PotionType[]> pairs = List.of(
                new PotionType[] {PotionType.WATER_BREATHING, PotionType.LONG_WATER_BREATHING},
                new PotionType[] {PotionType.NIGHT_VISION, PotionType.LONG_NIGHT_VISION},
                new PotionType[] {PotionType.INVISIBILITY, PotionType.LONG_INVISIBILITY},
                new PotionType[] {PotionType.LEAPING, PotionType.LONG_LEAPING},
                new PotionType[] {PotionType.FIRE_RESISTANCE, PotionType.LONG_FIRE_RESISTANCE},
                new PotionType[] {PotionType.SWIFTNESS, PotionType.LONG_SWIFTNESS},
                new PotionType[] {PotionType.STRENGTH, PotionType.LONG_STRENGTH},
                new PotionType[] {PotionType.WEAKNESS, PotionType.LONG_WEAKNESS},
                new PotionType[] {PotionType.SLOW_FALLING, PotionType.LONG_SLOW_FALLING});
        for (PotionType[] pair : pairs) {
            int normal = rows.get(pair[0]).ticks();
            int extended = rows.get(pair[1]).ticks();
            assertTrue(extended >= normal * 120.0 / 44.0,
                    pair[1] + " (" + extended + ") must keep at least the 120:44 long ratio over "
                            + pair[0] + " (" + normal + ")");
        }

        // Regeneration is deliberately capped at 2x normal instead of the 120:44 ratio.
        int regenNormal = rows.get(PotionType.REGENERATION).ticks();
        int regenLong = rows.get(PotionType.LONG_REGENERATION).ticks();
        assertEquals(regenNormal * 2, regenLong);
        assertTrue(regenLong < regenNormal * 120.0 / 44.0);
    }

    @Test
    void strongVariantsUseVanillaStrongToNormalRatio() {
        Map<PotionType, BalanceTable.Row> rows = rowsByType();
        List<PotionType[]> triples = List.of(
                new PotionType[] {PotionType.LEAPING, PotionType.STRONG_LEAPING},
                new PotionType[] {PotionType.SWIFTNESS, PotionType.STRONG_SWIFTNESS},
                new PotionType[] {PotionType.STRENGTH, PotionType.STRONG_STRENGTH},
                new PotionType[] {PotionType.REGENERATION, PotionType.STRONG_REGENERATION});
        for (PotionType[] pair : triples) {
            int normal = rows.get(pair[0]).ticks();
            int strong = rows.get(pair[1]).ticks();
            double vanillaRatio = VANILLA_POTION_TICKS.get(pair[1])
                    / (double) VANILLA_POTION_TICKS.get(pair[0]);
            assertEquals(vanillaRatio, strong / (double) normal, 1e-9,
                    pair[1] + " must keep vanilla's strong-to-normal ratio over " + pair[0]);
        }
    }

    @Test
    void readmeBalanceTableMatchesCode() throws IOException {
        Map<PotionType, Integer> readmeTicks = parseReadmeDurations(Files.readAllLines(Path.of("README.md")));
        Map<PotionType, BalanceTable.Row> rows = rowsByType();

        assertEquals(rows.keySet(), readmeTicks.keySet(),
                "README balance rows must match BalanceTable rows");

        for (BalanceTable.Row row : BalanceTable.ROWS) {
            int documentedTicks = readmeTicks.get(row.potionType());
            double actualSeconds = row.ticks() / 20.0;
            double documentedSeconds = documentedTicks / 20.0;
            assertEquals(actualSeconds, documentedSeconds, 0.051,
                    "README duration for " + row.potionType() + " does not match "
                            + row.ticks() + " ticks (" + actualSeconds + " s)");
        }
    }

    /** Returns the duration documented for each balance row, converted from seconds to ticks. */
    private static Map<PotionType, Integer> parseReadmeDurations(List<String> lines) {
        Pattern duration = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*s(?:$|[\\s,;].*)");
        Map<PotionType, Integer> result = new EnumMap<>(PotionType.class);
        boolean inBalanceTable = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("| Tipped arrow")) {
                inBalanceTable = true;
                continue;
            }
            if (!inBalanceTable) {
                continue;
            }
            if (!line.startsWith("|")) {
                if (!line.isEmpty()) {
                    break;
                }
                continue;
            }
            String[] cells = line.split("\\|");
            if (cells.length < 3) {
                continue;
            }
            String label = cells[1].trim();
            String durationCell = cells[2].trim();
            Matcher matcher = duration.matcher(durationCell);
            if (!matcher.matches()) {
                continue; // Healing/Harming behavior rows.
            }
            PotionType type = README_LABELS.get(label);
            assertTrue(type != null, "Unknown balance row in README: " + label);
            double seconds = Double.parseDouble(matcher.group(1));
            int ticks = (int) Math.round(seconds * 20.0);
            Integer previous = result.put(type, ticks);
            assertEquals(null, previous, "Duplicate README row for " + type);
        }
        return result;
    }
}
