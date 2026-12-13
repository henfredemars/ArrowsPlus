# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows.

> **Status:** early development. The plugin builds and loads; no rebalances
> are implemented yet.

## Goals

- Make tipped arrows' potion effects more balanced, tuned per arrow type
  (e.g. Water Breathing arrows last 1 minute instead of being useless).
- Only arrows shot by players are changed; mob, raid and dispenser arrows keep
  vanilla behavior.
- Stay small, dependency-free, and easy to drop into a Paper server.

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
