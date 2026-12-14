# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows to make them worth using. 

## Goals

- Make tipped arrows' potion effects more balanced considering the effort involved in crafting/finding tipped arrows. Many tipped arrow types are basically useless in Vanilla Minecraft. This plugin changes that. 
- Arrows tuned per arrow type, not using blanket rules. 
- Only arrows shot by players are changed; mob, raid and dispenser arrows keep vanilla behavior to avoid unforseen issues with interactions. 
- Small, simple, and dependency free. 

## Balance Changes

| Tipped arrow | Duration (player-shot) |
|--------------|------------------------|
| Water Breathing | 60 s |
| Water Breathing (extended) | 163.6 s |
| Night Vision | 60 s |
| Night Vision (extended) | 163.6 s |
| Invisibility | 60 s |
| Invisibility (extended) | 163.6 s |
| Leaping | 60 s |
| Leaping (extended) | 163.6 s |
| Fire Resistance | 60 s |
| Fire Resistance (extended) | 163.6 s |
| Swiftness | 60 s |
| Swiftness (extended) | 163.6 s |
| Regeneration | 15 s , adding a few extra to account for time and effort hitting the target. |
| Regeneration (extended) | 40.9 s |
| Healing | No physical damage to living creatures! Still applies +4 HP (Strong Healing: +8 HP) from vanilla's instant heal. Roleplay as a support class! Undead mobs still take physical damage. Bypasses thorns enchantments. |
| Harming | Living creatures take the arrow's physical damage plus vanilla's harming. Undead take no physical damage, and vanilla's harming heals them, making harming arrows more powerful healers of undead. |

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
