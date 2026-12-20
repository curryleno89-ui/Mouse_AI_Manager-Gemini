# Domain ↔ UI Contract Audit

Last updated: 2026-12-18

## Purpose

This document records the contract audit between the existing Android UI/ViewModel and the reconstructed domain layer. It is an audit artifact, not a claim that the listed APIs already compile or that persistence is complete.

## Source files inspected

- `app/src/main/java/com/example/data/GenotypingModels.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingGelWorkbenchTab.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingClippingAndPcrTabs.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingLibraryAndBatchTabs.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingConfirmationAndHistoryTabs.kt`
- `app/src/main/java/com/example/ui/screens/GenotypingGeneEditorDialog.kt`
- `app/src/main/java/com/example/ui/MainViewModel.kt`

## Existing genotyping UI contract

| Area | Domain objects consumed | Required behavior |
|---|---|---|
| Gene library/editor | `Gene`, `GeneAssayVersion`, `PrimerSpec`, `GeneBandSpec`, `GenotypeComboRule`, `PcrRecipeIngredient`, `PcrProgramStage`, `PcrTempStep` | Edit gene identity and assay type; versioned primer/band/rule/recipe/program configuration; primary and control systems remain distinct |
| Batch/sample management | `GenotypingBatch`, `GenotypingSample`, `BreedingGenotypeInference`, `Mouse`, `ColonySnapshot` | Select mice and genes; preserve inference state and mouse identity snapshots; append/remove samples without renumbering existing samples |
| Clipping and PCR setup | `GenotypingSample`, `PCRTask`, `PcrMixCalculation`, `PcrRecipeSnapshot`, `PcrRecipeLine`, `MixOverrideInput` | Track clipping state; create/recalculate task; preserve recipe snapshots and per-component overrides |
| Gel workbench | `PCRGelImage`, `PCRLaneMapping`, `PCRInterpretation`, `InterpretationEntryInput` | Persist image dimensions and viewer transform; map lanes to samples/controls; distinguish confirmed mappings; save manual interpretations and revision history |
| Confirmation/history | `GenotypeConfirmation`, `BatchConfirmationResult`, `GenotypeConflictWarning` | Preview before changing mouse records; surface conflicts; require explicit conflict acceptance; preserve interpretation history |

## Current model coverage

The current `GenotypingModels.kt` defines the core object families above, including versioned assay definitions, PCR task snapshots, gel viewer state, lane mapping confirmation, and interpretation revision history.

This is only structural coverage. It does not prove that:
- every constructor and property referenced by each screen is present;
- enum/string wire values match every UI branch and persisted legacy value;
- all calculations match the lab's actual PCR/gel workflow;
- all model values round-trip through Room without loss;
- the repository operations invoked by `MainViewModel` exist.

## Confirmed integration blockers from the latest available CI evidence

The previously inspected workflow run `50316945517` failed during `:app:kspDebugKotlin`, before unit tests ran. Its diagnostics identified missing integration APIs including:

- `ColonyRepository`
- `MouseIncompleteHelper`
- `MouseLabDatabase.getInstance()`
- colony snapshot collections/fields consumed by screens
- numerous mismatches between reconstructed model declarations and existing UI/ViewModel call sites

Two narrow fixes were subsequently committed for Room query ordering and parser helpers, but no newer workflow result has yet established that the branch builds.

## Required reconciliation order

1. Restore the exact domain/UI constructor and property contracts from existing call sites; do not add speculative fields.
2. Restore the missing helper and database factory APIs with behavior grounded in their consumers.
3. Implement repository interfaces against the complete `MainViewModel` call surface and DAO capabilities.
4. Add focused tests for model compatibility, repository operations, and save/reopen behavior.
5. Re-run KSP, unit tests, and Android build; only then advance phase status.

## Safety and semantics

- Do not silently convert unknown assay/genotype states into a valid result.
- Do not let gel-image interpretation update a mouse genotype before the explicit batch-confirmation workflow.
- Preserve stable sample numbers when samples are removed or appended.
- Keep primary PCR and target-plus-control systems separate where the assay definition requires separate reaction systems.
- Never use real colony or experiment records as test fixtures in the public repository.
