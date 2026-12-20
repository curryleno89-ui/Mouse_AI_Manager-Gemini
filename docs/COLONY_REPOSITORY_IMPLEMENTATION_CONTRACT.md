# Colony repository implementation contract

Reviewed against `MainViewModel.kt`, `MainActivity.kt`, `Models.kt`, and `RoomPersistence.kt` on 2026-12-19.

This document is an implementation checklist, not a claim that the repository exists or that these workflows work.

## Construction and observable state

The application constructs the repository as:

```kotlin
ColonyRepository(db.colonyDao(), db.genotypingDao())
```

The ViewModel requires:
- `colonyFlow`: Flow of `ColonySnapshot`
- `pendingConfirmationFlow`: Flow of nullable `PendingConfirmation`
- `ensureSeeded()`
- `getMiceSnapshot()`
- `getLitterStartInfo()`

The snapshot model currently contains mice, cages, litters, zones, racks, audit logs, genotype tests, genotype confirmations, genotyping batches/samples, and cage-change sheets. Settings/statistics and gene/assay/task/gel/interpretation collections are not represented in the current `ColonySnapshot`; reconcile UI consumers before expanding it.

## Colony operations required by MainViewModel

### Mouse records
- `saveMouse(mouse, isNew)`
- `updateMouseFields(mouseId, toeId, gender, strain, genotype, cageId, birthDate, litterId, status, notes)`
- `batchUpdateMice(mouseIds, targetCage, gender, genotype, litterId, status)`
- `markMiceDead(mouseIds, status, reason)`
- `restoreMiceAlive(mouseIds, targetCage)`
- `deleteMicePermanently(mouseIds)`

### Settings and facility
- `updateSettings { current -> updated }`; observed properties include `pinnedMouseIds` and `cageOrder`
- `upsertCage`, `deleteCage`
- `upsertRack(rack, previousCode)`, `deleteRack`
- `moveCageToRack`, `swapOrMoveCage`
- `upsertZone(zone, previousName)`, `deleteZone`, `assignCagesToZone`

### Litters
- `upsertLitter`, `adjustLitterCounts`, `deleteLitter`
- `weanLitterDetailed(litter, pups)`; its nested `PupWeanSpec` type must be defined from actual UI call sites
- `getLitterStartInfo`

### Genotype sampling and import
- `registerGenotypeSampling`
- `updateGenotypeTestResult`
- `resolveGenotypeConflictAcceptNew`
- `applyGenotypeSheetImport` returning updated/cull counts and ambiguous/unmatched toe IDs
- `upsertPrimerLocus`, `deletePrimerLocus`

### Confirmation, cage-change and data lifecycle
- pending confirmation save/update/reject and `executeConfirmation`
- cage-change sheet create/save/confirm/delete
- `batchImportMice`
- full backup export/restore
- `clearAllColonyData(resetToSeed)`

## Genotyping sub-repository API

The ViewModel expects nullable `repository.genotyping` and invokes:
- gene + assay version save/activate/delete
- batch-code allocation; create/add/remove samples; update selected genes
- sample clip-status updates
- PCR task create/recalculate/override
- gel image add/update viewer state/delete
- lane mapping save
- interpretation save and confirmation preview/commit

These operations need real reads/writes and transaction boundaries in `GenotypingDao`, not placeholder return values.

## Existing persistence primitives and gaps

`ColonyDao` currently exposes observable queries and basic single-record reads/writes for mice, cages, litters, zones, racks, settings, pending confirmations, audit logs, genotype tests, tissue samplings, primer loci and cage-change sheets. It does not yet expose the complete transactional operations listed above.

`GenotypingDao` exposes observable reads for genes, batches, samples, tasks, gels, lane mappings and interpretations, plus a partial set of CRUD methods. It does not yet provide all collection reads, replacement/cleanup operations or workflow transactions required by the ViewModel.

## Safe implementation order

1. Reconcile every UI consumer of snapshot/settings and all method parameter types.
2. Add settings domain model + lossless entity conversion, backed by the existing `system_settings` row.
3. Implement and test a real read-only combined snapshot Flow.
4. Implement mouse CRUD and batch/status operations with Room transactions and audit records.
5. Add facility/litter workflows, including atomic weaning and cage relocation.
6. Implement pending-confirmation execution and backup/restore with validation and transaction safety.
7. Implement the genotyping sub-repository and its batch/task/gel/interpretation transactions.
8. Add historical Room migration fixtures and run unit tests/build before changing PR status.

## Non-negotiable safeguards

- Do not claim a workflow is complete because its method compiles.
- Do not add no-op methods or silently return empty/default results to satisfy the compiler.
- Preserve internal mouse IDs and relationships; never rewrite real colony data as part of migration testing.
- Keep the Draft PR unmerged until tests, migration validation and application build pass.
