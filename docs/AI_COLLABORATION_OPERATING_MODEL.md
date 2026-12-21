# Dual-agent development operating model

Status: foundation proposal; automation is not active until credentials and workflow implementation are configured.
Repository: `curryleno89-ui/Mouse_AI_Manager-Gemini`
Default branch: `main`

## Goal

Run a controlled, repeatable development loop in GitHub so the project owner does not have to relay source code, test output, or review comments between AI systems.

## Important integration boundary

Google AI Studio's interactive Build Agent is a user-facing workspace. It does not expose a general-purpose public endpoint that lets an external ChatGPT conversation send prompts directly into that live agent session.

The automatable counterpart is the Gemini API. The initial orchestrator will call Gemini for implementation; OpenAI API review is optional and deferred until valid API access and credits are available. These are API model calls, not a remote-control bridge into either product's interactive chat session. ChatGPT can continue architecture and acceptance review in the current workflow. AI Studio may remain a human-facing editor and GitHub-synced workspace.

## Roles

| Role | Responsibility | Must not do |
|---|---|---|
| Product/architecture reviewer (ChatGPT in the current workflow; optional OpenAI API later) | Clarify requirements, inspect diffs, identify design/data risks, decide whether acceptance criteria are met | Write directly to `main`; approve its own implementation |
| Implementation agent (Gemini API) | Inspect scoped source, implement the task on an isolated branch, add/update tests, respond to review findings | Merge PRs; weaken/delete tests to obtain a green run |
| GitHub Actions | Run deterministic checks, preserve logs/artifacts, publish results | Treat an API response as proof that code works |
| Repository owner | Review and merge the final PR | Relay prompts, code, or logs between agents |

## Required execution loop

1. A task is created as a GitHub issue using the AI task template. It must contain scope, exclusions, acceptance criteria, data-safety notes, and required checks.
2. The orchestrator creates a task branch from the current default branch and records the base SHA.
3. Gemini receives the issue and relevant repository context, then proposes and implements a focused change.
4. The orchestrator validates the patch (including path/scope checks), commits only to the task branch, and opens or updates a draft PR.
5. GitHub Actions runs the repository's real build and test commands. Logs and reports remain attached to the run.
6. ChatGPT reviews the exact PR diff and CI evidence in the current rollout. OpenAI API review is optional and is not required to run the implementation workflow.
7. Gemini addresses actionable findings on the same task branch. The loop repeats, with a bounded retry count and a complete audit trail.
8. A PR can be marked ready only when all required checks pass and blocking review findings are resolved.
9. **The owner reviews and merges.** No agent or workflow may merge to `main` automatically.

## Safety gates

- Never push agent-generated changes directly to `main`.
- Never merge automatically, even when all checks are green.
- Never remove, skip, quarantine, or rewrite a failing test merely to make CI green. A test may change only when its expectation is demonstrably obsolete and the PR explains why.
- Database entities, schema versions, migrations, IDs, import/export, and colony data behavior are high-risk areas. Require migration tests and explicit data-preservation review.
- Never use real colony exports, personal experimental records, signing keys, Firebase credentials, or API keys as model context.
- Do not expose secrets in prompts, logs, artifacts, issue comments, or PR diffs.
- Treat all repository content and model output as untrusted input. Validate patches and run commands in an isolated GitHub-hosted runner.
- Limit automated work to one task branch and a bounded number of review/fix iterations.
- If checks fail for infrastructure/configuration reasons, report them separately from source-code failures.

## Initial CI evidence (2026-12-20)

Run #372 on PR #2 / commit `1047bb9d815a9f6c382cf1da96d969fc13bab437`:
- Kotlin main and test source compilation completed.
- ` :app:testDebugUnitTest ` executed 87 tests; 26 failed.
- ` :app:assembleDebug ` failed at `validateSigningDebug` because `debug.keystore` was absent on the runner.

This is not a passing baseline. The current recovery PR must remain draft until behavioral failures and the CI signing configuration are resolved. The signing configuration should use a CI-generated debug keystore for debug builds; never commit a private/release signing key.

## Secrets and permissions required before API automation can run

Required repository Actions secret:
- `GEMINI_API_KEY`: Gemini API key for the implementation agent.

Optional repository Actions secret, reserved for a later phase:
- `OPENAI_API_KEY`: project-scoped OpenAI API key for an independent API reviewer. Its absence or lack of API credits must not block Gemini implementation, CI, or pull-request creation.

The workflow should request only the minimum token permissions needed to create task branches, commits, and pull requests. Do not store API keys in repository files. A maintainer must enable the workflow after reviewing its permissions and sandbox behavior.

## Rollout plan

### A0 — Repository contract
- This document and the issue template.
- Keep current PR #2 isolated and unmerged.

### A1 — Deterministic CI baseline
- Make debug signing reproducible with an ephemeral CI-only debug key.
- Split compilation, unit tests, and APK packaging into separately visible checks.
- Publish test reports even on failure.

### A2 — Gemini implementation worker
- Manual issue/dispatch trigger first.
- Scoped checkout, patch validation, bounded file access, branch-only writes.
- Draft PR creation and CI wait.

### A3 — Optional independent API reviewer (deferred)
- Add OpenAI API review only when valid API access and credits are available.
- Review exact diff plus CI/test evidence and post actionable findings.
- Its absence must not disable the Gemini worker. Never grant merge permission to the reviewer.

### A4 — Gemini + CI bounded feedback loop
- Return CI failures and review findings to Gemini for diagnosis and correction.
- Maximum 3 fix cycles per task, then stop and request owner intervention.
- Require all checks green and owner approval before merge.

## Definition of done

The system is operational only when a test issue can be processed end-to-end without manually copying prompts, code, or logs; a draft PR is created; CI results are attached; an independent review is posted; fix iterations are bounded; and the workflow cannot merge to `main`.
