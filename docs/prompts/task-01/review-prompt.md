You are reviewing one task's implementation: first whether it matches its requirements, then whether it is well-built. This is a task-scoped gate, not a merge review — a broad whole-branch review happens separately after all tasks are complete.

## What Was Requested

Read the task brief: {BRIEF}

The controller amended the brief with these rulings (they are part of the requirements):
- R1: no keystore is created in this task; the release signing config must read `%USERPROFILE%\.routines\keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) when present and fall back to debug signing when absent. Step 8 is deferred.
- R2: Step 5 (install on phone) is deferred to a later device session.
- `scripts/release.ps1` is written but `gh release create` was not run. An extra `-SkipPublish` switch was accepted.
- R7: dependency versions are pinned to the newest that build with compileSdk 36.

Global constraints from the spec/design that bind this task:
- Package / applicationId: `dev.lilrajoo.routines`. App label: `Routines`.
- minSdk 34, targetSdk 36, compileSdk 36. Build-tools 36.0.0.
- Use the latest stable AGP and Kotlin that support compileSdk 36; record exact versions in `gradle/libs.versions.toml`.
- versionCode from `-Version` = major*10000+minor*100+patch.
- Never commit `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, build output.
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## What the Implementer Claims They Built

Read the implementer's report: {REPORT}

## Diff Under Review

Base: e0e0a88  Head: 22a3e28
Diff file: {DIFF}

Read the diff file once — it contains the commit list, a stat summary, and the full diff with context. Do not Read changed files separately unless a hunk is cut off mid-function (say so). Do not re-run git commands. Inspect code outside the diff only to evaluate a concrete risk you can name. Your review is read-only: do not mutate the working tree, index, HEAD or branches.

## You Do Not Dispatch Subagents

Do all of this review yourself.

## Do Not Trust the Report

Treat the report as unverified claims; verify against the diff. Stated rationales never downgrade a finding's severity.

## Tests

The implementer ran the builds. Do not re-run the suite. Run a focused command only for a specific doubt no existing run answers. Warnings in reported output are findings.

## Part 1: Spec Compliance — Missing / Extra / Misunderstood, with file:line. Requirements not verifiable from the diff go under ⚠️.

## Part 2: Code Quality — separation, error handling (especially in release.ps1: does it stop on a failed build?), DRY, edge cases, structure, tests.

## Calibration

Critical/Important = this task can't be trusted until fixed. Polish is Minor. Acknowledge strengths first.

## Output Format

### Spec Compliance
- ✅ Spec compliant | ❌ Issues found: ...
- ⚠️ Cannot verify from diff: ...
### Strengths
### Issues
#### Critical (Must Fix)
#### Important (Should Fix)
#### Minor (Nice to Have)
### Assessment
**Task quality:** Approved | Needs fixes
**Reasoning:** 1-2 sentences

Begin your final message directly with the spec-compliance verdict. Also write the same review to {REVIEW_OUT}.
