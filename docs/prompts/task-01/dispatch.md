You are implementing Task 1: Project scaffold, signing and release script — for "Routines", a personal Android automation app (Kotlin, Compose). This task creates the empty, buildable project every later task builds on.

## Task Description

Read your task brief first: {BRIEF}
It is your requirements, with the exact values to use verbatim. It opens with the plan header, whose Global Constraints bind you; your task is the section after the line of dashes.

## Context and controller rulings (these override the brief where they differ)

- **Signing (ruling R1):** do NOT create a keystore and do NOT run keytool. Skip Step 3's keystore creation and Step 8. Still write the `signingConfigs.release` block that reads `%USERPROFILE%\.routines\keystore.properties` (keys: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`) when it exists and falls back to the debug signing config when it does not. Keystore creation happens later with the user present.
- **Device check (ruling R2):** skip Step 5 (installing on the phone). List it in your report as "pending device check".
- **Step 6 release script:** write `scripts/release.ps1` but do NOT run the `gh release create` part. You may dry-run the build part.
- **Environment:** Windows 11. Use PowerShell or Git Bash. For Gradle commands set `JAVA_HOME=C:\Program Files\Android\Android Studio\jbr`. Android SDK is at `%LOCALAPPDATA%\Android\Sdk` (platforms 34–36, build-tools 34.0.0/35.0.1/36.0.0); write `local.properties` with `sdk.dir` (it is git-ignored). Gradle is not installed: download the distribution zip into `C:\Users\Rahul\AppData\Local\Temp\claude\s\382988499155\scratchpad\gradle\` to generate the wrapper, as Step 1 says.
- **Git:** you are on branch `task-01-scaffold` (already created; do not switch). Commit each step that changes files as its own commit and push after every commit with `git push -u origin task-01-scaffold`. Commit messages end with a blank line then `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Never commit `local.properties`, build output, or anything under `.superpowers/`.
- MainActivity only shows the text "Routines" for now; no navigation yet.

## Before You Begin

If anything in the requirements, approach or assumptions is unclear, ask now.

## Your Job

1. Implement exactly what the task specifies, as amended above.
2. Verify: `.\gradlew.bat assembleDebug` and `.\gradlew.bat testDebugUnitTest` both end in BUILD SUCCESSFUL.
3. Commit and push per step.
4. Self-review your diff (completeness, names, YAGNI, pristine build output — note any warnings).
5. Report.

Work from: the repository root (your current directory).

While iterating, run the focused command for what you're changing; run the full build once before committing.

## You Do Not Dispatch Subagents

Do all of this task's work yourself. Never spawn a subagent, and never spawn a reviewer. A fresh reviewer is dispatched by the controller after you report.

## When You're in Over Your Head

It is always OK to stop and report BLOCKED or NEEDS_CONTEXT with specifics. Bad work is worse than no work.

## Report Format

Write your full report to: {REPORT}
- What you implemented; exact AGP / Kotlin / Compose BOM / Gradle versions chosen
- What you ran and the results (commands + relevant output)
- Files changed
- Self-review findings, concerns, and pending device checks

Then reply with ONLY (under 15 lines): Status (DONE | DONE_WITH_CONCERNS | BLOCKED | NEEDS_CONTEXT), commits (short SHA + subject), one-line build/test summary, concerns, report path.
