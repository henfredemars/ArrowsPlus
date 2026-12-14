# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows.

> **Status:** early development. Water Breathing arrows are rebalanced; other
> arrow types are not yet.

## Goals

- Make tipped arrows' potion effects more balanced considering the effort involved in crafting/finding tipped arrows. Many tipped arrow types are useless in Vanilla Minecraft. This plugin tries to make tipped arrows worth using. 
- Arrows tuned per arrow type.
- Only arrows shot by players are changed; mob, raid and dispenser arrows keep vanilla behavior to avoid issues with attempting to balance complex interactions. 
- Small, simple, and dependency free. 

## Balance Changes

Tipped arrows apply vanilla durations at 1/8 of the potion's length. Vanilla
values below are from that rule and are not yet checked in-game.

| Tipped arrow | Balanced | Vanilla | Difference |
|--------------|----------|---------|------------|
| Water Breathing | 60 s | 22.5 s | +37.5 s |
| Water Breathing (extended) | 163.6 s | 60 s | +103.6 s |
| Night Vision | 60 s | 22.5 s | +37.5 s |
| Night Vision (extended) | 163.6 s | 60 s | +103.6 s |
| Invisibility | 60 s | 22.5 s | +37.5 s |
| Invisibility (extended) | 163.6 s | 60 s | +103.6 s |
| Leaping | 60 s | 22.5 s | +37.5 s |
| Leaping (extended) | 163.6 s | 60 s | +103.6 s |
| Fire Resistance | 60 s | 22.5 s | +37.5 s |
| Fire Resistance (extended) | 163.6 s | 60 s | +103.6 s |
| Swiftness | 60 s | 22.5 s | +37.5 s |
| Swiftness (extended) | 163.6 s | 60 s | +103.6 s |
| Regeneration | 15 s | 5.6 s | +9.4 s |
| Regeneration (extended) | 40.9 s | 11.3 s | +29.7 s |
| Healing | 4 HP (Strong: 8 HP) | 4 HP (Strong: 8 HP) | 0 HP |
| Thorns | Thorns damage to a player whose healing arrow just hit is cancelled. | Thorns applies. | Cancelled. |

Only arrows shot by players are changed. Mob, raid and dispenser arrows keep
vanilla behavior.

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
