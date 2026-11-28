# Aerostone map

A quick map for planning, so you can skip broad exploration. Read this first, then open only the files it points to. Verify details in code when they matter, since this page can drift.

## Stack
- Minecraft 1.21.1, NeoForge 21.1.268, ModDevGradle plugin (`build.gradle`).
- Java 21. Required mod dependency: Sable (`dev.ryanhcode.sable`). Optional dev deps: JEI, Jade, Create, Flywheel, Registrate, Blockpilot.
- Run everything through `nix develop -c ...` (see `CLAUDE.md` for commands).

## Where things live
- `src/main/java/com/aerostone/Aerostone.java`: mod entry point. Registers every block, item, block entity, menu, data component and attachment, and adds items to the Redstone creative tab. Start here to add or find any registered object.
- `ConnectorType.java`: enum `DISPATCHER`, `RELAY`, `RECEIVER`, `BIG` and the `accepts(...)` wiring rules (a big connector takes only big wires, and a big wire joins only big connectors). Multi wires join every non-big connector type; a receiver still takes one wire).
- `ConnectorBlock.java` / `ConnectorBlockEntity.java`: the connector block and its block entity. The entity holds `uuid`, `links` (far UUID to channel), `serverTick` (only receivers search), `pick` and `useOnWire` (aim at one hanging wire to cut or dye it), and the sync tags. Wires are stored as UUID links, and `Aerostone.LOADED_CONNECTORS` indexes loaded connectors per level.
- `WireCoilItem.java`: links two connectors with a wire coil. Coils are coloured (`minecraft:base_color`, black by default) or multi. Uses Sable's `SableCompanion` for distance across sub-levels.
- `WirePipeBlock.java` / `SurfaceWireBlock.java` / `WireBlockItem.java` / `WireBlockEntity.java`: the block wires (pipe and flat surface wire, each with a multi version). Pipes keep their arms as block state, worked out in `updateShape`. Surface wires keep one boolean per cell side (a wire lies on that face; several faces share a cell, like glow lichen) and one `color` per cell. `SurfaceWireBlock.sides` works each face's `Side` out from the neighbours (`NONE`, `WIRE` same face of the next cell, `OUTER` round an edge, `INNER` another face in this cell, `CONNECTOR` on the same face, `PIPE` a pipe or a connector on another face) for the network search (`links`) and for `client/SurfaceWireModel`, the custom geometry (loader `aerostone:surface_wire`) that draws them. A cell is one network node, so all its faces join. `WireBlockEntity` holds the cell's cut mask (6 bits, NBT int `cut`, bit `Direction.get3DDataValue()`); a link is cut when either end's bit is set, pipes fold cuts into their arms and surface wires into `sides`. Pipes and surface wires of one channel join. The colour is in the `minecraft:block_state` item component. Tints are registered in `AerostoneClient`; the 48 dye recipes are in `data/aerostone/recipe/dye/`.
- `SignalNetwork.java`: a generic per-channel search (`maxSignal` over `Wire(to, channel)`, with `MULTI`, `ANY` and `SAME`) over a graph of links, taking the max signal from source nodes. `SAME` is the relay-block hop that keeps the search's channel, taken when the receiver on the relay block is channelled (it has a multi or big wire); other receivers hop `ANY`. `MAX_SIGNAL` is the range cap. Pure logic, unit-tested.
- `SignalTransmitterBlock.java` / `SignalTransmitterBlockEntity.java`: the Signal Transmitter, a source with a GUI (`SignalMenu`).
- `SignalReceiverBlock.java`: the Signal Receiver, which reads a value and shows it.
- `create/`: the signal gearbox and everything that imports Create. Loaded only when Create is installed (`CreateIntegration`, `client/CreateClient`).
- `client/`: `AerostoneClient` (registers renderers and screens), `ConnectorRenderer` (block entity renderer for connectors and wires), `SignalScreen` (GUI for the transmitter), `SurfaceWireModel` (draws surface wires from their neighbours).
- `src/main/resources/META-INF/neoforge.mods.toml`: mod metadata and dependencies.
- `src/main/resources/assets/aerostone/`: `blockstates/`, `models/{block,item}/`, `textures/{block,item}/`, `lang/en_us.json`.
- `src/main/resources/data/aerostone/`: `loot_table/blocks/`, `recipe/`.
- `src/generated/resources/`: output of the data generator. Do not hand-edit.
- `src/test/java/com/aerostone/`: `ConnectorTypeTest`, `SignalNetworkTest`.
- `art/`: editable Blockbench sources (`*.bbmodel`), one per model.
- `docs/plans/`: one plan per feature, each with `Goal`, `Decisions` and verification steps. Read the matching plan before changing its feature. Plans are history, so old names in them are expected.
- `.mcp.json`: the two MCP servers Claude Code starts for this project (see "MCP servers" below).

## MCP servers
- `blockbench` (HTTP, `http://localhost:3000/bb-mcp`): drives the open Blockbench editor. Used to place and edit cubes, set UVs, paint textures, and export `models/{block,item}` JSON. Only works while Blockbench runs with the MCP plugin loaded (setup in `CLAUDE.md`).
- `blockpilot` (stdio, `run/blockpilot/blockpilot --mcp`): controls the running Minecraft client. Runs short command scripts in the game, takes screenshots, and has a `help` command for the reference. Only works while `nix develop -c ./gradlew runClient` is up (it reads `run/blockpilot/endpoint.json` and fails without it).

## Current features
- Connectors: Dispatcher, Relay and Receiver connectors, each with its own model and texture. Wired with the Wire Coil.
- Signal: Signal Transmitter (GUI, sets a value) and Signal Receiver (reads it). The value is 0-255 in code (`SignalNetwork.MAX_SIGNAL = 255`).
- Channels: every wire has a colour (a channel, black when undyed); relays pass each channel only onto wires of that colour. Multi wires (coil, pipe, surface wire) carry all 16 channels and join every connector type; a coloured dispatcher on a relay block picks its own channel. Wire Pipes and Surface Wires are block wires. Dye a wire in a crafting grid or by right-clicking it in the world; the Wire Cutter cuts the one wire it is aimed at, or toggles the side of a pipe or surface wire it is aimed at (aim logic in `WireAim`), and plays `SHEEP_SHEAR` on every action. Connectors standing on a wire pipe get `on_pipe` (model `connector_foot`, a foot into the pipe); the pipe joins it through `links`. Plan: `docs/plans/wire-channels.md`.
- Solid block wires (RedPower style): plan `docs/plans/redpower-wires.md`, in-world check `scripts/inworld-solid-wires.sh`.
- Block wire joins: surface wires turn outside and inside corners, and pipes and surface wires join. Plan: `docs/plans/block-wire-joins.md`.
- Big wire connector: long wires (up to `WireCoilItem.BIG_SNAP_LENGTH`) between Big Wire Connectors, made with the Big Wire Coil. Limits: no chunk loading (both ends must be loaded), and a big connector joins only big wires, block wires and the relay blocks. Plan: `docs/plans/big-wire-connector.md`. In-world check: `scripts/inworld-big-wire.sh`.
- Other signal features (Emitter, Reader Relay, Signal Relay, Decoder, Wire Cutter): see `docs/plans/signal-relays-decoder.md`.
- Signal gearbox (optional, needs Create): a split-shaft that re-speeds to `signal + 1` RPM. Lives in `com/aerostone/create/` and is registered only when Create is loaded. Plan: `docs/plans/signal-gearbox.md`.

## Adding a block or item (the usual task)
1. Register the block, item and, if needed, block entity in `Aerostone.java`. Add the creative tab entry there too.
2. Add `blockstates/<id>.json`, then `models/block/<id>.json` and `models/item/<id>.json` (Blockbench "Java Block/Item" export), then `textures/block/<id>.png` (16x16).
3. Add `loot_table/blocks/<id>.json` and `recipe/<id>.json`.
4. Add the name to `lang/en_us.json`.
5. Keep the source in `art/<id>.bbmodel`.
Items that already exist show the pattern: copy a similar one (for example `signal_receiver`).

## Conventions
- Project rules are in `CLAUDE.md`. Its commands are the only checks: `nix develop -c ./gradlew test` and `nix develop -c ./gradlew build`. No formatter or linter.
- New non-trivial logic needs a JUnit test next to its peers in `src/test/java/com/aerostone/`.
- Use the `Signal` / `Connector` naming already in use for new devices. Keep existing ids stable.

## Known gaps
- `ConnectorBlockEntity.serverTick` checks every wire's length each tick and drops wires past `snapLength()` (`SNAP_LENGTH`, or `BIG_SNAP_LENGTH` for big connectors). It does not compute signals; that is `SignalNetwork`'s job.
- The in-world checks need the game running (`nix develop -c ./gradlew runClient`) and cannot run in unit tests.
- Anything that draws a block without its world (a falling or piston-moved block, some GUIs) shows a surface wire as a bare dot.
- Surface wires hold one colour per cell, all faces of a cell join, breaking removes every face, and old saves' surface wires load as floor wires (no migration).
