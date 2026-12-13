### Finding Verdicts
- **[Error fallback contains raw byte 0x97 (renders "�"); must be the `—` escape]** — ADDRESSED. `app/src/main/java/dev/lilrajoo/routines/widget/WaterWidget.kt:87-88` now reads `"—"` for both `progress` and `total` in the `data.failed` branch. Byte scan of every `app/src/**/*.kt` file (`LC_ALL=C grep -c $'[\x80-\xff]'`) returned no matches, and `WaterWidget.kt` has no byte above 127 anywhere.
- **[WidgetRefreshReceiver re-arms midnight after updateAll in the same try]** — ADDRESSED. `widget/WidgetMidnightRefresh.kt:44-51` now calls `scheduleNextMidnight(appContext)` first, in its own try/catch (CancellationException rethrown, other exceptions logged). `:52-58` runs `WaterWidget().updateAll(appContext)` second, in its own try/catch. `pending.finish()` stays in `finally` (`:59-61`), so a failed or cancelled update no longer prevents re-arming.
- **[LARGE shows at most the first 4 quick amounts, sorted ascending (R21)]** — ADDRESSED. `widget/WaterWidget.kt:146` is `data.quickAmounts.sorted().take(4).ifEmpty { listOf(DEFAULT_AMOUNT) }`. The cap and sort are in code. The dp budget is documented in the report (see the note under New Breakage).

### New Breakage in the Fix Diff
- Minor, `widget/WaterWidget.kt:146`: the report's own LARGE budget does not show that 4 buttons fit. It estimates about 48dp per `+NNN` button, so 4 buttons plus 4 spacers come to about 204dp against the 166dp right column (250dp widget, 56dp bottle, 12dp gap, 8dp padding). That means the 4th button probably clips at 250dp, while 3 buttons (about 156dp) fit. This is a layout estimate, not a regression from the diff. It is not verified on a device; the report already lists the device check under Pending device checks. Non-blocking.
- No other breakage found. The diff touches only the error-string literals, the LARGE list, and the receiver's ordering of two try blocks.

### Out-of-Scope Observations
- Test evidence for this round is thin. The fix report names only the build command (`./gradlew.bat testDebugUnitTest assembleDebug`, reported as BUILD SUCCESSFUL, no warnings) and no test covering the receiver ordering or the LARGE cap. The byte check output (`[]` per file) is shown in the report and was confirmed by an independent scan. Per the rules I did not re-run tests. Non-blocking, and the findings are code-level and verified by reading.

### Verdict
**Fix round:** All findings addressed, no new Critical/Important breakage
