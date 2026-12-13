# Task 6 report: Water scheduling algorithm

## Implemented
- `water/WaterScheduler.kt`: `WaterScheduler.nextReminder(now, lastEvent, windowStart, windowEnd, minGap = 25 min, random)` per brief and controller clarifications (hour blocks, second granularity, 48-block bound, next-day jump to windowStart, IAE when windowStart >= windowEnd).
- `water/WaterSchedulerTest.kt`: 8 tests (7 from brief, each looped over 200 seeds, plus `windowStart after windowEnd throws`; the never-before-now test runs 1000 random cases and also checks whole seconds and in-window).

## TDD
- RED: stub `TODO()`; `./gradlew.bat testDebugUnitTest --tests "*WaterSchedulerTest*"` -> all tests FAILED with `kotlin.NotImplementedError` (expected: no implementation). Committed.
- GREEN: same test class: tests=8 failures=0.
- Full suite: `./gradlew.bat testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL.

## Notes
- Only warning: git LF->CRLF notice.
- Commit trailer follows implementer-rules (Claude Opus 5.5); a harness reminder asked for Sonnet 5.5, so the trailer may need controller attention.
- DST not specially handled (per instructions); result never before now.
- Pending device checks: none.
