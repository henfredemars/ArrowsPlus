# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows to make them worth using.

## Goals

- Make tipped arrows' potion effects more balanced considering the effort involved in crafting/finding tipped arrows. Many tipped arrow types are basically useless in Vanilla Minecraft. This plugin changes that by boosting the duration of effect of weaker arrow types.
- Healing arrows actually heal, and cannot cause damage to a living creature, even with damaging bow effects.
- Arrows tuned per arrow type, not using blanket rules.
- Only arrows shot by players are changed; mob, raid and dispenser arrows keep vanilla behavior to avoid unforseen issues with interactions.
- Base damage of crossbows raised by +3, making them more suitable as a potential bow alternative (Power V bow dominates the arrow meta).
- Small, simple, and dependency free.

## Balance Changes

| Tipped arrow | Duration (player-shot) |
|--------------|------------------------|
| Water Breathing | 120 s * |
| Water Breathing (extended) | 327.3 s * |
| Night Vision | 120 s * |
| Night Vision (extended) | 327.3 s * |
| Invisibility | 60 s |
| Invisibility (extended) | 163.6 s |
| Leaping | 300 s † |
| Leaping (extended) | 818.2 s † |
| Leaping (strong) | 150 s |
| Fire Resistance | 60 s |
| Fire Resistance (extended) | 163.6 s |
| Swiftness | 60 s |
| Swiftness (extended) | 163.6 s |
| Swiftness (strong) | 30 s |
| Regeneration | 15 s, adding a few extra to account for time and effort hitting the target. |
| Regeneration (extended) | 30 s |
| Regeneration (strong) | 7.5 s |
| Strength | 60 s |
| Strength (extended) | 163.6 s |
| Strength (strong) | 30 s |
| Weakness | 60 s |
| Weakness (extended) | 163.6 s |
| Slow Falling | 120 s * |
| Slow Falling (extended) | 327.3 s * |
| Healing | Living, non-undead targets take no physical damage, are not ignited or knocked back by the arrow, and still receive vanilla's +4 HP (+8 HP for strong). The healed target's thorns do not damage the shooter. Undead take the arrow's physical damage plus vanilla's Instant Health harm, with bow effects such as Flame and Punch unchanged. |
| Harming | Living creatures take the arrow's physical damage plus vanilla's harming. Undead take no physical damage, and vanilla's harming heals them, making harming arrows more powerful healers of undead. |

Only arrows shot by players are changed. Mob, raid and dispenser arrows keep
vanilla behavior.

\* Water Breathing, Night Vision and Slow Falling are boosted harder than the other
types, at double the standard durations. They were the least useful in vanilla
and need a stronger boost to have real use cases.

† Leaping is boosted harder still, to 300 s.

Strong variants keep the vanilla strong-to-normal arrow duration ratio, applied to
the rebalanced normal duration. Regeneration II is therefore 7.5 s, which is still
longer than vanilla's 2.8 s strong Regeneration arrow.

All other tipped arrows, including Poison, Slowness, Turtle Master and Luck, keep
vanilla durations, including their strong variants where they exist.

Crossbow shots deal +3 damage, which makes them similar to a "Power II+" bow.
Healing arrows are excluded from this bonus, since they do no damage to living
creatures.

There is also a small easter egg, for one particular player only.

## Requirements

- A [Paper](https://papermc.io/downloads/paper) 26.x server (latest first;
  wider version support may come later)
- Java 25

## Building

Builds run inside Docker, so no local JDK or IDE is needed. You only need Docker.

```bash
./build.sh          # produces build/libs/ArrowsPlus.jar
./run-server.sh     # optional: throwaway Paper test server with the plugin
```

## Testing

The balance table, README synchronization and design invariants have JUnit tests
that run as part of the normal build:

```bash
./build.sh          # build + unit tests
./build.sh test     # unit tests only
```

`./test.sh` runs the integration tests against a throwaway Paper server in Docker.
It builds a test-only plugin jar plus a harness plugin, starts the server, and lets
the harness spawn arrows and check the real in-game results programmatically. No
player needs to join. The normal release jar is unaffected by the test build.

## Installation

Drop the built jar into your server's `plugins/` directory and restart.

## License

[MIT](LICENSE)
