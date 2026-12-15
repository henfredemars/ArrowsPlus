# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows to make them worth using. 

## Goals

- Make tipped arrows' potion effects more balanced considering the effort involved in crafting/finding tipped arrows. Many tipped arrow types are basically useless in Vanilla Minecraft. This plugin changes that by boosting the duration of effect of weaker arrow types. 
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
| Fire Resistance | 60 s |
| Fire Resistance (extended) | 163.6 s |
| Swiftness | 60 s |
| Swiftness (extended) | 163.6 s |
| Regeneration | 15 s , adding a few extra to account for time and effort hitting the target. |
| Regeneration (extended) | 30 s |
| Poison | 60 s |
| Poison (extended) | 163.6 s |
| Strength | 60 s |
| Strength (extended) | 163.6 s |
| Weakness | 60 s |
| Weakness (extended) | 163.6 s |
| Slow Falling | 120 s * |
| Slow Falling (extended) | 327.3 s * |
| Healing | No physical damage to living creatures! Still applies +4 HP (Strong Healing: +8 HP) from vanilla's instant heal. Roleplay as a support class! Undead mobs still take physical damage. Bypasses thorns enchantments. |
| Harming | Living creatures take the arrow's physical damage plus vanilla's harming. Undead take no physical damage, and vanilla's harming heals them, making harming arrows more powerful healers of undead. |

Only arrows shot by players are changed. Mob, raid and dispenser arrows keep
vanilla behavior.

\* Water Breathing, Night Vision and Slow Falling are boosted harder than the other
types, at double the standard durations. They were the least useful in vanilla
and need a stronger boost to have real use cases.

† Leaping is boosted harder still, to 300 s.

All other tipped arrows, including Slowness, Turtle Master and Luck, keep vanilla durations.

Crossbow shots deal +3 damage, which makes them similar to a "Power II+" bow.
Healing arrows are not changed, since they do no damage to living creatures.

There is also a small easter egg, for one particular player only.

## Requirements

- A [Paper](https://papermc.io/downloads/paper) 26.x server (latest first;
  wider version support may come later)
- Java 25

## Building

Builds run inside Docker, so no local JDK or IDE is needed. You only need Docker.

```
./build.sh          # produces build/libs/ArrowsPlus.jar
./run-server.sh     # optional: throwaway Paper test server with the plugin
```

## Installation

Drop the built jar into your server's `plugins/` directory and restart.


## License

[MIT](LICENSE)
