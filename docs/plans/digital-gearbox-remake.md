# Signal Gearbox remake: directional, signed speed, Create look
Goal: Rework the optional Signal Gearbox (`signal_gearbox`, Create only) so its input and output sides are fixed and visible, and its output turns at the signal's RPM: -256..256, clamped beyond, with the sign giving the direction and a connector on any face supplying the signal. It looks like a Create part, using Create's textures from the installed Create jar, never copied into this repo.
Decisions:
- **Speed mapping.** Output RPM = `clamp(signal, -256, 256)`, where 256 is Create's default `maxRotationSpeed` (checked). Signal 0, or no signal, stops the output. This replaces the old `signal + 1` mapping. The clamp lives only in `GearboxSpeed.rpm`; the block entity stores the raw max signal and asks `rpm` for the speed.
- **Direction.** The output speed follows the signal only; the input's direction does not change it. The sign is taken relative to the output face: Create speed = `rpm * facing.getAxisDirection().getStep()`, so a positive signal looks the same from the output side whatever way the block faces. The input's own direction was ruled out as a factor, because the task says the output follows the signal.
- **Block state.** `facing` (6 directions) is the output side, and the opposite face is the input. The block extends Create's `DirectionalKineticBlock` and implements `IBE`, with its shafts on `facing.getAxis()`. The old base `GearshiftBlock` is ruled out: it is axis-only, so it has no input or output, and its `powered` state is dead weight. On placement, `facing` is the clicked face, so the input touches the clicked block (click a shaft end and the gearbox continues it). The id stays the same. Gearboxes already placed lose their old `axis` and `powered` state and fall back to the default facing. That is acceptable for now; no migration.
- **Split-shaft rule** (`getRotationSpeedModifier(face)`; see `docs/notes.md` for Create's propagation):
  - With no source, return 0.
  - The source face returns 1.
  - When the source is on the input face, the output face returns `signedRpm / getTheoreticalSpeed()`, or 0 when that is 0. Do not divide by `getSpeed()`: it returns 0 while the block is overstressed or under `/tick freeze`, and that would kill the output.
  - When the source is on the output face, the input face returns 0. Rotation that enters the output face passes nothing back to the input.
  - Never call `getSourceFacing()` without `hasSource()`, because it throws NPE on a null source. This matters on the client too, now that the visual calls the modifier.
- **Client.**
  - `signal` is saved in the block entity's `write`/`read` and sent to the client (`sendData()` on change). Without it, the client renders the output half at the wrong speed.
  - A Flywheel visualizer (`SplitShaftVisual`) is registered for the block entity type. With Flywheel on, Create's `SplitShaftRenderer` draws nothing, so today's gearbox very likely shows no shafts.
  - Flywheel is added as `compileOnly`, using the coordinate that is already `runtimeOnly`. Create requires Flywheel, so it is present whenever the block exists.
- **Signal input.** `ConnectorBlockEntity.read` already scans all 6 faces, and a receiver connector already updates its neighbours. So "any side" needs no new code, only an in-world assertion that uses a side-mounted connector.
- **Look.**
  - The model references Create assets as `create:block/...` paths, which resolve from Create's jar at runtime. This reverses the old plan's "own texture" decision. The user allows this as long as no Create file is bundled. Without Create, the block is not registered and its models are never loaded.
  - Input end face: `create:block/gearbox` (andesite frame). Output end face: `create:block/brass_gearbox` (brass frame). Four sides: `create:block/brass_casing`.
  - The explicit cue is our own small overlay texture `aerostone:block/signal_gearbox_arrow`: a bold arrow on all four sides pointing from the input end to the output end, drawn on a slightly inflated cutout element.
  - The item model adds static shaft stubs (`create:block/axis`, `axis_top`), because the block entity renderer draws nothing in the inventory.
  - Our old `textures/block/signal_gearbox.png` is deleted.
  - `art/signal_gearbox.bbmodel` must not embed Create's images. It keeps only our arrow texture; the Create texture slots stay as unresolved references, or the model JSON is written by hand.
- **Flicker (shortcut).** Each signal change detaches and re-attaches the network, which costs the blocks downstream a flicker score of 10. Create pops a block over 128, with a decay of 1 per tick. So a signal that changes more often than once per 10 ticks, for a sustained period, will break downstream blocks, just as toggling Create's own gearshift does. No rate limit is added, because today's only signal source is a manually set emitter. The builder leaves a `shortcut:` comment at `setSignal`.
- **Ruled out:** sneak-place to reverse, goggle tooltip, recipe change, migrating old block states.

## Step 1: Signed speed, directional block, split-shaft rule
Files: src/main/java/com/aerostone/create/GearboxSpeed.java, src/test/java/com/aerostone/create/GearboxSpeedTest.java, src/main/java/com/aerostone/create/SignalGearboxBlock.java, src/main/java/com/aerostone/create/SignalGearboxBlockEntity.java, src/main/resources/assets/aerostone/blockstates/signal_gearbox.json
Do:
- `GearboxSpeed.rpm(int signal)` returns `clamp(signal, -256, 256)`. Replace `MAX_SIGNAL` with `MAX_RPM = 256`.
- The test covers 0, ±100, ±256, ±300, `Integer.MIN_VALUE`, and `Short.MIN_VALUE`/`MAX_VALUE`.
- `SignalGearboxBlock` extends `DirectionalKineticBlock` and implements `IBE<SplitShaftBlockEntity>`, as Decisions describe. Keep the current `neighborChanged` signal read (NONE becomes 0) and the `getBlockEntityType` link to `CreateIntegration.SIGNAL_GEARBOX_BE`.
- In `SignalGearboxBlockEntity`:
  - Store the unclamped max signal.
  - Apply the split-shaft rule from Decisions.
  - Save `signal` in `write`/`read` and send it to the client.
  - Keep `initialize()` reading the connectors before the kinetics attach.
  - Re-attach only when `rpm(signal)` actually changes.
  - Put the `shortcut:` flicker comment at `setSignal`.
- The blockstate gets one variant per `facing`, rotated the way vanilla's dispenser is (model built with the output facing north). It points at the existing model for now.
Done when: `nix develop -c ./gradlew test --tests 'com.aerostone.create.GearboxSpeedTest'` passes; `grep -q 'facing=down' src/main/resources/assets/aerostone/blockstates/signal_gearbox.json`; `! grep -q powered src/main/resources/assets/aerostone/blockstates/signal_gearbox.json`
Status: todo

## Step 2: Flywheel visual for the gearbox shafts
Files: build.gradle, src/main/java/com/aerostone/create/client/CreateClient.java, src/main/java/com/aerostone/client/AerostoneClient.java
Do:
- Add `compileOnly 'dev.engine-room.flywheel:flywheel-neoforge-1.21.1:1.0.6'` next to the existing `runtimeOnly` line.
- In `CreateClient`, register `SimpleBlockEntityVisualizer.builder(SIGNAL_GEARBOX_BE.get()).factory(SplitShaftVisual::new)...apply()` at client setup, after the registries are filled. Call it from `AerostoneClient` behind the same `ModList.get().isLoaded("create")` check that `registerRenderers` already uses.
- Keep the `SplitShaftRenderer` registration as the fallback for when Flywheel is off.
- No Create or Flywheel class may load when Create is absent.
Done when: `nix develop -c ./gradlew test` passes; `grep -q SplitShaftVisual src/main/java/com/aerostone/create/client/CreateClient.java`
Status: todo

## Step 3: Model and textures from Create, plus our direction arrow
Files: src/main/resources/assets/aerostone/models/block/signal_gearbox.json, src/main/resources/assets/aerostone/models/item/signal_gearbox.json, src/main/resources/assets/aerostone/textures/block/signal_gearbox_arrow.png, src/main/resources/assets/aerostone/textures/block/signal_gearbox.png, art/signal_gearbox.bbmodel
Do:
- Build the look from Decisions:
  - Model built with the output facing north.
  - Create casing body: andesite `gearbox` frame on the input end, `brass_gearbox` frame on the output end, `brass_casing` on the four sides. The half shafts are drawn by the block entity, so each end face must leave room for them. Copy how `create:block/gearshift/block` (in the Create jar) builds its ends: a frame face plus an inset plate, not one opaque face.
  - Our 16x16 arrow overlay on the four sides. Each side's UV is rotated so the arrow points at the output end, and the model uses `"render_type": "minecraft:cutout"`.
  - Particle texture: `create:block/brass_casing`.
- The item model has the same body plus static shaft stubs on both ends, with a readable GUI transform.
- Delete the old `textures/block/signal_gearbox.png`.
- No Create PNG may end up anywhere in the repo. Also confirm by hand that the `.bbmodel` embeds only our arrow image.
- The look is judged by the step 4 screenshot. If it looks wrong there, fix it in this step's files.
Done when: `nix develop -c ./gradlew test` passes; `test -f src/main/resources/assets/aerostone/textures/block/signal_gearbox_arrow.png`; `! test -f src/main/resources/assets/aerostone/textures/block/signal_gearbox.png`; `grep -q 'create:block/brass_gearbox' src/main/resources/assets/aerostone/models/block/signal_gearbox.json`; `! git ls-files --cached --others --exclude-standard | grep -iE '(brass_casing|brass_gearbox|gearbox|andesite_casing|axis|axis_top)\.png$'`
Status: todo

## Step 4: In-world gearbox check
Files: scripts/inworld-gearbox.sh
Do:
- This is the first in-game run of steps 1-3, so fixing their files is in scope.
- Write a script modelled on `scripts/inworld-signal.sh`: it starts the client, uses its own flat world, and exits non-zero on any failed check.
- Setup:
  - A Create creative motor at its default 16 RPM (`DEFAULT_SPEED`, checked) drives a shaft into a gearbox with `facing=east`, which drives an output shaft.
  - An emitter and connector are linked by a red wire to a receiver connector on the gearbox's **north side face**, not on a shaft end. Write the links by `data merge` under `/tick freeze`, as the existing script does.
- Sweep the emitter through 100, -100, 300, -300 and 0, waiting at least 20 ticks between changes (flicker). After each value, assert the output shaft's `Speed` is 100, -100, 256, -256 and 0. Assert the input shaft stays at 16.
- A second gearbox with `facing=west`, driven by its own motor, at signal 100 must give output `Speed` -100. This checks the sign rule.
- A motor feeding a gearbox's output face must leave its input-side shaft at `Speed` 0.
- Take two screenshots of the first gearbox from a side, a few ticks apart, with both ends and the arrow in view. The builder opens them and confirms:
  - The arrow points input to output.
  - The andesite and brass ends are correct.
  - There is no missing-texture purple.
  - Both shaft halves are drawn, and the output half's angle differs between the two shots.
- The Create-absent path stays unverified, because `runClient` always includes Create.
Done when: `sh scripts/inworld-gearbox.sh`
Status: todo

## Step 5: Docs
Files: docs/architecture.md
Do:
- Update the Signal Gearbox lines (under "Where things live" `create/` and under "Current features"):
  - The output side is `facing`.
  - RPM is the clamped signal, ±256.
  - Textures come from Create's jar.
  - The shafts are drawn by the Flywheel visual.
  - The check is `scripts/inworld-gearbox.sh`.
  - The plan is this file.
Done when: `grep -q 'inworld-gearbox' docs/architecture.md`; `grep -q 'digital-gearbox-remake' docs/architecture.md`
Status: todo
