# Task 3 report: Storage

## Implemented
- R8: `val id: String` on Trigger/Condition/Action; RuleEngineTest fakes updated.
- R4: kotlinx.serialization plugin (version = kotlin) + `kotlinx-serialization-json` 1.10.0 in catalog, applied in :app.
- `data/Entities.kt` (RuleEntity, PlaceEntity, AreaEntity w/ FK cascade, DrinkEntity, LogEntity, `toRule`, `ruleToEntity`), `data/Daos.kt`, `data/AppDatabase.kt` (v1, exportSchema, `app/schemas/.../1.json` via ksp `room.schemaLocation`), `data/Settings.kt` (R5 JSON for insidePlaceAreas and quickAmountsMl; minutes-of-day windows as LocalTime; string-set place ids), `AppContainer.kt` (routines.db, DAOs, Settings, empty registry, engine skipping+logging (Log.w) unbuildable rules, log -> LogEntity), `RoutinesApp.container`.
- Tests: `data/RuleMapperTest.kt` (round trip; unknown id throws IllegalArgumentException).

## TDD
- RED: `gradlew testDebugUnitTest --tests "*RuleMapperTest*"` -> compile failure "Unresolved reference 'RuleEntity'" / 'toRule' (commit 8082d8f).
- GREEN: same command -> BUILD SUCCESSFUL.
- Full: `gradlew testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, no warnings/errors (an initial Room schema-dir warning was fixed by using `room.schemaLocation`).

## Notes
- Only the "id" check applies to the trigger config; the mapper casts registry results to Trigger/Condition/Action (ClassCastException if a factory returns the wrong type; not IllegalArgumentException, so the container's catch-all Exception skip still handles it).
- Settings flows have no JVM tests (DataStore is not in scope of the brief's test).
- Pending device checks: none.

## Fix round 1
- Settings decoding moved to pure internal functions (`decodeQuickAmounts`, `decodeInsideAreas`, `decodePlaceIds`, `minutesToTime(Int?, default)`): corrupt JSON -> default (runCatching), bad place ids dropped (toLongOrNull), out-of-range minutes -> default time. Public Settings API unchanged.
- `AppContainer`: DataStore gets `ReplaceFileCorruptionHandler { emptyPreferences() }`.
- RED: `testDebugUnitTest --tests "*SettingsDecodeTest*"` -> "Unresolved reference 'decodeQuickAmounts'" etc. (commit "Add failing SettingsDecodeTest").
- GREEN: `testDebugUnitTest assembleDebug` -> BUILD SUCCESSFUL, 20 tests (2 mapper, 4 decode, 14 engine), 0 failures.
