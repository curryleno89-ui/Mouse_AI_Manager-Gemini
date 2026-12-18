# MouseLab repository status (authoritative)

Last reviewed: 2026-12-18
Repository: `curryleno89-ui/Mouse_AI_Manager-Gemini`
Default branch: `main`

## Source-of-truth rules

- This repository is the active Android application source for MouseLab.
- The implementation is Kotlin + Jetpack Compose + Room SQLite, not the separate web/TypeScript project.
- Do not import architecture, database paths, or migration assumptions from the separate `Mouse_AI_Manager` or `Mouse-AI-Management-System-2.0` repositories.
- For implementation work, inspect the current Kotlin source and Gradle configuration first. Treat audit reports and handoff documents as historical notes unless verified against code.
- The Figma Round 01 Design System and App Shell remain the global UI direction. Figma design refinement is paused; continue functional delivery without redesigning the whole application.

## Current development track

- Active workstream: Round 02-01 — rack, cage-position, and mouse-ID foundations.
- Continue from the existing implementation and the Round 02-01 audit notes. Do not restart with a whole-app redesign or a repository-wide rewrite.
- Preserve existing data and Room migration compatibility. Never alter destructive database behavior without a migration plan and explicit validation.
- Do not change the main branch directly for maintenance work; use a focused branch and pull request.

## Repository observations (2026-12-18)

- Android Gradle project with root `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`, and `app/build.gradle.kts`.
- Kotlin application sources are under `app/src/main/java/com/example`.
- Local unit tests are under `app/src/test/java/com/example`.
- Room database and migrations are implemented in the Kotlin source. Verify the current schema version from `RoomPersistence.kt` before editing migration documentation.
- `DATABASE_MIGRATION.md`, `AGENT_HANDOFF.md`, and audit reports contain detailed historical claims. Their test counts, schema labels, and completion statements must be re-verified before being repeated as current facts.
- GitHub Actions CI has been added to run `:app:testDebugUnitTest` and `:app:assembleDebug` on pushes and pull requests. A green run is required before merging.

## Safety and data

- Keep local databases, user data, credentials, signing material, and machine-specific configuration out of Git.
- `google-services.json`, local signing keystores, `local.properties`, and Gradle caches are ignored by Git.
- Never commit API keys, Firebase service credentials, private keys, real colony exports, or personal experimental records.
- Before any database/schema change, inspect existing migrations and add migration tests. Never delete or overwrite user colony data as a shortcut.

## UI implementation guardrails

- Reuse the Round 01 Design System, App Shell, responsive navigation, and established component patterns.
- Keep mobile, tablet, and desktop layouts coherent; preserve touch-friendly controls and full-screen workflows where already specified.
- Round 02-01 is a targeted functional implementation, not permission to replace the global visual language.
