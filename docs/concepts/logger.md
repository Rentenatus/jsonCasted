# Logger Concept (jc) — `de.jare.log`: runtime logging + trigger measurements, JSON-persisted via jc models

**Status:** implemented on `feature/logger-package`, shipped with jc **1.1.3** (commits 12827aa, 0b9e353,
3494ebf, 064ccae, 601d6a9, 1725e1a; 20 log tests green, registered in `test_assets/jc_testng.xml`).
Source implementation: `de.jare.narrator.game.log` in `git_supply` (18 files, ~1960 LOC, plus
`test_jme/.../LogMeasureNGTest.java`, 7 TestNG tests, 51/51 green per git history). Target: new top-level
package **`de.jare.log`** in jc core — the top-level `de.jare/*` packages are `debug`, `javaparser`,
`jsoncasted`, `jsonconfig`, `jsonpost`, `tree`, and `log` joins them next to `de.jare.debug`.

Implementation notes vs. this concept: level/category are stored scheme-independently (severity int +
strings) in `LogEntry` and in the JSON models, so a scheme swap never breaks persisted JSON; the JUL bridge
installs on the JUL **root** logger (`JulLogHandler.install()`), and the JUL global logger ("global") maps
to `Log.DEFAULT_CATEGORY`. The convenience statics (`Log.info(...)` etc.) are scheme-independent too: they
log fixed severity bands 0..4 via `Log.logRaw` (level name from `LogLevelScheme.nameOfValue`, fallback
`STEP<n>`), so they keep working after a scheme swap; only the typed `log(String, Enum, ...)` overload
requires a constant of the registered scheme's enum.

**See also:** wjj `docs/concepts/` (editor-side usage). Note: `package-tree.md` is about the model's
persisted repo tree, not the Java package layout.

## 1. Problem / motivation

- jc core and wjj log via `java.util.logging`: jc's `de.jare.debug.JsonDebugLevel` logs through
  `Logger.getGlobal()` (`JsonDebugLevel.java:104,127,141`), `GenService` uses a named logger
  (`GenService.java:46`); wjj uses `Logger.getGlobal().log(Level.SEVERE, …)` in `SettingsService`,
  `LafCatalog`, `BundleSessionController`, `WoodPreferencesPane`, `WoodWindow`. JUL default = console only:
  no ring buffer, no JSON persistence, no per-category levels, no measurement/capture feature.
- `git_supply` has a richer logger (`de.jare.narrator.game.log`) but it is private to the game repo and
  depends on jc. Every jc consumer already pins `${jsoncasted.version}` (wjj 3 refs, supply 1, edit 2,
  harnes 2, maven-plugin 4; only `ndimcol4j` has no jc dependency and needs no logger), so a logger **inside
  jc** ships to all consumers with one version bump, **zero new dependencies** and **no consumer pom
  changes** — versus a separate `jlog` artifact, which would need a new dependency entry in every consumer
  (the ndimcol pattern) and would duplicate supply's copy.
- jc has zero runtime dependencies today (pom: testng, test scope only). The logger needs only JDK +
  jc's own classes → placing it in jc adds no dependency and no cycle (same artifact).

## 2. Source analysis — `de.jare.narrator.game.log` (git_supply)

- `Log` — singleton facade (`Log.get()`, static `trace/debug/info/warn/error/event`). Every `log()` call
  gets an atomic sequence number ("click", `AtomicLong` with overflow guard). Per-category minimum level
  (`EnumMap<LogCategory,LogLevel>`, default INFO) plus optional global floor `globalMinLevel`. Enabled entries
  go to `LogBuffer` (ring, default 10 000) and to console as `CAT> msg` / `CAT LEVEL> msg` (level shown
  from WARN up).
- `LogEntry` — sequence, timestamp, level, category, message, detail (equals/hashCode/toString).
- `LogLevel` — TRACE(0)…FATAL(5), `JsonEnumTemplate`, threshold via `isAtLeast` (value-based).
  `LogCategory` — GENERIC, LOAD, GEO, ACT, MOVE, INV, GUI, DESIGN, COOCK (**game-specific**, see §4.1).
- JSON persistence: `def/JsonLogDefinition` (model `Narrator_Log`, root `LogBuffer` with `entries` LIST) →
  `saveJson/loadJson/saveJsonString/loadJsonString` via `JsonObjectWriter`/`JsonParser`/`JsonBuilder`.
- **Measurements ("Beobachtungen")**: `def/LogMeasureDefinition` = name + enabled + `captureLevel`
  (default TRACE) + one start trigger + LIST of end triggers (first match closes).
  `def/LogTriggerDef` (type + attrs, `toTrigger()` switch) and `LogTriggerType` CLICK / LEVEL / EVENT /
  COUNT / MAX_CLICK; stateless impls in `log/trigger/` (`ClickTrigger`, `LevelTrigger`, `EventTrigger` matches
  message `event:<name>` from `Log.event(name)`, `CountTrigger` via `ctx.clicksSinceStart`, `MaxClickTrigger`
  as safety net). Runtime state in `LogMeasurement` + `LogMeasureContext`.
  `Log.processMeasurements` evaluates all defs on **every** log call — even below the record level (clicks
  count every call); open measurements capture entries ≥ their own `captureLevel`, independent of
  `globalMinLevel`. On close, the captured slice is written to `logs/<yyyyMMdd-HHmmss>_<name>.json`.
  `Log.loadConfig(File)` reads `logs/logconfig.json` (`def/JsonLogConfigDefinition`, model
  `Narrator_LogConfig`, root `LogDebugConfig{logDir, measures[]}`; example in supply: measure `batch-trace`,
  start `EVENT batch-start`, end `[EVENT batch-end, MAX_CLICK 200000]`).
  `Log.shutdown()` fires `app-close`, force-closes all open measurements (each writes its file) and saves the
  session buffer as `logs/<ts>_session.json`. Explicit API: `beginMeasure(name)` / `endMeasure(name)`.
  `logInternal` prints lifecycle notes console-only (no click, not buffered, no trigger eval → no recursion).

## 3. Decision — package placement

New top-level package **`de.jare.log`** in jc core:

```
de.jare.log          Log, LogEntry, LogBuffer, LogMeasurement, LogMeasureContext, LogTrigger, LogTriggerType, LogStep (default scheme)
de.jare.log.def      JsonLogDefinition, JsonLogConfigDefinition, LogDebugConfig, LogMeasureDefinition, LogTriggerDef
de.jare.log.trigger  ClickTrigger, LevelTrigger, EventTrigger, CountTrigger, MaxClickTrigger
de.jare.log.jul      JulLogHandler (java.util.logging bridge, JDK-only)
```

Rationale: depends only on JDK + jc; all consumers already depend on jc; one version bump (1.1.2 → 1.1.3)
ships it everywhere; no consumer pom change; no cycle. Rejected alternative: separate `de.jare.jlog`
artifact (new pom + dependency entry per consumer, duplication with supply's copy).

## 4. Port design — what changes vs. the supply original

1. **Category becomes a String** (logger name) instead of the game-specific `LogCategory` enum — aligns with
   JUL logger names. Supply can map its `LogCategory` onto strings when migrating (§8).
2. **Swappable level scheme**: `LogEntry` stores severity as int + level-name string (JSON-stable across
   schemes). A `LogLevelScheme` (enum class + `VALUES` + `getByName`) is registered at startup; default =
   new enum `LogStep { STEP1(0) … STEP5(4) }` implementing `JsonEnumTemplate`. Swapping to e.g. supply's
   `LogLevel` (TRACE…FATAL) is registering that scheme — value-based thresholds make the 6-level enum a
   compatible superset (FATAL just sits above STEP5). STEP1..5 maps 1:1 onto the classic
   TRACE/DEBUG/INFO/WARN/ERROR. Enum JSON persistence stays name-based (`newJsonEnumByName`).
3. **Corrections (mandatory on port):**
   - *Thread-safety*: supply logs from worker threads (`MashAreaRunner implements Runnable`) with zero
     synchronization — the port synchronizes the core `log()` path (buffer add + measurement processing);
     `measureDefs`/`measurements` as copy-on-write lists.
   - *Ring buffer*: `ArrayList` + `remove(0)` eviction is O(n) → ring with head index; `List` snapshot for
     the JSON save (the model expects `entries` as LIST).
   - *Trigger churn*: `LogTriggerDef.toTrigger()` allocates new trigger objects per entry per def (start
     AND end loop) → build once, cache in the def.
   - Minor: `LogMeasureContext` allocated per measurement per entry → pass startClick; `isStarted` O(n·m)
     → started-set. Keep the `logInternal` recursion-guard pattern.
4. **Kept semantics**: click = every `log()` call; `isEnabled` = per-category min + optional global floor;
   measurements capture ≥ own `captureLevel` regardless of record level; `EVENT_PREFIX = "event:"`;
   console format `CAT> msg` / `CAT LEVEL> msg` (WARN+); `shutdown()` = app-close event + force-close open
   measurements + session-buffer save; `beginMeasure`/`endMeasure`; measurement file
   `logs/<yyyyMMdd-HHmmss>_<sanitized name>.json`.

## 5. JSON persistence (jc code-first models)

- `de.jare.log.def.JsonLogDefinition` — model `Jc_Log`, root `LogBuffer{entries: LIST<LogEntry>, maxEntries}`;
  `LogEntry{sequence: Long, timestamp: Long, level: enum-by-name, category: String, message, detail}`.
  Save/load via `JsonObjectWriter` / `JsonParser` + `JsonBuilder.buildInstance` (same roundtrip as supply).
- `de.jare.log.def.JsonLogConfigDefinition` — model `Jc_LogConfig`, root `LogDebugConfig{logDir, measures:
  LIST<LogMeasureDefinition{name, enabled, captureLevel, start: LogTriggerDef, end: LIST<LogTriggerDef>}>}`;
  `LogTriggerDef{type: enum-by-name, click: Long, count: Integer, maxClick: Long, category: String,
  level: enum-by-name, name: String}`. Loaded from `logs/logconfig.json` via `Log.loadConfig(File)`.

## 6. JUL bridge — `de.jare.log.jul.JulLogHandler`

- `extends java.util.logging.Handler` (~100 LOC, **JDK-only, zero new dependencies**): `publish(LogRecord)`
  maps `Level.intValue()` → step (SEVERE/WARNING → top steps, INFO → STEP3, CONFIG/FINE/FINER/FINEST →
  STEP1/2, ALL → STEP1), `getLoggerName()` → category, message+parameters formatted lazily only when the
  entry is enabled, `getThrown()` → detail.
- Install on `Logger.getGlobal()`/root logger (e.g. in wjj `WoodJsonEditor.main`) with
  `useParentHandlers=false` to avoid double console output — `Log` prints to console itself.
- Effect: all existing JUL call sites (wjj `SettingsService`/`LafCatalog`/`BundleSessionController`/
  `WoodPreferencesPane`/`WoodWindow`, jc `JsonDebugLevel`/`GenService`) flow into one buffer — per-category
  levels, ring buffer, JSON session save/load, measurable. No call-site changes.
- slf4j provider (`META-INF/services/org.slf4j.spi.SLF4JServiceProvider`, `helpers.AbstractLogger` exists
  in slf4j-api 2.0.16) is possible later if ever needed — not now (wjj imports no slf4j; the pom's slf4j-api
  dependency is currently unused and can be dropped separately). `System.Logger`/`LoggerFinder`: nobody in
  the ecosystem uses it — skip.

## 7. Measurements in the jc context

Keep the trigger/capture feature unchanged in semantics: useful for wjj parse/merge debugging (a click = one
log call, e.g. count merge operations of a run) and for the supply migration. Default `logDir = "logs"`
(gitignore `logs/` per repo, as in supply).

## 8. Migration / versioning

- jc 1.1.2 → **1.1.3** adds `de.jare.log`; consumers only bump `jsoncasted.version`.
- Later, `git_supply` can delegate/remove `de.jare.narrator.game.log` onto `de.jare.log` (its
  `LogCategory`/`LogLevel` become a registered scheme + string mapping); game-specific extras stay in supply.

## 9. Open points

- Exact step names/semantics of `LogStep` (STEP1..STEP5 ↔ TRACE..ERROR mapping) to confirm at implementation.
- Whether `de.jare.debug.JsonDebugLevel` should later route through `de.jare.log` directly (today it uses
  JUL, which the bridge already captures).
- wjj `.gitignore` entry for `logs/` when the bridge is installed.
