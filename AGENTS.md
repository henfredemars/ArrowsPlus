# AGENTS.md

Guidance for AI coding agents working on ArrowsPlus.

## Project overview

ArrowsPlus is a small PaperMC plugin that rebalances the effects of tipped
arrows. It is intentionally tiny: prefer simple, readable code over
abstraction. The project is mostly or entirely AI-written, so humans rely on
this file, the README, and clear commit history to stay oriented.

## Tech stack

- Language: Java
- Platform: Paper API (use the Paper API, not raw NMS/internals, where possible)
- Build tool: Gradle (to be set up; update this section when it is)
- Target Paper/Minecraft version: TBD. Record it here once chosen.

## Conventions

- Keep the plugin dependency-free beyond the Paper API.
- All balance values (durations, amplifiers, multipliers) must be configurable
  via `config.yml` with sane defaults; do not hardcode magic numbers.
- Do not block the main thread; avoid unnecessary per-tick work.
- Keep code in a single package, `dev.arrowsplus` (adjust if the group changes),
  and prefer few small classes.
- Add or update the README when behavior or configuration changes.

## Workflow

- Work on feature branches; keep commits small and focused with descriptive
  messages.
- Build and, where possible, test on a local Paper server before declaring a
  change done. State plainly when something was not tested.
- Do not commit build output, local server directories (`run/`), or secrets.
- Do not add dependencies or change the license without asking.

## Layout (planned)

```
src/main/java/...        plugin source
src/main/resources/      plugin.yml (or paper-plugin.yml), config.yml
```
