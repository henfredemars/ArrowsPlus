# ArrowsPlus

A small [PaperMC](https://papermc.io/) plugin that rebalances the effects of tipped arrows.

> **Status:** early development. Nothing is implemented yet.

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

Builds run inside Docker, so no local JDK or IDE is needed. Instructions will
be added once the project scaffolding exists.

## Installation

Drop the built jar into your server's `plugins/` directory and restart.

## Configuration

There is no configuration. Balance values are fixed in the code.

## Development notes

This project is mostly or entirely AI-assisted ("vibe-coded"). See
[AGENTS.md](AGENTS.md) for the conventions that coding agents should follow.

## License

[MIT](LICENSE)
