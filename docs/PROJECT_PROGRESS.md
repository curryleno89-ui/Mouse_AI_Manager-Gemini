# MouseLab Android Recovery — Project Progress

Last updated: 2026-12-18 (PCR interpretation history and DAO update)

## Current position

The recovery work is on branch `fix/phase1-data-layer-recovery-2026-12-18` and is proposed through Draft PR #2. The `main` branch has not been modified by this recovery work. Do not merge the draft PR until the required implementation and verification gates are met.

## Phase roadmap

| Phase | Scope | Status | Exit criteria |
|---|---|---|---|
| P0 | Repository baseline, branch isolation, ignore rules, removal of generated cache | Completed | Changes isolated from main; no private credentials or real colony data committed |
| P1 | Restore domain models for colony and genotyping | Initial implementation; verification pending | Models compile and all existing call sites/tests agree |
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
- Commit `c9fa895` adds explicit JSON round-trip serialization for all `GeneAssayVersion` fields, PCR task calculation/recipe snapshots, and gel image dimensions, machine preset, lane layout, zoom, offsets, overlay visibility and notes.\n- Commit `18ff184` adds `version` and `revisions` to the `PCRInterpretation` domain model and maps those fields to/from `PcrInterpretationEntity.revisionsJson`.\n- Commit `1e56ee1` adds insert/upsert/delete DAO methods for genes, assay versions, batches, samples, PCR tasks, gel images, lane mappings and interpretations.\n- Commit `28e7965` adds focused round-trip unit tests for assay versions, PCR task snapshots, gel viewer state and interpretation revision history.

## Known blockers / incomplete work

- The new assay/task/gel JSON round-trip implementation has not yet been compiled or exercised by round-trip tests; malformed JSON currently falls back to safe defaults, so tests must verify valid snapshots never silently degrade.
- `PcrInterpretationEntity` still lacks complete domain mapping and durable revision-history handling; the current `PCRInterpretation` domain model itself has no revision-history field, so that contract needs to be resolved before implementing conversion.
- `PcrInterpretationEntity` revision history needs explicit domain mapping and persistence.
- DAO coverage and the `ColonyRepository` / genotyping persistence support layer are incomplete.
- Migration 2→3 requires validation against real historical schema fixtures, especially JSON references and ID collisions.
- The project has not yet been confirmed to compile or pass the complete test suite. The Android CI run for commit `822ff49` was queued at the time of the previous update; no workflow run was returned for commit `c9fa895` when checked. Do not treat missing workflow data as a pass.

## Data safety rules

- Keep recovery work on the dedicated fix branch; do not push recovery changes directly to `main`.
- Never commit Firebase private configuration, signing keys, real mouse-colony databases, or experiment data.
- Do not claim a phase is complete based only on source files existing; require its exit criteria and recorded verification.
