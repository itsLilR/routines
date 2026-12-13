### Finding Verdicts
- **Settings.kt:35-37, 54-57: corrupt quickAmountsMl / insidePlaceAreas JSON throws; waterPlaceIds throws on non-numeric ids** — ADDRESSED. quickAmountsMl now calls `decodeQuickAmounts` (Settings.kt:35-37) and insidePlaceAreas calls `decodeInsideAreas` (Settings.kt:53-55). Both helpers wrap the decode in `runCatching { ... }.getOrNull()` and fall back to the default (Settings.kt:102-108). waterPlaceIds calls `decodePlaceIds` (Settings.kt:48-50), which uses `mapNotNull { it.toLongOrNull() }` (Settings.kt:110-111), so non-numeric entries are dropped instead of throwing. Covered by SettingsDecodeTest.kt:171-189 (corrupt JSON, garbage, valid JSON, mixed id set including "x" and "").
- **Settings.kt:44-46: minutesToTime throws DateTimeException for stored values outside 0..1439** — ADDRESSED. The new top-level `minutesToTime(minutes: Int?, default: LocalTime)` (Settings.kt:113-114) only builds a LocalTime when `minutes in 0 until 1440`; otherwise it returns the default. windowStart and windowEnd pass their defaults (Settings.kt:39-45). Covered by SettingsDecodeTest.kt:191-198 (null, -1, 1440, 0, 1439).
- **AppContainer.kt:15: preferencesDataStore has no corruptionHandler; no tests for corrupt/missing paths** — ADDRESSED. AppContainer.kt:17-20 adds `corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }`. The corrupt and missing-value paths for the decoders now have JVM tests (SettingsDecodeTest.kt:171-198). The DataStore handler itself, which handles a corrupt file on disk, has no test. That path needs the Android runtime, so the gap is narrower than the original finding but is still there.

Fix report check: the report names SettingsDecodeTest as the covering test, shows the RED failure (unresolved references, from the commit "Add failing SettingsDecodeTest"), and gives the GREEN command `testDebugUnitTest assembleDebug` with the result "BUILD SUCCESSFUL, 20 tests, 0 failures". The GREEN output is summarised, not pasted verbatim.

### New Breakage in the Fix Diff
None at Critical or Important severity. Minor, non-blocking notes:
- **Minor:** Settings.kt:29-31 and Settings.kt:99-100 define the same serializers twice (class-level `quickAmountsSerializer` / `insideAreasSerializer`, and top-level `quickAmountsDecoder` / `insideAreasDecoder`). This is duplication, not a defect.
- **Minor (behaviour to be aware of):** Settings.kt:106-108 falls back to an empty `insidePlaceAreas` map on corrupt data. If the device is actually inside an area, the place-state logic will see it as outside. PlaceStateTracker is not in this diff, so I did not verify the effect on Arrive/Leave. The finding asked for this default, so I am not treating it as a failure of the fix.
- **Minor (behaviour to be aware of):** AppContainer.kt:19 replaces the whole settings file on corruption. That also drops goal, window, and last-water-event values, not only the corrupt key. This is what the finding asked for.

### Out-of-Scope Observations
- Settings setters for goal, quick amounts and windows do not validate their input (for example windowStart after windowEnd). This code is untouched by the fix diff.

### Verdict
**Fix round:** All findings addressed, no new Critical/Important breakage
