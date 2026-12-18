# Phase 1 — Data-layer recovery baseline

Date: 2026-12-18
Branch: `fix/phase1-data-layer-recovery-2026-12-18`
Base: `maintenance/ci-and-gitignore-2026-12-18`

## Scope and safety

This is an evidence-based inventory only. No placeholder classes, fake repositories, schema guesses, or destructive database changes are introduced. The `main` branch is not modified.

## Confirmed repository state

The following paths were fetched successfully from the maintenance branch:

- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/ui/MainViewModel.kt`
- `app/src/main/java/com/example/ai/MouseAiParser.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingScreen.kt`
- `app/src/main/java/com/example/ui/screens/LitterAndWeaningScreens.kt`
- `app/src/test/java/com/example/DualIdSystemTest.kt`
- `app/src/test/java/com/example/GenotypingModuleTest.kt`
- `app/src/test/java/com/example/StartupTabletTest.kt`
- `app/build.gradle.kts`
- `gradle/libs.versions.toml`
- `AGENT_HANDOFF.md`
- `DATABASE_MIGRATION.md`

The following required implementation files returned GitHub Contents API 404 on the maintenance branch:

- `app/src/main/java/com/example/data/Models.kt`
- `app/src/main/java/com/example/data/SeedData.kt`
- `app/src/main/java/com/example/data/OverviewSummaryHelper.kt`
- `app/src/main/java/com/example/data/GenotypingModels.kt`
- `app/src/main/java/com/example/data/RoomPersistence.kt`
- `app/src/main/java/com/example/data/GenotypingPersistence.kt`
- `app/src/main/java/com/example/data/GenotypingRepositorySupport.kt`
- `app/src/main/java/com/example/data/ColonyRepository.kt`

## Architectural facts established from callers and tests

- The app entry point constructs `MouseLabDatabase.getInstance(applicationContext)`, then `ColonyRepository(db.colonyDao(), db.genotypingDao())`.
- `MainViewModel` depends on a broad repository API and both colony and genotyping domain types.
- UI screens import the missing `com.example.data` package.
- Robolectric tests instantiate Room and reference `MouseLabDatabase`, DAO APIs, and migration behavior.
- The handoff and migration documents specify a dual-ID mouse identity model, non-unique `toeId`, monotonic internal IDs, Room schema/migrations through v5, and a multi-stage genotyping workflow. These documents are specifications, not executable source.

## Phase 1 status

**Blocked pending recovery of authoritative source.** The audit performed in the AI Studio workspace reports that `Models.kt` exists there, but that file is not present on this GitHub branch. The uploaded project archive previously inspected also omitted the `data` package. Reconstructing the full data layer from documents alone would be unsafe, especially for Room migrations and existing user data.

## Required next input

Recover/export the current AI Studio files under `app/src/main/java/com/example/data/` (at minimum the existing `Models.kt`, and any other files that are present) and add them to this branch. Keep real `google-services.json`, signing keys, local database files, and real colony data out of Git.

Once the authoritative files are available, continue with:
1. reconcile model APIs against UI and tests;
2. implement/restore Room entities, DAOs, converters, database and migrations;
3. restore repository and genotyping workflow services;
4. run unit tests and assemble the debug APK;
5. fix compile/test failures until the phase acceptance criteria pass.

## Phase acceptance criteria

- No placeholder or empty implementations used to silence compiler errors.
- The dual-ID constraints and migration semantics are represented in executable code and tested.
- Existing Room migration tests compile and pass.
- `:app:testDebugUnitTest` passes.
- `:app:assembleDebug` succeeds.
- No changes to `main` and no real lab data or secrets committed.
