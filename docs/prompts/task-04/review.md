### Spec Compliance
- ✅ Spec compliant on interfaces, ids and rulings. Every Interfaces-block item matches: `PlaceStateTracker.onAreaEnter/onAreaExit` signatures (PlaceStateTracker.kt:12-36); block ids `trigger.arrive_place`, `trigger.leave_place`, `condition.in_place` with param `placeId` (PlaceBlocks.kt); request id `"$placeId:$areaId"` (GeofenceManager.kt:383); `GeofenceManager(context, placeDao, settings)` per R12, with `registerAll()` and `unregisterAll()`; ENTER|EXIT transitions and `NEVER_EXPIRE`; slider 100-1000 default 150 (PlaceEditorScreen.kt:615-617). R6, R9, R10, R11 and R12 are honoured. `ACCESS_FINE_LOCATION` is requested only on tap. The manifest has no network use beyond INTERNET and ACCESS_NETWORK_STATE. Commit trailers are correct.
- Review Focus 2: `BootReceiver` handles BOOT_COMPLETED and MY_PACKAGE_REPLACED, and `registerAll()` is called after place save and delete. Done.
- ⚠️ Cannot verify from diff: Step 7 device check (reported pending). Background-location runtime grant is deferred to Task 11, so geofences will not fire in the background until then. `Settings.setInsidePlaceAreas` internals (atomicity) and whether `deletePlace` cascades to areas are not in the diff.

### Strengths
- The tracker is pure, immutable and correct. It handles duplicate enter, exit-without-enter, and first-entry/last-exit, and the tests assert exact resulting state, not just the event.
- `pruneInside` is pure and tested, and emits no events.
- The receiver is defensive. `goAsync()` is called only after the early returns, so every path that calls it reaches `finally { pending.finish() }`. Request ids are parsed defensively and `CancellationException` is rethrown. The PendingIntent is explicit and mutable, which is correct for geofencing on API 34.
- `registerAll()` catches `SecurityException`.
- The red/green commit sequence is clean, and the extra tests (leave trigger, in-place condition) are meaningful.

### Issues
#### Critical (Must Fix)
None.

#### Important (Should Fix)
1. **Race in read-modify-write of inside-state** (GeofenceReceiver.kt:458-471). Each broadcast launches its own `CoroutineScope(Dispatchers.Default)` coroutine. It reads `insidePlaceAreas.first()`, computes the next state, then writes it, with no lock and no atomic update. This is exactly the "two transitions arrive together" case in Review Focus 3.
   - Example: the Area-1 EXIT and Area-2 ENTER of one place are delivered as two broadcasts. Both read `{1:{a1}}`. One writes `{1:{a1,a2}}`, the other `{}`, and the last writer wins. State is lost, so a Leave can be emitted while still inside, or Arrive/Leave can be duplicated.
   - `registerAll()`'s prune (GeofenceManager.kt:378-380) has the same read-then-write race against the receiver and against itself (boot plus an edit).
   - Fix: serialise with a process-wide `Mutex` (for example in `AppContainer`) around the read→track→save in the receiver and around the prune in `registerAll()`. Better, add an atomic `Settings.updateInsidePlaceAreas { transform }` built on `dataStore.edit`, and compute the event inside the transform. Dispatch can stay outside the lock.
   - Add a test that runs two interleaved transitions against the fake state holder.
2. **`registerAll()` rethrows non-Security failures, which crash the app from the UI** (GeofenceManager.kt:373-398; callers PlaceEditorScreen.kt:792 and PlacesScreen.kt:931).
   - Only `SecurityException` is caught. Play Services failures such as `ApiException` GEOFENCE_NOT_AVAILABLE (location off) or too many geofences propagate out of `await()`.
   - `savePlace` and the delete handler run in `rememberCoroutineScope`, with no try/catch. The result is an uncaught exception that kills the process. `onDone()` is never reached, but the DB write already happened.
   - Fix: catch `Exception` (rethrowing `CancellationException`) in `registerAll()`/`unregisterAll()`, or in the callers, and log it. Optionally surface a message.
   - Related: the prune runs after `removeGeofences().await()` and inside the same try. A Play Services failure on `removeGeofences` skips pruning, and the brief's R12 intent is that pruning is independent of registration. Move the prune before the Play Services calls.

#### Minor (Nice to Have)
1. Stale inside-state for a moved area. `pruneInside` is keyed by ids only (PlaceStateTracker.kt:540-547). If the user edits an existing area's lat/lng/radius while "inside" it, the id still exists and the place stays inside. No EXIT will ever fire for the new circle, so `condition.in_place` is wrong until the user enters and leaves the new circle. Consider clearing inside entries for areas whose geometry changed in `savePlace`.
2. `parseRequestId` (GeofenceReceiver.kt:486) has defensive-parse behaviour but no unit test. It is trivial to add (`"1:2"`, `"x"`, `"1:2:3"`, `"1:x"`).
3. "Add area" with no areas creates a pin at 0.0, 0.0 (PlaceEditorScreen.kt:747), and Save is enabled for it. Disable Save or start from the map centre.
4. `update` in `AndroidView` calls `animateTo` on every recomposition, including each slider drag step (PlaceEditorScreen.kt:844), so the map jitters while resizing. Animate only when the selection or pin changes.
5. `savePlace` writes place and areas as separate DAO calls with no transaction (PlaceEditorScreen.kt:777-793). A crash midway leaves a partial place. Use a DAO `@Transaction`.
6. In the receiver loop, an exception for one id aborts the remaining ids of the same intent (GeofenceReceiver.kt:461-471). Wrap per-id handling if a multi-geofence intent matters.
7. No handling for the 100-geofence-per-app limit. Fine for a personal app.

### Assessment
**Task quality:** Needs fixes
**Reasoning:** The pure tracker, blocks, manifest and UI meet the brief and the rulings. The receiver's unsynchronised read→update→save, which the plan flagged as the Review Focus 3 risk, can lose or duplicate Arrive/Leave when transitions arrive together. Also, a non-Security geofencing failure in `registerAll()` crashes the app from the UI. Both are small fixes.
