# MouseLab Android Recovery — Project Progress

Last updated: 2026-12-18 (Room database singleton accessor restored)

## Current position

The recovery work is on branch `fix/phase1-data-layer-recovery-2026-12-18` and is proposed through Draft PR #2. The `main` branch has not been modified by this recovery work. Do not merge the draft PR until the required implementation and verification gates are met.

## Phase roadmap

| Phase | Scope | Status | Exit criteria |
|---|---|---|---|
| P0 | Repository baseline, branch isolation, ignore rules, removal of generated cache | Completed | Changes isolated from main; no private credentials or real colony data committed |
| P1 | Restore domain models for colony and genotyping | Reconciliation required; contract audit documented | Models compile and all existing call sites/tests agree |
| P2 | Room entities, converters, DAOs, schema and migrations | In progress | Schema matches entities; migrations preserve records and relationships; migration tests pass |
| P3 | Complete domain/entity mapping and repository persistence | Not complete | Every supported field survives save-close-reopen; repository CRUD and backup/restore work |
| P4 | Connect ViewModel and UI business workflows to repositories | Not complete | Colony, cage, litter, sampling, and genotyping workflows use persisted data |
| P5 | Automated tests, Android build, and device verification | Not complete | CI and local/device verification pass with recorded evidence |
| P6 | Release readiness and PR review | Not started | Draft PR reviewed, data safety verified, no unresolved blocker; only then consider merge |

## Completed work recorded so far

- Maintenance branch corrected the root ignore rule for `data/` and removed accidentally tracked Gradle cache files.
- Recovery branch rebuilt initial colony and genotyping domain model files.
- Room schema/entities and initial version 2→3 / 3→4 migration code were added.
- Legacy mouse internal-ID allocation was changed to continue after the highest existing internal sequence rather than starting from a fixed high number.
- Commit `822ff49` adds conversion methods for tissue sampling, audit logs and primer loci, and preserves parsed actions in pending-confirmation records rather than silently restoring an empty action list.
- Commit `c9fa895` adds explicit JSON round-trip serialization for all `GeneAssayVersion` fields, PCR task calculation/recipe snapshots, and gel image dimensions, machine preset, lane layout, zoom, offsets, overlay visibility and notes.
- Commit `18ff184` adds `version` and `revisions` to the `PCRInterpretation` domain model and maps those fields to/from `PcrInterpretationEntity.revisionsJson`.
- Commit `1e56ee1` adds insert/upsert/delete DAO methods for genes, assay versions, batches, samples, PCR tasks, gel images, lane mappings and interpretations.
- Commit `28e7965` adds focused round-trip unit tests for assay versions, PCR task snapshots, gel viewer state and interpretation revision history.

- Commit `622cc9f` adds a thread-safe `MouseLabDatabase.getInstance(context)` accessor using the application context and synchronized lazy initialization, matching the construction path in `MainActivity`. This removes one concrete unresolved reference; it does not establish that the database schema, migrations, or full application compile successfully.

## Known blockers / incomplete work

- The assay/task/gel/interpretation round-trip tests have been added but have not yet been executed. Malformed JSON currently falls back to defaults; valid snapshots must be tested to ensure they never silently degrade.
- Genotyping DAO write methods now exist, but transaction boundaries, relationship constraints, and repository integration remain incomplete.
- The `ColonyRepository` / genotyping persistence support layer is still incomplete.
- Migration 2→3 requires validation against historical schema fixtures, especially JSON references and ID collisions.
- CI run `50316945517` completed with failure at `:app:kspDebugKotlin`; unit tests did not run. The next run, `50320209184`, progressed past KSP into `:app:compileDebugKotlin` but failed during the unit-test task because Kotlin compilation still reports broad unresolved UI/domain contracts, including the missing `ColonyRepository`, `OverviewSummaryHelper` result models, and other colony snapshot/UI properties. The debug APK step was skipped. The log shows broad source-contract mismatches across existing UI/ViewModel files, missing `ColonyRepository` / `MouseIncompleteHelper` / `MouseLabDatabase.getInstance`, plus direct Room/parser issues.\n- Follow-up fixes in `aab38d0` and `137d10c` add the missing `JSONObject` import, remove a query sort by a non-column (`rowCount` is inside payload JSON), add the parser's date-normalization helper, and support zero-padded number generation. These follow-up commits were included in run `50320209184`; that run reached Kotlin compilation but still failed for broader unresolved references. The helper restoration in `6d413f1` and its tests in `dff22b8` are newer; run `50321068230` was cancelled, so neither has a successful CI verification yet.\n- The largest blocker is not isolated to Room: the reconstructed domain models do not yet satisfy the current UI/ViewModel API contract. The project must be reconciled against all existing screens and view models before a successful build is realistic.\n- Commit `f02de73` adds `docs/DOMAIN_UI_CONTRACT.md`, recording the inspected genotyping screen/ViewModel dependencies, model families, confirmed CI blockers, and the safe reconciliation order.\n- Commit `6d413f1` adds `MouseIncompleteHelper.kt` with the incomplete-field keys and labels consumed by the incomplete-mice screen, alive-mouse summary counts, duplicate toe-ID detection, and the primary display label helper. This restores one concrete missing UI helper API. Commit `dff22b8` adds unit tests for missing-field detection, complete profiles, alive-only statistics, duplicate toe IDs, and display labels; these tests have not yet completed successfully in CI.

## Data safety rules

- Keep recovery work on the dedicated fix branch; do not push recovery changes directly to `main`.
- Never commit Firebase private configuration, signing keys, real mouse-colony databases, or experiment data.
- Do not claim a phase is complete based only on source files existing; require its exit criteria and recorded verification.


## 2026-12-18 — Overview summary recovery

- Added overview summary result models and calculations in `OverviewSummaryHelper.kt`: home todo counts, 18-day unweaned litter detection, distinct-mouse pending clip count, alive/breeding/unweaned/pending-genotype KPIs, zone rack/cage capacity summary, and anomaly grouping for duplicate toe IDs and dangling cage/litter references.
- Extended `ColonySnapshot` with the collections directly consumed by the overview screen: genotype tests, genotype confirmations, genotyping batches/samples, and cage-change sheets.
- Added `OverviewSummaryHelperTest.kt` with five focused tests for empty state, weaning threshold, pending-clip de-duplication, zone occupancy, and duplicate toe IDs.
- Commits: `68175bb` (snapshot source collections), `86e0851` (summary helper), `a7e209d` (tests).
- These changes have not yet been compiled or run in CI. In particular, repository-to-snapshot mapping is still missing, so the new collections are currently model/UI contract restoration rather than confirmed persisted data flow.


## 2026-12-18 — Overview anomaly normalization

- Corrected duplicate ear-tag detection to use the shared `toeKey()` normalization, so surrounding whitespace and letter case do not cause the same tag to evade duplicate detection.
- Added a regression test for mixed-case / whitespace variants.
- Commits: `9f84f58` (normalization fix), `5ee8457` (regression test).
- Verification status: source and test changes committed; no Android build or unit-test execution has been performed in this environment. This is a targeted correctness fix, not evidence that the overall module compiles.


## 2026-12-18 — Room repository groundwork

- Added Flow query accessors for the colony tables (mice, cages, litters, zones, racks, genotype tests, tissue samplings, cage-change sheets, audit logs, primer loci, and pending confirmations) so a repository can expose live snapshots without polling.
- Added Flow query accessors for genotyping genes, batches, samples, PCR tasks, gel images, lane mappings, and interpretations.
- Added `CageChangeSheetEntity` ↔ `CageChangeSheet` conversion.
- Added persisted batch code and creation timestamp fields to `GenotypingBatchEntity`; bumped Room schema from v4 to v5 and added `MIGRATION_4_5` with explicit default values for existing rows.
- Fixed an accidental duplicate `observeMice()` declaration during the DAO edit before proceeding.
- Commits: `3341af0`, `9642bf6`, `09d91c0`, `47ac0a0`.
- Not yet complete: `ColonyRepository` itself is still absent; the new flows are persistence primitives only. No Android compile, Room schema validation, migration test, or unit test has been run in this environment.


## 2026-12-19 — CI failure re-triage and repository integration gate

- Checked the latest branch head: `7cbe72f96bca8e5a8b5b0d5c286d34a7c4b24323`.
- Android CI run `50332601584` completed with failure in `:app:compileDebugKotlin`; unit tests did not execute and debug APK build was skipped. This is a confirmed failure, not a pending run.
- The compile diagnostics confirm that the blocker is broader than the missing `ColonyRepository`: existing screens also require model/UI contracts that are not present in the reconstructed domain layer. Examples include litter status/label/date helpers, mouse age/zone and incomplete-state accessors, settings/stats snapshot properties, and String-vs-enum compatibility at existing UI call sites.
- The data package currently contains the reconstructed model/helper/Room files, but no `ColonyRepository.kt`, `GenotypingPersistence.kt`, or `GenotypingRepositorySupport.kt`. The colony DAO also lacks several write/query operations needed by the ViewModel (for example batch updates, status transitions, relation-aware weaning, full backup/restore, and confirmation execution).
- Repository implementation is therefore gated on a systematic call-site contract reconciliation. Adding a partial repository now would merely move unresolved references around and risk inventing business behavior.
- The current Room schema/migration path also remains unverified: CI compilation fails before Room migration tests can run, and no dedicated migration fixture test was found in the current test tree.
- Next implementation order: (1) reconcile existing screen/model contracts against the actual UI source, (2) define repository method contracts from every ViewModel call site, (3) implement DAO support and repository transactions, (4) add migration fixtures and persistence tests, then rerun CI.
- No application source code was changed in this triage step. `main` remains untouched and PR #2 remains Draft.

## 2026-12-19 — Restore derived UI compatibility helpers

- Added `ColonyUiCompatibility.kt` with the date-age, date-today, normalized litter label/ID, numeric mouse serial, and natural identifier ordering helpers imported by existing Compose screens.
- Added a string-constant `LitterStatus` compatibility object matching the existing `Litter.status` string contract. This avoids changing persisted status representation before a deliberate schema/domain migration.
- Added `ColonyUiCompatibilityTest.kt` covering supported date normalization, litter ID normalization, natural sorting, and next serial selection.
- Commits: `620ab70` (helpers), `fe4f70d` (tests).
- These changes address a subset of the previously observed unresolved references only. They do not resolve the missing repository, missing snapshot settings/statistics, mouse/litter zone mapping, or String/enum mismatches elsewhere in the UI.
- No local Gradle execution was available in this connector-only step. CI has not yet been rerun for these commits; do not treat tests as passed.
- `main` remains untouched; PR #2 remains Draft.


## 2026-12-19 — CI re-triage and genotype worksheet parser recovery

- Both CI runs for head `a23ba904` completed with failure: push run `50339406592` and pull-request run `50339415351`. Both failed during Kotlin compilation in `:app:testDebugUnitTest`; the unit-test suite did not execute and the debug APK step was skipped.
- The latest diagnostics confirm the repository is still the primary compile blocker: `ColonyRepository` is absent, so MainActivity, MainViewModel, and litter/weaning screens cannot compile. The same compile pass also reports missing `GenotypeSheetParser`, missing `ColonySnapshot.settings/stats` and genotype collections, missing zone-derived mouse/litter accessors, and enum/String mismatches across existing screens.
- Added the missing genotype worksheet parse-result UI fields while retaining the existing `rows` and `errors` fields for repository-side import handling.
- Added `GenotypeSheetParser.kt` for the documented pasted worksheet shape: `*Gene` headers, genotype-labelled ID lists, inclusive numeric ranges, multiple gene blocks, and cull/review markers. Cull markers remain `待处置` in the preview; this parser does not directly mutate mouse status.
- Added `GenotypeSheetParserTest.kt` for range expansion/zero-padding, cull preview handling, multiple gene blocks, and malformed-line warnings.
- Commits: `e02028b` (parse result contract), `795e524` (parser), `aed615d` (parser tests).
- These parser tests have not yet run. No successful Kotlin compilation, unit-test run, Room migration test, or APK build is recorded.
- Next blocker remains the full UI/domain contract and the missing repository implementation. The repository must be built against the actual ViewModel and screen signatures, not represented by no-op methods.
- `main` remains untouched; PR #2 remains Draft.

## 2026-12-19 — Full Kotlin compile diagnostic inventory (CI runs 50340974104 / 50340985946)

- Both push and pull-request Android CI runs completed with failure in `:app:compileDebugKotlin`; unit tests did not execute and debug APK assembly was skipped.
- The compile log confirms the previous parser/model helper additions allowed the compiler to expose a much wider existing UI/domain contract gap. The failure is not limited to a missing repository.
- The missing `ColonyRepository` remains a hard blocker for `MainActivity`, `MainViewModel`, and litter/weaning screens. The ViewModel references a broad API surface including colony/pending-confirmation flows, seeding, mouse/cage/litter CRUD, weaning, genotype import and confirmation, PCR/genotyping persistence, cage-change sheets, backup/restore, and clearing colony data.
- Additional missing legacy support contracts surfaced in existing UI sources: `CageTreeNode`, `CageType`, `DataCenterExporter`, `ImportValidator`, `MouseOrigin`, `CageLayoutHelper`, `GenotypingSheetFormatter`, `PcrCalculationSummary`, `PcrMixLineSnapshot`, `ParentalInheritanceEngine`, PCR duration/program preview types, cage-change record/status constants, and other display helpers.
- Genotyping UI currently expects additional snapshot collections and richer domain fields: genes, assay versions, PCR tasks, gel images, interpretations, batch/sample metadata, interpretation history, and assay convenience properties. The reconstructed models currently cover only part of this surface.
- Colony UI expects `ColonySnapshot.settings/stats`, zone-derived mouse/litter properties, mouse incomplete-state helpers, and legacy string-compatible gender/status values. These must be reconciled without introducing duplicate persisted sources of truth.
- The diagnostic inventory is now grouped by source file in the CI log. Highest-error areas are the genotyping screens and dialogs, cage-change sheet screen, shared components, and MainViewModel. A repository-only patch would not make the app compile.
- No application source implementation was changed in this diagnostic pass. The next safe step is a source-contract inventory grouped by domain (colony, cage/layout, imports/export, genotyping, cage-change), then implement domain contracts and repository operations against the actual ViewModel and screen call sites. Avoid stubs/no-op persistence.
- Verification: CI failure confirmed for both events; tests not executed; APK build skipped. `main` remains unchanged and PR #2 remains Draft.


## 2026-12-19 — Latest CI run 50342902123 and implementation gate

- Rechecked the push workflow for head `882005f41dc645b720c086baa2327104fab3f929`. Run `50342902123` completed with failure; the failing step was `Run unit tests`, which invokes `:app:testDebugUnitTest` and reaches Kotlin compilation. The unit-test suite did not execute, and `Build debug APK` was skipped.
- The PR #2 head is still `882005f41dc645b720c086baa2327104fab3f929`; PR #2 remains open, Draft, based on `main`, and unmerged. The main branch was not modified.
- This run confirms the compile failure is still present after the diagnostic inventory commit. The first reported blocker remains the absent `ColonyRepository` imported by `MainActivity.kt` and `MainViewModel.kt`. Existing UI code also imports missing cage-tree/layout/export helpers and expects String-compatible gender/status handling that the reconstructed enum-based models do not currently provide.
- The shared cage-tree picker establishes a concrete contract: a three-level tree of zone → rack → cage; each node exposes `id`, `label`, `meta`, `children`, and optional `cageId`. The UI builds it from cages, mice, zones, and racks. This is a confirmed UI contract, but the placement resolver and legacy cage-type semantics still need to be inspected before implementing layout/export behavior.
- Do not create a no-op repository or silently convert enum-backed domain fields to arbitrary strings. The next code change should restore the smallest complete, behaviorally grounded compatibility module (tree node + cage tree construction and the associated display helpers) from the exact screen call sites, then add focused tests. In parallel, inventory every ViewModel method signature before implementing repository transactions.
- Verification: latest CI failure confirmed; unit tests not run; APK not built. No source behavior is claimed as fixed by this documentation update.


## 2026-12-19 — Derived cage-picker hierarchy implementation

- Added `CageTreeNode` and `DataCenterExporter.buildCageTree` in `CageTreeCompatibility.kt` to satisfy the concrete three-level picker contract found in `CommonComponents.kt`: zone → rack → cage.
- The hierarchy is derived from the current cages/zones/racks/mice passed by the UI; it does not introduce a duplicate persisted placement source. Rack grouping uses the existing `Cage.rackCode`, with blank values grouped as `未分配笼架`. Cage leaf metadata counts only mice whose domain status is `ALIVE`.
- Added `CageTreeCompatibilityTest.kt` for the hierarchy, rack labels, alive-mouse counts, unassigned rack handling, and empty configured zones.
- Commits: `e275de9` (implementation), `98d0d51` (tests).
- Verification: tests have been authored but have not yet been executed. The current CI run for the preceding head was in progress when checked; no successful build or test result is claimed. This implementation restores only the picker tree contract; the broader `DataCenterExporter.resolveCagePlacement`, `CageLayoutHelper`, cage type constants, and missing repository remain separate blockers.
- `main` remains untouched; PR #2 remains Draft.


## 2026-12-19 — Cage type and placement compatibility

- Added string-compatible `CageType` constants (`NORMAL`, `BREEDING`, `ISOLATION`, `QUARANTINE`, `OTHER`, `ALL`) to preserve the current UI's existing cage type representation.
- Added `CagePlacement` and `DataCenterExporter.resolveCagePlacement`. Resolution prioritizes an explicit `rackCode`; when absent, it recognizes numeric rack prefixes in labels such as `1A2`, recognizes plain coordinates such as `B4` without inventing a rack number, and leaves unknown identifiers unassigned.
- Extended `CageTreeCompatibilityTest` with explicit/legacy/unknown placement cases and cage type option checks.
- Commits: `b6b481b` (compatibility implementation), `c8ed920` (tests).
- Verification: tests are authored but not yet executed. The legacy physical room-layout catalog and its row/column capacity rules are still not reconstructed; this change deliberately does not invent room layouts.


## 2026-12-19 — Cage layout compatibility fallback

- Added `CageLayoutHelper` with the methods currently consumed by the cage board: `getRoomLayout`, `rackGroupLetters`, `buildRackGrid`, and `dominantStrain`.
- The repository contains no authoritative room-layout catalogue or slot-capacity configuration. Accordingly, unknown room layouts return no configured geometry and let the UI use occupied cage coordinates; no rack dimensions or physical positions are fabricated.
- `dominantStrain` is functional: it selects the most frequent nonblank strain, with deterministic alphabetical tie-breaking.
- Added tests for the no-layout fallback and dominant-strain selection.
- Commits: `567f1c6` (helper), `a88af50` (tests).
- Verification: tests are authored but have not yet been run. CI for the prior head was observed running; this new head still needs a workflow result.


## 2026-12-19 — Complete missing Room entity mappers

- Added explicit domain-to-entity factories for `GenotypeTestEntity`, `GeneEntity`, `GenotypingSampleEntity`, and `PcrLaneMappingEntity`.
- These were the remaining genotyping-related entities with a `toDomain()` path but no corresponding `fromDomain()` path, which blocked consistent repository writes and round-trip validation.
- Extended `GenotypingEntityRoundTripTest` with four focused round-trip cases covering genotype test metadata, gene configuration, selected sample gene IDs, and optional lane/sample confirmation state.
- Commits: `18b75b2` (mappers), `c5382f7` (tests).
- Verification: test cases are authored but have not been executed; CI result for this head is pending. No claim of a successful Android compile or test run is made.

## 2026-12-19 — Verify the ViewModel-to-DAO repository contract

- Read the complete `MainViewModel.kt` operation surface, `MainActivity.kt` repository construction, the current `ColonySnapshot` and domain models, and the Room DAO interfaces.
- Added `docs/COLONY_REPOSITORY_IMPLEMENTATION_CONTRACT.md` with the actual ViewModel-required operation groups, the current DAO capability gaps, and a safe implementation sequence.
- Confirmed that `ColonyDao` has only basic CRUD primitives and that `GenotypingDao` is still missing several collection reads and workflow transaction operations. The UI also expects settings such as `pinnedMouseIds` and `cageOrder`, while the current domain snapshot does not yet expose a settings object. This is why implementing a superficial repository now would conceal unresolved contracts.
- Commit: `0577325`.
- No application Kotlin code was changed in this step. No tests or Android build were run. The new document is an implementation checklist, not evidence that persistence workflows are functional.
- PR #2 remains open, Draft, and unmerged; `main` remains unchanged.

## 2026-12-19 — Restore the colony settings persistence contract

- Added the `ColonySettings` domain model using the fields already present in the Room singleton row: default zone/operator, ordered rack and cage preferences, pinned mouse IDs, and next mouse sequence.
- Extended `ColonySnapshot` with a defaulted `settings` property, preserving existing constructor call sites.
- Added loss-tolerant JSON list decoding and bidirectional `SystemSettingsEntity` ↔ `ColonySettings` mapping. Invalid legacy JSON becomes an empty preference list; invalid sequence values are clamped to 1 rather than silently creating an unusable sequence.
- Added `ColonyDao.observeSettings()` so the repository can observe the singleton settings row without polling.
- Added two round-trip/recovery tests in `GenotypingEntityRoundTripTest.kt`.
- Commits: `44bb3ab` (domain model), `4c7bdf9` (Room mapping and observation query), `edc4589` (tests).
- Verification: tests have been authored but not run. Android CI run `50480491566` was pending at the time of this update; no passing build/test result is claimed.
- This restores the settings data contract only. The repository, live snapshot composition, stats model, and write-through settings updater remain unimplemented. PR #2 remains Draft and unmerged; `main` remains unchanged.

## 2026-12-19 — Initial Room-backed repository slice

- Added `ColonyRepository.kt` with a real Room-backed `colonyFlow` assembled from colony and genotyping DAO observation flows. It maps mice, cages, litters, zones, racks, genotype tests, audit logs, cage-change sheets, genotyping batches/samples and settings into `ColonySnapshot`.
- Added the pending-confirmation observation flow, settings-row initialization (settings only; no sample colony records are fabricated), serialized settings updates, mouse save/update/batch-update/delete operations, and basic cage/litter/zone/rack/primer-locus DAO writes.
- The repository is intentionally a partial implementation. It does **not** yet implement the full `MainViewModel` contract, confirmation execution, litter-weaning transactions, cage movement semantics, genotype sampling/import, backup/restore, or the dedicated genotyping workflow object. These must not be treated as complete.
- No Android build or unit tests were run in this step. The file is committed to the recovery branch, but compile correctness remains unverified; the existing broad ViewModel/UI contract gaps remain.

## 2026-12-19 — Expand colony repository operations

- Extended `ColonyRepository` with mouse death/euthanasia status changes and restoration to alive, preserving existing notes and appending the supplied reason; added bulk DAO writes for these state changes.
- Added litter count adjustment with non-negative validation and consistent recomputation of the birth/death counts.
- Added facility operations for renaming a rack code (updating cages assigned to that rack), deleting a rack (clearing its rack assignment from cages), renaming a zone (updating cage/rack zone labels), assigning cages to a zone, moving a cage to a rack, and swapping/moving cage placement.
- Added bulk Room DAO methods for cage/rack updates and rack deletion.
- These methods are still not covered by automated tests and the repository currently lacks a database transaction boundary for multi-table relocation operations. Those operations need to be moved behind Room transactions before being considered safe for production use; behavior around rack swaps and zone deletion needs dedicated fixtures.
- Repository implementation remains incomplete: confirmation execution, AI action application, detailed weaning, genotype sampling/import, genotyping workflow persistence, cage-change sheets, backup/restore, and full data clearing are not yet implemented.
- No local Android build or unit tests were run. CI run `50481045217` was still in progress for the earlier repository slice; the new commits require their own CI run.

## 2026-12-19 — Transactional cage and zone placement

- Injected the existing `MouseLabDatabase` into `ColonyRepository` and updated `MainActivity` to construct the repository from that database instance.
- Wrapped multi-row cage/rack/zone placement changes in Room `withTransaction`: rename zone, delete zone, assign cages to a zone, move a cage to another rack, swap cage positions, rename rack, and delete rack.
- Corrected zone deletion so it no longer deletes the physical rack records. Cages and racks formerly in the deleted zone are reassigned to the configured default zone when that zone still exists, otherwise to another remaining zone; if no zone remains, their zone string is cleared while the records are retained.
- Added validation that cage moves target an existing rack in the selected zone, and that a slot swap uses two distinct existing cages and a real target rack.
- Commits: `66d0889` (transactional repository changes), `c48ccf9` (database injection in MainActivity).
- Verification: GitHub Actions run `50481278971` was still executing the unit-test step at the last status check; no test or APK build success is claimed. Recheck CI before treating this change as verified.
- Remaining risks: legacy migration fixtures and the complete weaning/genotyping repository workflows are still not implemented/verified. The new move validation must be exercised against existing cage/rack data, especially legacy placements without explicit rack rows.

## 2026-12-19 — CI failure triage and persistence mapping correction

- Rechecked CI run `50481278971`: the unit-test task failed at Kotlin compilation, so unit tests did not execute and the debug APK build was skipped.
- The first compiler-stopping defect was a persistence mapper referring to `GenotypingSample.geneIds`, while the actual domain property is `selectedGeneIds`. Corrected the mapper to serialize the actual domain field in commit `a187e16`.
- The same CI log confirms broader unresolved UI/domain contracts remain: derived `zone` fields on Mouse/Litter, enum-vs-string mismatches for gender/status, missing genotyping snapshot collections, and incomplete repository workflow methods including detailed weaning. These are not fixed by the one-line mapper correction.
- New CI run `50481627803` was queued for commit `a187e16`; its result is pending. No passing build is claimed.
