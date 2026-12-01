# Aerostone map

A quick map for planning, so you can skip broad exploration. Read this first, then open only the files it points to. Verify details in code when they matter, since this page can drift.

## Stack
- Minecraft 1.21.1, NeoForge 21.1.268, ModDevGradle plugin (`build.gradle`).
- Java 21. Required mod dependency: Sable (`dev.ryanhcode.sable`). Optional dev deps: JEI, Jade, Create, Create Aeronautics (Simulated), Flywheel, Registrate, Blockpilot.
- Run everything through `nix develop -c ...` (see `CLAUDE.md` for commands).

## Where things live
- `src/main/java/com/aerostone/Aerostone.java`: mod entry point. Registers every block, item, block entity, menu, data component and attachment, and the `aerostone` creative tab (all mod items; the Signal Gearbox joins it from `CreateIntegration`). Start here to add or find any registered object.
- `ReaderBlock.java` / `ReaderBlockEntity.java`: the Reader, a receiver on all sides that shows all 16 channels per face (`client/ReaderRenderer`). It does not pass signals on.
- `ConnectorBlock.java` / `ConnectorBlockEntity.java`: the one universal connector. Its role comes from its base block (`base()`): on a Signal Emitter it is a source (the emitter value on all 16 channels), on any other `aerostone` block (Reader, Decoder, Signal Gearbox) it is a receiver, on anything else a plain relay. A fourth role: on a Sensor Pedestal it is a source carrying the reading of the gimbal, velocity, altitude or optical sensor above (full int16, per gimbal face), never a receiver. A fifth role: on a Signal Circuit face it is both a receiver and a source (the circuit's output for that face), and a receiver's refresh excludes its own position as a source, so a face never reads itself. Every connector joins all its wires per channel and takes any number of wires; refusals are only self, duplicate and cross-dimension. On a signal gate it is a receiver on input faces, a source on the output face (the gate output on its chosen channel, or all 16) and a plain relay on other faces. Only receivers search (once per tick) and store `int[16] signals`, synced to the client. The entity also holds `uuid`, `links` (far UUID to channel), `serverTick` (drops wires past the link limit), `pick` and `useOnWire` (aim at one hanging wire to cut or dye it). `Aerostone.LOADED_CONNECTORS` indexes loaded connectors per level.
- `WireCoilItem.java`: links two connectors with a wire coil. Coils are 16 `<color>_wire_coil` items (the old `wire_coil` id is an alias of `black_wire_coil`; the tag `aerostone:wire_coils` lists them for recipes), plus multi (`SignalNetwork.MULTI`) and big (`SignalNetwork.BIG`). `WireCoilItem.coil(channel)` and `color(stack)` map colour to item. A big wire is a per-link property: it carries all channels and may reach `BIG_SNAP_LENGTH`, others `SNAP_LENGTH`. Uses Sable's `SableCompanion` for distance across sub-levels. Limit: no chunk loading, both ends must be loaded.
- `SignalNetwork.java`: `signals(start, wires, source)` returns `int[16]` (`source` is a per-channel `(node, channel) -> int`), per channel the max source over nodes reachable along wires of that channel, `MULTI` or `BIG`. Values are int16 (`MIN_SIGNAL`..`MAX_SIGNAL`); `NONE` (`Integer.MIN_VALUE`) means no signal and loses to every value, so `Math.max` works. `max(int[])` folds a result. Pure logic, unit-tested.
- `SignalEmitterBlock.java` / `SignalEmitterBlockEntity.java`: the Signal Emitter, a source with a GUI (`SignalMenu`, `client/SignalScreen`). Value is int16, default 0, emitted on all 16 channels. The menu syncs it as a short.
- `GateOp.java`: the 28 gate ops and their pure logic (overflow mode passed in, unit-tested). `SignalGateBlock.java` / `SignalGateBlockEntity.java`: one block per op (`signal_<op>`) plus the plain Empty Gate `signal_gate`; `FACING` is the output face, and the static face query tells connectors input, output or none. The entity evaluates on tick and `neighborChanged`, applies the 2-tick output limit and propagates changes through the output network. `SignalGateMenu.java` / `client/SignalGateScreen.java`: wrench GUI for port channels and timer settings. `AerostoneConfig.java`: COMMON config `overflow` = SATURATE | WRAP. `art/GateTextures.java`: draws all gate textures (`java art/GateTextures.java`).
- `Circuit.java`: pure model of the Signal Circuit (nodes, wires, `tick`, validator, edit methods; unit-tested). Nodes carry a stable `id` (`nextId` hands out new ones) so `keepRuntime` keeps memory by id and kind across edits. `GateOp.explodes` decides which inputs blow up a DIVIDE/MODULO. `SignalCircuitBlock.java` / `SignalCircuitBlockEntity.java`: six faces that share signs (a sign's input is the max over the faces carrying it, its output goes to every face carrying it), one wire per pin pair, each face both receiver and source; the entity maps `Circuit` to NBT and evaluates on tick and `neighborChanged`. `SignalCircuitMenu.java` (slotless; pushes live values to its viewer through `CircuitLivePayload`) and `CircuitEditPayload.java` (the client sends the whole design, the server validates it). `client/SignalCircuitScreen.java` (Sides and Circuit tabs), `client/CircuitRenderer.java` (signs on the faces), `client/CircuitFacePick.java` (pure face pick, tested).
- `PunchCardItem.java`: the Punch Card (`punch_card`, dyeable through `#minecraft:dyeable`, tint via `DYED_COLOR`). Component `aerostone:circuit` (`Aerostone.CIRCUIT_DESIGN`) holds a circuit design without its sides. Empty card on a circuit saves; a filled card loads only while sneaking. `PunchCardTableBlock.java` / `PunchCardTableMenu.java` / `client/PunchCardTableScreen.java` / `PunchCardUploadPayload.java`: the Punch Card Table acts on the held card (no block entity, no slots); export writes `<gameDir>/punchcards/<name>.nbt` on the client, import sends the design to the server, which rebuilds it through `Circuit` validation. Schematicannon support: `data/create/tags/block/safe_nbt.json` tags `aerostone:signal_circuit` (full NBT is copied) and `create/CreateIntegration` registers a block entity transformer that permutes the faces on rotate/mirror (`Circuit.remapFaces`). Wires are not kept. Plan: `docs/plans/punch-cards.md`.
- `PortableReaderItem.java`: the Portable Signal Reader. Hold it and look at a hanging wire (no click): `client/ReaderHud` picks the wire each tick, draws it highlighted and shows its network's `networkSignals()` table.
- Wrench (`wrench`, plain item): the Signal Emitter opens its GUI only on right-click with it.
- `SignalDecoderBlock.java`: the Signal Decoder, outputs the max over the channels clamped to redstone 0-15 (no signal gives 0).
- `RedstoneEncoderBlock.java`: the Redstone Encoder, a source with no block entity. Its `POWER` state (0-15) is the best redstone around it, refreshed on place and neighbour change; connectors read it on all 16 channels.
- `BlockEncoderBlock.java` / `BlockEncoderBlockEntity.java`: the Block Encoder, a source that reads the block on its `FACING` side (like a comparator, not through solid blocks). An inventory that holds items gives its item units (`EncoderUnits`: each item is worth 64 / max stack, so a full stack is always 64 units), chests and hoppers included; otherwise the comparator output (0-15, e.g. a composter's fill level); nothing gives 0. The entity recomputes each server tick and syncs changes. Textures and models: `art/EncoderTextures.java`, `art/*_encoder.bbmodel`.
- `create/`: the Signal Gearbox and everything that imports Create. It reads the max over the channels (no signal is 0). The output side is `facing`; the shafts are drawn by the Flywheel visual; textures come from Create's jar. Loaded only when Create is installed (`CreateIntegration`, `client/CreateClient`).
- `aeronautics/`: the Sensor Pedestal (`sensor_pedestal`) and everything that imports Simulated (Create Aeronautics). Loaded only when `simulated` is installed (`AeronauticsIntegration`). `SensorReadings` is the only class that imports Simulated; `SensorPedestalBlock` and `SensorScale` (pure full-range int16 math, unit-tested) do not. Plan: `docs/plans/sensor-pedestal.md`.
- `client/`: `AerostoneClient` (registers renderers and screens), `ConnectorRenderer` (connectors and wires; big links draw double width), `ReaderRenderer`, `SignalScreen` (emitter GUI). The middle-click pick handler for hanging wires (picks the coil) is in `AerostoneClient`.
- `src/main/resources/META-INF/neoforge.mods.toml`: mod metadata and dependencies.
- `src/main/resources/assets/aerostone/`: `blockstates/`, `models/{block,item}/`, `textures/{block,item}/`, `lang/en_us.json`.
- `src/main/resources/data/aerostone/`: `loot_table/blocks/`, `recipe/`.
- `src/generated/resources/`: output of the data generator. Do not hand-edit.
- `src/test/java/com/aerostone/`: `SignalNetworkTest`.
- `art/`: editable Blockbench sources (`*.bbmodel`), one per model.
- `docs/plans/`: one plan per feature, each with `Goal`, `Decisions` and verification steps. Read the matching plan before changing its feature. Plans are history, so old names in them are expected.
- `.mcp.json`: the two MCP servers Claude Code starts for this project (see "MCP servers" below).

## MCP servers
- `blockbench` (HTTP, `http://localhost:3000/bb-mcp`): drives the open Blockbench editor. Used to place and edit cubes, set UVs, paint textures, and export `models/{block,item}` JSON. Only works while Blockbench runs with the MCP plugin loaded (setup in `CLAUDE.md`).
- `blockpilot` (stdio, `run/blockpilot/blockpilot --mcp`): controls the running Minecraft client. Runs short command scripts in the game, takes screenshots, and has a `help` command for the reference. Only works while `nix develop -c ./gradlew runClient` is up (it reads `run/blockpilot/endpoint.json` and fails without it).

## Current features
- Big Wire Connector (`big_wire_connector`, same `ConnectorBlock` with `big`): the only end a big coil joins. It is never a source or receiver, only a relay; plain wires may also join it, which links big networks to regular connectors.
- Encoders: Redstone Encoder (redstone power to a signal) and Block Encoder (inventory item units or comparator output to a signal); connectors on either are sources. Recipes use stone, redstone and a repeater or observer.
- One connector (`connector`), wired with the Wire Coil (max 12 blocks, refused through solid blocks; a held coil with a pending start shows a preview wire, red when invalid, `client/WirePreview`). Role by base block: Signal Emitter is a source, other `aerostone` blocks are receivers, anything else relays. Two connectors on one plain block are not joined; wire them together.
- Signals: per-channel int16 or no signal, the biggest value on a channel wins. A wire of colour c carries channel c; multi and big wires carry all 16. Plan: `docs/plans/universal-connector.md` (older: `wire-channels.md`, `big-wire-connector.md`).
- Dye a wire in a crafting grid (16 recipes in `data/aerostone/recipe/dye/`) or by right-clicking it. The Wire Cutter cuts all of a connector's wires, or the aimed one.
- Portable Signal Reader, Wrench, `aerostone` creative tab, per-colour coils, middle-click pick of a wire's coil: `docs/plans/portable-reader-wrench.md`.
- Emitter, Reader, Decoder, Wire Cutter: see `docs/plans/universal-connector.md` and `signal-relays-decoder.md` (history).
- Signal Gearbox (optional, needs Create): the output side is `facing`; RPM is the clamped signal, -256..256 (negative reverses). Textures come from Create's jar and the shafts are drawn by the Flywheel visual. Plan: `docs/plans/digital-gearbox-remake.md` (older: `signal-gearbox.md`).
- In-world gearbox check: `scripts/inworld-gearbox.sh`.
- Sensor Pedestal (optional, needs Simulated): in-world check `scripts/inworld-pedestal.sh`.
- Signal gates (arithmetic, logic, bitwise, compare, flip-flops, timer): they read input connectors and drive the output connector, react within the tick but change output at most once per 2 game ticks, cut from the Empty Gate in a stonecutter. Plan: `docs/plans/signal-gates.md`. In-world check: `scripts/inworld-gates.sh`.
- Signal Circuit (programmable block with six signed faces, a 3D Sides tab and a gate editor): plans `docs/plans/signal-circuit.md`, `docs/plans/circuit-memory-live-editor.md` and `docs/plans/circuit-editor-polish.md`, in-world check `scripts/inworld-circuit.sh`.
- Punch Card, Punch Card Table and schematicannon support (see "Where things live"): in-world check `scripts/inworld-punchcard.sh`.
- In-world check: `scripts/inworld-signal.sh` (needs the game, no dev client already running).

## Adding a block or item (the usual task)
1. Register the block, item and, if needed, block entity in `Aerostone.java`. Add the creative tab entry there too.
2. Add `blockstates/<id>.json`, then `models/block/<id>.json` and `models/item/<id>.json` (Blockbench "Java Block/Item" export), then `textures/block/<id>.png` (16x16).
3. Add `loot_table/blocks/<id>.json` and `recipe/<id>.json`.
4. Add the name to `lang/en_us.json`.
5. Keep the source in `art/<id>.bbmodel`.
Items that already exist show the pattern: copy a similar one (for example `reader`).

## Conventions
- Project rules are in `CLAUDE.md`. Its commands are the only checks: `nix develop -c ./gradlew test` and `nix develop -c ./gradlew build`. No formatter or linter.
- New non-trivial logic needs a JUnit test next to its peers in `src/test/java/com/aerostone/`.
- Use the `Signal` / `Connector` naming already in use for new devices. Keep existing ids stable.

## Known gaps
- `ConnectorBlockEntity.serverTick` checks every wire's length each tick and drops wires past `snapLength()` (`SNAP_LENGTH`, or `BIG_SNAP_LENGTH` for big links). It does not compute signals; that is `SignalNetwork`'s job.
- The in-world checks need the game running (`nix develop -c ./gradlew runClient`) and cannot run in unit tests.
- Gate glitch: when two inputs of one gate come from different gates changing in the same tick, the first change is applied alone and the correct value follows one redstone tick later. A D flip-flop with D and Clock from different gates changing together is order-dependent.
- Signal Circuit: a Punch Card saves the design (not the sides), but breaking the block still loses the circuit (no item NBT). The circuit skips evaluation for 20 ticks after load (`onLoad`), which only covers the restart/join burst: walking near a circuit whose network spans 2+ chunks can still explode a DIVIDE/MODULO fed by a comparator, or clock a flip-flop. The gate glitch above also applies between a circuit's input faces that change in the same tick. A sign shared by faces can form a self-loop latch: its output on one face feeds back through another face carrying the same sign.
