You are implementing Task 4: Places and geofencing — for "Routines", a personal Android automation app (Kotlin, Compose). This task lets the user define named places made of one or more circular areas, and turns geofence enter/exit into the app's Arrive/Leave events. The Tailscale "on at home, off when leaving" rule (Task 5) depends on it.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–3, merged)
- `engine/Blocks.kt`: `Event.PlaceArrived(placeId)`, `Event.PlaceLeft(placeId)`, `Event.TimeTick(time)`; `Trigger`, `Condition`, `Action` each have `val id: String`, `val config: Map<String,String>`; `BlockContext { now; suspend fun isInsidePlace(placeId: Long): Boolean; android: Context? }`.
- `engine/BlockRegistry.kt`: `register(spec: BlockSpec, factory)`, `BlockSpec(id, kind, label, params: List<ParamSpec>)`, `ParamSpec(key, label, type)`, `ParamType.PLACE`.
- `engine/RuleEngine.kt`: `suspend fun dispatch(event: Event, ctx: BlockContext)` — already isolates failures per rule.
- `data/`: `PlaceEntity(id, name)`, `AreaEntity(id, placeId, lat, lng, radiusM)`, place/area DAOs (read them to use their real method names), `Settings.insidePlaceAreas: Flow<Map<Long, Set<Long>>>` plus its setter.
- `AppContainer` (`RoutinesApp.container`) holds db, settings, `registry`, `engine`. Register this task's blocks there.

## Controller rulings for this task
- **R9:** create `engine/AndroidBlockContext.kt`: `class AndroidBlockContext(override val android: Context, private val settings: Settings, override val now: ZonedDateTime = ZonedDateTime.now()) : BlockContext`; `isInsidePlace(id)` = the latest `settings.insidePlaceAreas` has a non-empty set for `id`. Receivers use it when calling `engine.dispatch`.
- **R10:** there is no navigation yet (Task 10). Make `MainActivity` show `PlacesScreen` directly for now. Request `ACCESS_FINE_LOCATION` at runtime only when "Use my current location" is tapped; background location and the full permission flow are Task 11's job. `GeofenceManager.registerAll()` must not crash without background-location permission — catch `SecurityException`, log it, return.
- **R6:** add the `INTERNET` permission for osmdroid OpenStreetMap tiles only. Set osmdroid's user agent to the app id (`Configuration.getInstance().userAgentValue = BuildConfig.APPLICATION_ID`). No other network use.
- **R2:** Step 7 (device check) is pending; list it in your report.
- Geofence request ids are `"$placeId:$areaId"`. Parse defensively in the receiver (skip malformed ids).
- `GeofenceReceiver` and `BootReceiver` use `goAsync()` and finish it in a `finally`.
- `PlaceStateTracker` is pure Kotlin with no Android imports; the tests in the brief run on the JVM.
- Keep the UI plain Material 3; polish isn't the goal of this task.
