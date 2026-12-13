# AGENTS.md

Guidance for AI coding agents working on ArrowsPlus.

## Project overview

ArrowsPlus is a small PaperMC plugin that rebalances the effects of tipped
arrows. It is intentionally tiny: prefer simple, readable code over
abstraction. The project is mostly or entirely AI-written, so humans rely on
this file, the README, and clear commit history to stay oriented.

## Tech stack

- Language: Java 25 (to be verified against Paper's actual requirement)
- Platform: Paper API only. No NMS/internals, no paper-plugin.yml, no
  bootstrappers. Use a plain `plugin.yml`.
- Build tool: Gradle (Kotlin DSL, wrapper committed). No paperweight.
- Builds run inside Docker (`eclipse-temurin:25-jdk`). No local JDK or IDE
  should be required. Provide a `build.sh` that runs the build in a container
  with a named volume for the Gradle cache and the host user's UID.
- Target: latest Paper 26.x first (26.4 at time of writing).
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

| Arrow | Change |
|-------|--------|
| Water Breathing | Effect lasts 1 minute (vanilla is far too short to be useful). Whether this applies to the long variant is TBD. |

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
- The maintainer's identity is private: use only the GitHub username
  `henfredemars` and the GitHub noreply address in commits and files.

## Layout (planned)

```
src/main/java/...        plugin source
src/main/resources/      plugin.yml
Dockerfile, build.sh     containerized build
```
