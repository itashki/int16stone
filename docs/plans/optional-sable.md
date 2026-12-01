# Make Sable an optional dependency
Goal: int16stone loads and works without Sable installed. Wires, the wire preview and the renderer still use Sable's sub-level space when Sable is present.
Decisions:
- The only Sable code the mod touches is the Sable Companion API (`dev.ryanhcode.sable.companion.*`, in `ConnectorBlockEntity`, `WireCoilItem`, `client/ConnectorRenderer`, `client/WirePreview`). Companion is a separate MIT mod (`sablecompanion`). It is built for this case: without Sable, `SableCompanion.INSTANCE` falls back to `DefaultSableCompanion`, where nothing is on a sub-level (see `docs/notes.md`, "Sable Companion 1.6.0").
- So we bundle Companion in our jar (ModDevGradle `jarJar`) and set the `sable` dependency in `neoforge.mods.toml` to `type="optional"`, keeping `[2.0.6,)`. Sable 2.0.6 nests the same Companion 1.6.0 with range `[1.6.0,)`, and FML's jar-in-jar picks one copy. Our range must overlap Sable's (e.g. `[1.6.0,)`). A strict pin would clash with a future Sable.
- Ruled out: a `create/`-style isolation package or `ModList.isLoaded("sable")` guards. Companion already does both jobs, and none of the existing calls need a guard. The renderer already handles a null sub-level.
- One real bug when Sable is absent: `DefaultSableCompanion.distanceSquaredWithSubLevels(Level, Position, Position)` ignores dy and dz (a bug in Companion 1.6.0). Our 3 calls to it (`ConnectorBlockEntity` serverTick snap and `resolvePending`, `WireCoilItem.tooFar`) would then measure only along x.
  - Fix: measure as `ConnectorBlockEntity.world(level, a).distanceToSqr(world(level, b))`, i.e. project both ends out of their sub-levels, then take the plain distance. That is exactly what Sable's own implementation does (javap on `ActiveSableCompanion`), so behaviour with Sable is unchanged.
- In the dev runtime, Sable stays the default (Simulated and Aeronautics need it). Companion stays `compileOnly` plus `jarJar`, not `implementation`. Otherwise `sablecompanion` would load both as a top-level mod and nested in Sable, and how FML dedupes that is unverified.
- A Gradle property `-PnoSable` drops Sable, Simulated and Aeronautics from the dev runtime and adds Companion as `runtimeOnly`. This is the only way to prove the no-Sable path in game. Create, Flywheel and the others stay.
- Not done: no Sable-specific features were added or removed, and there is no GameTest setup. The earlier plan (`sable-sublevel-wires.md`) avoided bundling only because of a duplicate `sablecompanion` on the dev classpath, which `jarJar`-only avoids. The production jar-in-jar path without Sable (a real modpack) is not exercised by a dev run. It is a manual check.

## Step 1: Optional dependency and bundled Companion
Files: build.gradle, src/main/resources/META-INF/neoforge.mods.toml
Do: Nest `dev.ryanhcode.sable-companion:sable-companion-common-1.21.1` 1.6.0 in the built jar through ModDevGradle's `jarJar` configuration. Use a range that overlaps `[1.6.0,)`, and keep the existing `compileOnly` line. Set the `sable` dependency to `type="optional"`. Add the `noSable` Gradle property switch from Decisions: when set, leave out the `runtimeOnly` Sable, Simulated and Aeronautics lines and add Companion as `runtimeOnly`. When unset, the dev runtime is exactly as today. It must work with the configuration cache on (`gradle.properties`). Fix the build.gradle comments that call Sable required or say Companion is not bundled.
Done when: `nix develop -c ./gradlew test jar` and `nix develop -c jar tf build/libs/int16stone-1.0.0.jar | grep -q 'META-INF/jarjar/sable-companion-common'` and `grep -A1 'modId="sable"' src/main/resources/META-INF/neoforge.mods.toml | grep -q optional`
Status: done

## Step 2: Correct wire distance without Sable, checked in game both ways
Files: src/main/java/com/int16stone/ConnectorBlockEntity.java, src/main/java/com/int16stone/WireCoilItem.java, scripts/inworld-signal.sh
Do:
- Replace the 3 `distanceSquaredWithSubLevels` calls with the projected-distance form from Decisions.
- `scripts/inworld-signal.sh` passes its arguments through to `./gradlew runClient`.
- Add one check to its script that fails under the Companion bug: two connectors on stone that differ only in z by more than `SNAP_LENGTH` (15), linked with a red wire by `data merge` inside the existing freeze. After the wait, neither keeps the link (serverTick cut it). Keep it away from x/z 0 and clear of the existing builds.
- Run the script twice: once as is (Sable present), once with `-PnoSable`. Both must pass, including the clean-log check. Right after the no-Sable run, its `run/logs/latest.log` must list `(sablecompanion)` and not `(sable)`, which proves Sable really was absent.
- The two runs overwrite `latest.log`, so do the no-Sable run last.
Done when: `nix develop -c ./gradlew test` and `sh scripts/inworld-signal.sh` and `sh scripts/inworld-signal.sh -PnoSable && grep -qF '(sablecompanion)' run/logs/latest.log && ! grep -qF '(sable)' run/logs/latest.log`
Status: done

## Step 3: Docs and final build
Files: docs/architecture.md
Do: In "Stack", Sable becomes optional (bundled Companion; without Sable nothing is on a sub-level). Mention `-PnoSable` and `scripts/inworld-signal.sh -PnoSable` as the no-Sable check. In the `WireCoilItem.java` line, the distance now comes from `ConnectorBlockEntity.world` projections, not Companion's distance call (the reason is in `docs/notes.md`).
Done when: `nix develop -c ./gradlew build` and `! grep -q 'Required mod dependency: Sable' docs/architecture.md`
Status: done
