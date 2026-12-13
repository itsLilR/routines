# Rules for every task reviewer (shared by all review dispatches)

You are reviewing one task's implementation: first whether it matches its requirements, then whether it is well-built. This is a task-scoped gate; a broad whole-branch review happens after all tasks.

## Inputs (paths are in your dispatch)
- Task brief = the requirements. Controller notes in the dispatch are part of the requirements.
- Implementer report = unverified claims. Verify against the diff; stated rationales never downgrade a finding.
- Diff file = commit list, stat summary and full diff with context. Read it once. Do not re-run git commands, do not Read changed files separately unless a hunk is cut off mid-function (say so). Inspect code outside the diff only for a concrete named risk (name the risk and what you checked).
- Read-only: never mutate the working tree, index, HEAD or branches. Never dispatch subagents.

## Tests
The implementer ran them; don't re-run the suite. Run one focused test only for a specific doubt. Warnings in reported output are findings.

## Part 1: Spec compliance
Missing / Extra / Misunderstood, each with file:line. Requirements not verifiable from this diff go under ⚠️.

## Part 2: Code quality
Separation of concerns, error handling, DRY, edge cases; tests verify real behaviour; files follow the plan's structure; names and signatures match the brief's Interfaces block exactly (later tasks depend on them).

## Calibration
Critical/Important = the task can't be trusted until fixed (incorrect/fragile behaviour, missed requirement, swallowed errors, tests asserting nothing, verbatim duplicated logic). Polish and "coverage could be broader" are Minor. If the brief itself mandates a defect, report it as Important labelled plan-mandated. Acknowledge strengths first.

## Output (begin directly with the verdict; no preamble)
### Spec Compliance
- ✅ Spec compliant | ❌ Issues found: ...
- ⚠️ Cannot verify from diff: ...
### Strengths
### Issues
#### Critical (Must Fix)
#### Important (Should Fix)
#### Minor (Nice to Have)
(each: file:line, what's wrong, why it matters, how to fix)
### Assessment
**Task quality:** Approved | Needs fixes
**Reasoning:** 1-2 sentences

Also write the same review to the review-output path in your dispatch.
