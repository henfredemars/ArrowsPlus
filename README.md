# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows.

> **Status:** early development. Water Breathing arrows are rebalanced; other
> arrow types are not yet.

## Goals

- Make tipped arrows' potion effects more balanced, tuned per arrow type
  (e.g. Water Breathing arrows last 1 minute instead of being useless).
- Only arrows shot by players are changed; mob, raid and dispenser arrows keep
  vanilla behavior.
- Stay small, dependency-free, and easy to drop into a Paper server.

## Balance

| Tipped arrow | Duration (player-shot) |
|--------------|------------------------|
| Water Breathing | 44 s |
| Water Breathing (extended) | 120 s |
| Night Vision | 44 s |
| Night Vision (extended) | 120 s |
| Invisibility | 44 s |
| Invisibility (extended) | 120 s |
| Leaping | 44 s |
| Leaping (extended) | 120 s |
| Fire Resistance | 44 s |
| Fire Resistance (extended) | 120 s |
| Swiftness | 44 s |
| Swiftness (extended) | 120 s |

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
