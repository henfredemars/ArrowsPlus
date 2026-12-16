# AGENTS.md

Guidance for AI coding agents working on ArrowsPlus.

## Project overview

ArrowsPlus is a small PaperMC plugin, using the classic Bukkit-style
`plugin.yml` format, that rebalances the effects of tipped arrows. It is
intentionally tiny: prefer simple, readable code over abstraction. 

## Tech stack

- Language: Java 25 (to be verified against Paper's actual requirement)
- Platform: Paper API only. No NMS/internals, no paper-plugin.yml, no
  bootstrappers. Use a plain `plugin.yml`.
- Build tool: Gradle (Kotlin DSL, wrapper committed). No paperweight.
- Builds run inside Docker (`eclipse-temurin:25-jdk`). No local JDK or IDE
  should be required. Provide a `build.sh` that runs the build in a container
  with a named volume for the Gradle cache and the host user's UID.
- Target: latest *stable* Paper 26.x first (26.3 at time of writing; 26.4 is
  still alpha). Java 25 is confirmed by the Paper docs.
- Docker only; Podman compatibility is not a goal.

## Design decisions

- Balance is defined per tipped arrow type, as named constants in one place.
  Each arrow type is tuned independently. No user-facing config, no
  `config.yml`, no reload command (so no Brigadier needed).
- Only arrows shot by a `Player` are modified. Arrows from mobs, dispensers,
  etc. must keep vanilla behavior (avoids unintentionally changing raids and
  mob fights).
- Modify effects on hit. Apply the rebalanced effect directly from
  `ProjectileHitEvent` with `addPotionEffect`. This does not depend on
  `EntityPotionEffectEvent` or on identifying which arrow caused an effect, so
  piercing arrows and simultaneous hits work.
- This direct-apply approach relies on an invariant: every typed arrow's
  `BALANCE` duration must be strictly longer than the matching vanilla arrow
  effect (potion duration / 8) at the same amplifier. Vanilla applies its own
  shorter arrow effect later, and the longer effect wins. If a rebalanced
  duration becomes shorter than vanilla's arrow effect, this design no longer
  guarantees the final duration.
- Use only stable, commonly used events and API. Avoid anything deprecated or
  marked experimental.
- Look up potion effects/types via the registry or API constants where
  possible so new or renamed types do not force code changes.
- Pin the Paper API version and `api-version` in a single place in the build.

## Balance changes

The current numbers and effects are in the README "Balance" section, and the
rows in `BalanceTable.java` are the source of truth. The rows are kept free of
`PotionEffectType` references so JUnit can test them without a server; the
plugin resolves each row's effect and amplifier from the Paper API on enable.
Do not repeat the numbers here; update the README and the code together.

Principle: keep the vanilla trade-off between potion tiers. Long variants keep
at least vanilla's long-to-normal ratio (the current long times use a 120:44
ratio, except Regeneration, which is capped at 2x normal). Strong variants
apply vanilla's strong-to-normal arrow duration ratio to the rebalanced normal
duration, so they remain proportionally shorter than normal while keeping their
higher amplifier.

Poison and other untouched potion types stay out of `BALANCE`, including their
strong variants.

More to be decided with the maintainer.

## Possible future work

- Widen version support. Ideas: try compiling with `--release 21` and test on
  a 1.21.11 server. Only worth it if the API differences are small. Servers
  older than about a year are not a priority.

## Conventions

- Keep the plugin dependency-free beyond the Paper API.
- Do not block the main thread; avoid unnecessary per-tick work.
- Keep code in a single package and prefer few small classes.
- Add or update the README when behavior changes.

## Workflow

- Work on feature branches; keep commits small and focused with descriptive
  messages.
- Build and, where possible, test on a local Paper server (via Docker) before
  declaring a change done. State plainly when something was not tested.
- Do not commit build output, local server directories (`run/`), or secrets.
- Do not add dependencies or change the license without asking. Test-only
  dependencies (JUnit, Paper API for tests) are kept out of the runtime jar.

## Testing

- `./build.sh` runs the JUnit tests in `src/test/java` as part of `build`.
  They cover the balance data, README synchronization and invariants; the
  easter egg is intentionally not tested.
- `./test.sh` runs the integration harness in `src/testHarness` against a real
  Paper Docker server. It builds a test-only jar (`-PtestBuild=true`) into
  `build/test-build/` and a harness plugin; the harness spawns arrows and
  asserts in-game results without a player joining. The test build enables
  `PlayerShots` to treat an entity tagged `arrowsplus:test-player` as a player;
  the normal jar has `BuildFlags.TEST_BUILD = false`, so this has no effect in
  production. The server version floats with the Paper property as usual.

## Layout

```
src/main/java/...        plugin source
src/main/resources/      plugin.yml
src/test/java/...        JUnit tests
src/testHarness/...      integration test harness plugin
Dockerfile, build.sh     containerized build
test.sh                  Docker Paper integration tests
```
