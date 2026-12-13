# Rules for every implementer (shared by all task dispatches)

## Environment
- Windows 11; PowerShell or Git Bash. Repository root is your working directory.
- Gradle: `.\gradlew.bat ...` with `JAVA_HOME=C:\Program Files\Android\Android Studio\jbr`. `local.properties` already points at the Android SDK.
- Focused tests: `.\gradlew.bat testDebugUnitTest --tests "*ClassName*"`. Full suite once before your last commit: `.\gradlew.bat testDebugUnitTest assembleDebug`.

## Git
- You are already on this task's branch. Do not switch branches, do not touch `main`, do not open or merge pull requests (the controller does).
- Follow the brief's steps; commit at each "Commit" step and also after the failing-test step, so the history shows red → green.
- Push after every commit: `git push -u origin <current-branch>`.
- Stage by explicit path. Never `git add -A` / `git add .`. Never stage `docs/prompts/`, `.superpowers/`, `local.properties`, build output, keys.
- Commit messages: short imperative subject, blank line, then `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Device checks
- The phone is not available during tasks (ruling R2). Skip any step that installs on or inspects the phone; list each one in your report under "Pending device checks" with the exact command/expectation from the brief.

## Scope
- Implement exactly the brief plus the controller notes in your dispatch. No extra features. Follow the plan's file structure; match names and signatures in the brief's Interfaces block exactly — later tasks rely on them.
- If something is unclear or the brief contradicts itself, ask (NEEDS_CONTEXT) rather than guess.

## Source files
- Keep source files ASCII. Write non-ASCII text with escapes (e.g. `"—"` for an em dash, `"·"` for a middle dot) or in `res/values/strings.xml`. (Added after Task 9: a Windows-1252 byte slipped into a Kotlin file and would have rendered as "�".)
- Don't change git's line-ending settings; `core.autocrlf` is the system default.

## You do not dispatch subagents
Do all work yourself. Never spawn helpers or reviewers; the controller dispatches a fresh reviewer after you report.

## Self-review before reporting
Completeness, clear names, YAGNI, tests that verify real behaviour (not mocks of the thing under test), pristine build/test output (report any warnings).

## Report
Write the full report to the report path in your dispatch:
- what you implemented; files changed
- TDD evidence: RED (command + relevant failing output + why expected) and GREEN (command + passing output)
- full-suite result
- self-review findings, concerns, pending device checks

Then reply with ONLY (under 15 lines): Status (DONE | DONE_WITH_CONCERNS | BLOCKED | NEEDS_CONTEXT), commits (short SHA + subject), one-line test summary, concerns, report path.

## After review findings
If resumed with findings: fix them, re-run the covering tests, append a "Fix round N" section (changes, commands, output) to the same report file, commit, push, reply with the same short contract.
