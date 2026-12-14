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
- Modify effects on hit. Preferred approach: record the hit in
  `ProjectileHitEvent`, then in `EntityPotionEffectEvent` (cause `ARROW`)
  cancel the vanilla effect and apply ours with an exact final duration. This
  avoids depending on vanilla's 1/8 arrow duration scaling. Verify against the
  real API and fall back to rewriting the arrow's effect if awkward.
- Use only stable, commonly used events and API. Avoid anything deprecated or
  marked experimental.
- Look up potion effects/types via the registry or API constants where
  possible so new or renamed types do not force code changes.
- Pin the Paper API version and `api-version` in a single place in the build.

## Balance changes

The current numbers and effects are in the README "Balance" section, and the
constants in `ArrowsPlus.java` are the source of truth. Do not repeat the
numbers here; update the README and the code together.

Principle: a rebalance must never erase the benefit of brewing the extended
(long) or strong variant of a potion. Keep the long variant at least as much
better than the normal one as in vanilla (vanilla Water Breathing is 3:00 vs
8:00, about 2.7x). The current long times keep a 120:44 long-to-normal ratio.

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
- Do not add dependencies or change the license without asking.

## Layout (planned)

```
src/main/java/...        plugin source
src/main/resources/      plugin.yml
Dockerfile, build.sh     containerized build
```
