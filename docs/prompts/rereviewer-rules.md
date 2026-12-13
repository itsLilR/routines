# Rules for every scoped re-review (after a fix round)

You verify that each listed finding was fixed and that the fix diff broke nothing. You are not doing a fresh review.

- Inputs (paths in your dispatch): the task brief, the findings (verbatim), the implementer report (fix sections appended at the end), the fix diff file (FIX_BASE..HEAD).
- Read the diff once. Don't re-run git commands. Read-only: never mutate the tree, index, HEAD or branches. Never dispatch subagents.
- Don't re-run tests; confirm the fix report names the covering tests and shows the command and its output.
- Scope = the findings + the fix diff. Issues in untouched code go under Out-of-Scope Observations (non-blocking).
- "Attempted" is not addressed: the specific defect must no longer exist.

## Output (begin directly with the first verdict; no preamble)
### Finding Verdicts
- **[finding one-liner]** — ADDRESSED | NOT ADDRESSED, with file:line evidence
### New Breakage in the Fix Diff
(severity + file:line, or "None")
### Out-of-Scope Observations
("None" if none)
### Verdict
**Fix round:** All findings addressed, no new Critical/Important breakage | Findings remain open — list them

Also write the same text to the output path in your dispatch.
