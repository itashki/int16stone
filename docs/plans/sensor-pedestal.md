# Sensor Pedestal for Create Aeronautics sensors
Goal: Add Create Aeronautics (Simulated + Aeronautics modules) as a dev dependency and a Sensor Pedestal block. A pedestal placed directly under a gimbal, velocity, altitude or optical sensor turns every connector on it into a source that carries the sensor's reading as a full int16 signal (up to +-32767) instead of 0-15 redstone.
Decisions:
- Dependency: Maven `maven.ryanhcode.dev` (already a repo here) at 1.3.2: `dev.simulated_team.simulated:simulated-neoforge-1.21.1` as `compileOnly` + `runtimeOnly`, `dev.eriksonn.aeronautics:aeronautics-neoforge-1.21.1` as `runtimeOnly`, both `transitive = false` (their POMs pull curios, compasses, cc-tweaked, an older Sable). The Modrinth bundle (1.3.3) only nests jars and cannot be compiled against; compile and runtime use the same coordinates. Offroad (cars) is skipped: nothing here uses it. All sensors live in the `simulated` mod, so the integration is gated on `ModList.get().isLoaded("simulated")`, the same way `create/` is gated on Create; `neoforge.mods.toml` lists `simulated` as optional.
- Optional-mod boundary: `com.aerostone.aeronautics.SensorReadings` is the only class that imports Simulated. `SensorPedestalBlock` (plain `Block`, no block entity) and `SensorScale` (pure math) import nothing from it, so `ConnectorBlockEntity` can `instanceof SensorPedestalBlock` without Simulated installed; `SensorReadings` is only reached after that check passes, which needs the block registered.
- No block entity, no ticker: receivers already search their network every tick, so a source just has to answer `ConnectorBlockEntity.source()`. The pedestal reads the sensor block entity at `pos.above()` live, on whichever side asks (the portable reader asks on the client).
- Value rule, "same reading, full range": a signed fraction of the sensor's own full scale times `SignalNetwork.MAX_SIGNAL`, rounded, clamped to +-`MAX_SIGNAL`; full scale <= 0 gives 0. The same value goes on all 16 channels (like the emitter). Per sensor (formulas in `docs/notes.md`):
  - Gimbal: per pedestal face, like the gimbal's own faces: EAST = +Z angle, WEST = -Z, SOUTH = +X, NORTH = -X, signed (the redstone clamps negatives to 0; here the opposite face reads the negative). Full scale is a fixed 180 deg (pi rad, the `atan2` range). The gimbal's in-game angle dials are NOT used: they sit in protected fields of a private behaviour, its public getter depends on the side the player last looked at, and reflection into another mod is fragile. With 32767 steps over 180 deg the dial is not needed for resolution. Conservative choice; the user may ask for dial scaling via reflection later.
  - Velocity: `getAdjustedVelocity()` over `getMaxSpeed().getValue()` (the sensor's own dial), signed, same on every face.
  - Altitude: `getValue()` (0..1 within its low/high band) times `MAX_SIGNAL`.
  - Optical: `(getRaycastLength() - getRayDistance()) / getRaycastLength()` while the sensor block state is `POWERED`, else 0.
  - No supported sensor above, or a connector on the pedestal's bottom face for the gimbal: `SignalNetwork.NONE`.
- Skipped on purpose: laser sensor (it only passes on the laser pointer's 0-15 power, nothing finer exists) and navigation table (output comes from pluggable navigation-target items, a per-item reimplementation). Nobody asked for config, GUI, or per-channel splitting.
- Assets: full cube, parent-only model (`cube_column`, end `aerostone:block/reader_top`, side `create:block/andesite_casing`), so no new texture and no `.bbmodel`. Recipe shapeless `create:andesite_casing` + `minecraft:comparator`, with a `neoforge:mod_loaded` condition on `simulated` like the gearbox recipe.

## Step 1: Create Aeronautics dev dependency
Files: build.gradle, src/main/resources/META-INF/neoforge.mods.toml
Do: Add the two Maven artifacts per Decisions; extend the ryanhcode `exclusiveContent` filter with groups `dev.simulated_team.simulated` and `dev.eriksonn.aeronautics`. Add `simulated` as an optional dependency (`[1.3.2,)`, side BOTH) in mods.toml. The game must still start with Sable 2.0.6 and Create 6.0.10 (Simulated was built against Sable 2.0.4); if a missing runtime mod stops the load, add only that one as `runtimeOnly`.
Run `scripts/inworld-signal.sh` as the load check: it boots the game with every mod loaded.
Done when: `nix develop -c ./gradlew test` and `sh scripts/inworld-signal.sh`
Status: done

## Step 2: Full-range scale functions and the pedestal class
Files: src/main/java/com/aerostone/aeronautics/SensorScale.java, src/test/java/com/aerostone/aeronautics/SensorScaleTest.java, src/main/java/com/aerostone/aeronautics/SensorPedestalBlock.java
Do: In `SensorScale` (no Simulated or Minecraft imports, unit-tested alone like `create/GearboxSpeed`):
- `public static int full(double value, double fullScale)` per the value rule in Decisions.
- `public static int gimbal(int stepX, int stepZ, double xAngle, double zAngle)`: the gimbal face mapping from Decisions, where `stepX`/`stepZ` are the pedestal face's unit step (`Direction.getStepX/Z`); EAST (+1,0) gives `full(zAngle, PI)`, WEST the negation, SOUTH (0,+1) `full(xAngle, PI)`, NORTH the negation; up/down (0,0) gives `SignalNetwork.NONE`.
Tests: for `full`, 0, +-fullScale gives +-MAX_SIGNAL, half scale, beyond scale clamps, fullScale 0 and negative give 0; for `gimbal`, all four sides with distinct x and z angles (so a swapped axis or sign fails) and the bottom.
`SensorPedestalBlock` is a plain full-cube `Block` subclass with no logic and no foreign imports.
Done when: `nix develop -c ./gradlew test --tests 'com.aerostone.aeronautics.SensorScaleTest'`
Status: done

## Step 3: Sensor Pedestal block
Files: src/main/java/com/aerostone/aeronautics/AeronauticsIntegration.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/blockstates/sensor_pedestal.json, src/main/resources/assets/aerostone/models/block/sensor_pedestal.json, src/main/resources/assets/aerostone/models/item/sensor_pedestal.json, src/main/resources/data/aerostone/loot_table/blocks/sensor_pedestal.json, src/main/resources/data/aerostone/recipe/sensor_pedestal.json, src/main/resources/assets/aerostone/lang/en_us.json
Do: Register block + item `sensor_pedestal` ("Sensor Pedestal") in `AeronauticsIntegration`, shaped like `create/CreateIntegration` (own DeferredRegisters, joins the `aerostone` tab via the tab event), registered from `Aerostone` behind `ModList.get().isLoaded("simulated")`, using `SensorPedestalBlock` from step 2. Assets, loot and recipe per Decisions.
Done when: `nix develop -c ./gradlew test` and `test -f src/main/resources/data/aerostone/recipe/sensor_pedestal.json`
Status: done

## Step 4: Pedestal connectors output the sensor reading
Files: src/main/java/com/aerostone/aeronautics/SensorReadings.java, src/main/java/com/aerostone/ConnectorBlockEntity.java
Do: `public static int read(Level level, BlockPos pedestal, Direction face)` in `SensorReadings` returns the value for the sensor at `pedestal.above()` per Decisions (via `SensorScale.full` and `SensorScale.gimbal`), or `SignalNetwork.NONE`. `face` is the connector's `ConnectorBlock.FACING` (the pedestal side it sits on). In `ConnectorBlockEntity`: `source()` returns `SensorReadings.read(...)` on every channel when the base block is a `SensorPedestalBlock` (not big connectors, as now); `receiver()` must exclude the pedestal, since today every `aerostone` block makes a receiver. Check `level.isLoaded(pedestal.above())` like the existing base check. Use the sensor's block state property for optical `POWERED` (`OpticalSensorBlock.POWERED`).
Done when: `nix develop -c ./gradlew test` and `grep -q SensorPedestalBlock src/main/java/com/aerostone/ConnectorBlockEntity.java`
Status: done

## Step 5: In-world check and docs
Files: scripts/inworld-pedestal.sh, docs/architecture.md
Do: Write `scripts/inworld-pedestal.sh` in the style of `scripts/inworld-gearbox.sh` (own world, links by `data merge` under `/tick freeze`, non-zero exit on a failed check). It must cover: a reader connector wired to a connector on a pedestal under a sensor that reads non-zero in a static world (an optical sensor aimed at a block a few blocks away; read its `shouldCast`/tick in the sources jar if it needs power) shows a value above 15; a pedestal under a resting gimbal gives a side connector a real signal near 0 (within a small tolerance, since the simulated shell can nudge it; the point is a source, not "no signal"); a pedestal with nothing above shows no signal. Update `docs/architecture.md`: the `aeronautics/` package and its optional gate, the pedestal as a fourth connector role (source), the new script, and Aeronautics in the dependency list.
Done when: `sh scripts/inworld-pedestal.sh` and `grep -q sensor_pedestal docs/architecture.md`
Status: done
