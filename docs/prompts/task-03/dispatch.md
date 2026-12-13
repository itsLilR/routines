You are implementing Task 3: Storage — for "Routines", a personal Android automation app (Kotlin). This task gives the app its on-device memory (rules, places, drinks, log, settings) and the `AppContainer` every later task wires into.

1. Read your task brief first — it is your requirements, with the exact values to use verbatim: {BRIEF}
2. Read and follow the shared implementer rules: {RULES}
3. Write your report to: {REPORT}

## What already exists (Tasks 1–2, merged)
- Module `:app`, package `dev.lilrajoo.routines`; `RoutinesApp.kt` (Application), `MainActivity.kt`.
- `engine/Blocks.kt`: `Event`, `Trigger { val config: Map<String,String>; fun matches(event: Event): Boolean }`, `Condition { val config; suspend fun isMet(ctx: BlockContext): Boolean }`, `Action { val config; suspend fun run(ctx: BlockContext): ActionResult }`, `ActionResult(ok, message)`, `BlockContext`, `Rule(id, name, enabled, trigger, conditions, actions)`.
- `engine/BlockRegistry.kt`: `register(spec: BlockSpec, factory: (Map<String,String>) -> Any)`, `specs(kind)`, `create(id, config): Any` (unknown id → IllegalArgumentException).
- `engine/RuleEngine.kt`: `RuleEngine(rules: suspend () -> List<Rule>, log: suspend (ruleName: String, result: ActionResult) -> Unit)`.
- Version catalog `gradle/libs.versions.toml` already lists Room (with KSP), DataStore Preferences, coroutines.

## Controller rulings for this task
- **R8 (block ids on instances):** to turn a `Rule` back into a `RuleEntity`, each block instance must know its registry id. Add `val id: String` to the `Trigger`, `Condition` and `Action` interfaces in `engine/Blocks.kt`, and update the fakes in `RuleEngineTest` so it still passes. Registry factories are responsible for creating instances whose `id` equals the spec id.
- **R4:** add the kotlinx.serialization Gradle plugin and `kotlinx-serialization-json` to the version catalog and apply it in `:app`; use it for the rule JSON.
- **R5:** `Settings.insidePlaceAreas: Map<Long, Set<Long>>` is stored in DataStore as one JSON string; empty map when unset.
- `quickAmountsMl` likewise stored as JSON (`[250,500]` default). `windowStart`/`windowEnd` stored as minutes-of-day ints and exposed as `java.time.LocalTime`. `waterPlaceIds` stored as a string set.
- `AppContainer(context)`: holds the single Room database (`"routines.db"`), DAOs, `Settings`, an empty `BlockRegistry`, and a `RuleEngine` whose `rules` loader reads enabled `RuleEntity`s and maps them with `toRule(registry)` (skip, and log, any rule whose blocks the registry can't create), and whose `log` writes a `LogEntity(title = ruleName, ok, message, timestampMillis = now)`. Expose it from `RoutinesApp` as `val container by lazy { AppContainer(this) }`.
- The round-trip test runs on the JVM: build the registry in the test with a fake action block; no Room in the unit test.
- Add a second JVM test: `toRule with an unknown block id throws IllegalArgumentException` (later the container relies on that to skip broken rules).
