# RedPower-style block wires, multi wires everywhere, and the Wire Cutter on block wires
Goal: Block wires meet every adjacent connector at its post, connectors stand on wire pipes, and multi wires join every connector type (a dispatcher feeds all channels it is wired on; on a relay block a coloured dispatcher picks its own colour's channel; other blocks, the gearbox included, read the strongest). Several surface wires share one cell on different faces, as RedPower red alloy does. The Wire Cutter cuts or rejoins one side of a pipe or surface wire, and every cutter action plays a shearing sound.

Decisions:
- How the request is read:
  - "Solid wires" means the block wires, as in commits 96f195f and 16ffbf7.
  - Every post tip sits at its cell's centre, and pipe arms reach 8 px, to that centre. So pipes already meet any connector and need no change. Surface wires are what is not neat: a connector on another face gets a bare arm that stops at the cell edge, and a connector in front of the wire's face is ignored.
  - Fix: both of those become `Side.PIPE`. The wire then rises into a pipe arm that reaches the post tip, the same way surface wires already join pipes. A connector standing on the wire's own face keeps its flat `reach`.
- Multi wires and connectors:
  - "Connect to everything" means every connector type. `ConnectorType.accepts` drops its multi-only-relays branch but keeps the receiver's one-wire rule and the BIG rules (a multi coil still never joins a big connector). `WirePipeBlock.joins` joins any connector.
  - Confirmed by the user: multi block wires do not join coloured block wires directly; they meet through a relay connector, as now. Coloured block wires never join block wires of another colour (`WirePipeBlock.joins` compares channels, and step 8 keeps one colour per cell).
  - `SignalNetwork` already counts a source in any channel state, so a dispatcher on a multi wire feeds every channel with no change.
- Channelled signal, from the user's follow-up message:
  - A receiver's own value stays the strongest over all channels. That is what the decoder, reader relay display and gearbox read through `ConnectorBlockEntity.read`, unchanged (the user confirmed this for the gearbox).
  - The only block that expects channels is a relay block (Signal Relay or Reader Relay), through its receiver-to-dispatcher hop. A new hop kind `SignalNetwork.SAME` keeps the channel the search is on.
  - Step 2 used `SAME` only when both ends were channelled. The user's answer ("gives all channels as is; a coloured wire picks the appropriate channel") changes that, in step 3: `SAME` whenever the receiver (or big connector) on the block is channelled, meaning it has a multi or big wire of its own (relay hops excluded). A multi dispatcher then passes every channel as is, and a dispatcher on a red wire takes the red channel.
  - Not settled by the user, conservative choice: a receiver on one coloured wire still hops `ANY`, so its value feeds every channel and a red receiver still feeds a blue dispatcher (colour conversion keeps working).
  - Ruled out: storing 16 values per receiver. Nothing would read them, and it would cost 16 searches per tick.
- Connectors on pipes:
  - A connector may stand on a Wire Pipe or Multi Wire Pipe, not on a surface wire. It joins the pipe it stands on.
  - The pipe draws no arm into it, because a reach along the post's axis would swallow the post. Instead `WirePipeBlock.links` adds the connector's cell.
  - The connector gets an `on_pipe` boolean, and its model adds a foot down into the pipe's core.
- Several surface wires per cell, as vanilla `MultifaceBlock` does (see `docs/notes.md`):
  - State: `FACING` goes. The six booleans `WirePipeBlock` already inherits from `PipeBlock` now mean "a wire lies on this side of the cell" (`down=true` is a floor wire, old `facing=up`), plus `color`. 1024 states, as now. Code that needs a wire's facing uses `d.getOpposite()`.
  - Placement adds a face to an existing cell. Each lost face drops its item. Breaking the cell drops every face (removing one face alone is skipped). The loot tables drop one item per face.
  - One colour per cell, because `BlockItem` applies the `block_state` component after placing, which would recolour the cell. A different colour, or multi with coloured, is refused. This is the user's call; per-face colours would need a block entity and a model rework.
  - All faces of a cell are one network node (BlockPos), so they always join, even opposite faces. Mark it `shortcut:`. The upgrade is per-face nodes if users need two separate same-colour wires in one cell.
  - Inside corners are now two faces of one cell (`Side.INNER`). The old workarounds for single-face cells go: `DROP`, `CLIMB`, the cross-cell `INNER` and its reverse `WIRE` case, and the `wall` model part. A step is now wired as a wall wire plus an outside corner. Existing step builds need that wall wire added.
  - Saved worlds lose `facing` on load, so old surface wires come back as default state. The default is `down=true`, so they load as floor wires. Wall and ceiling wires then break off or sit on the floor. The user does not care about existing wires: no data fixer.
- Cuts:
  - Cut flags cannot go in block state: six flags would make 65,536 states per pipe, and surface wires have 24 face sides. Making arms sticky (a cut is just `arm=false`) is ruled out too. Dyeing and command placement recompute arms, and sticky arms would stop `setblock`/`fill` pipes joining.
  - So each block wire gets a `WireBlockEntity` holding a 6-bit mask, one bit per side of the cell (bit `Direction.get3DDataValue()`, NBT int `cut`, settable by `data merge`). A missing entity means no cuts (old saves, client meshing).
  - A link is cut when either end's bit is set. `SignalNetwork` follows wires from whichever end it is on, so both ends must drop the link. The far end's bit is the side leading back: `d.getOpposite()` for an adjacent cell, and the corner wire's side `f` for an outside corner (`f` = this wire's facing).
  - Pipes fold cuts into their arm state, so their multipart model and `links` need nothing new. Surface wires apply cuts in `sides`, so the model and the search agree.
  - Inside corners within a cell cannot be cut (same node). A cut works per cell side, across all faces of that cell.
- Cutter:
  - Right-click toggles the side aimed at. The hit-to-side choice is a pure helper (no Minecraft types, like `SignalNetwork`), so plain JUnit covers it.
  - A hanging wire in front of a block wire still wins: `useOn` returns PASS so the `RightClickItem` path cuts it.
  - Sound: vanilla `SoundEvents.SHEEP_SHEAR`, played on the server for every cutter action (hanging wire, a connector's wires, a block wire side). No sound asset.
- Checks: unit tests for the pure logic. One in-world script, `scripts/inworld-solid-wires.sh`, is written in step 1 and grown by each step.

## Step 1: Multi wires join every connector
Files: src/main/java/com/aerostone/ConnectorType.java, src/main/java/com/aerostone/WirePipeBlock.java, src/main/java/com/aerostone/WireCoilItem.java, src/test/java/com/aerostone/ConnectorTypeTest.java, src/test/java/com/aerostone/SignalNetworkTest.java, scripts/inworld-solid-wires.sh (new), docs/notes.md
Do:
- `ConnectorType.accepts`: drop the multi branch. A multi coil follows the coloured coil's rules: a receiver takes one wire, never from a receiver, and the BIG rules stay.
- `WirePipeBlock.joins`: join any connector.
- Update the Javadocs that say multi wires join only relays (`ConnectorType`, `WireCoilItem`).
- `ConnectorTypeTest`: replace `multiWireJoinsRelaysOnly` with a test that multi coils join every non-big pair the coloured coil joins, and only those.
- `SignalNetworkTest`: add a dispatcher on a multi wire feeding receivers on two different colours past a relay node.
- In the running game, run Blockpilot's `help` and note in `docs/notes.md` whether a script can use the held item on a block (later steps rely on the answer).
- Write `scripts/inworld-solid-wires.sh` (executable), copying the harness of `scripts/inworld-big-wire.sh`: its own world, exit non-zero on any failed check or an `ERROR`/`FATAL` log line. Cases:
  - a dispatcher on an emitter wired by a multi pipe to a receiver (the receiver reads the value);
  - a multi pipe beside a dispatcher has its arm toward it.
Done when: `nix develop -c ./gradlew test` and `test -x scripts/inworld-solid-wires.sh` and `scripts/inworld-solid-wires.sh` (Bash tool 10-minute timeout, no dev client running)
Status: done

## Step 2: Relay blocks pass channels between channelled ends
Files: src/main/java/com/aerostone/SignalNetwork.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/test/java/com/aerostone/SignalNetworkTest.java, scripts/inworld-solid-wires.sh
Do:
- Add `SignalNetwork.SAME` (-2): a one-way hop that keeps the search's channel, and stays `ANY` when the search is on `ANY`.
- `ConnectorBlockEntity.wires`: a dispatcher's or big connector's hop to a receiver on its relay block is `SAME` when both are channelled, else `ANY`.
  - Channelled means a multi or big hanging link, or a joined multi block wire.
  - Work it out from the connector's own links and neighbouring block wires, never from hops, so two big connectors on one relay block cannot recurse.
- Tests:
  - a multi bus through a `SAME` hop keeps red 100 and blue 200 apart;
  - an `ANY` hop still gives the strongest on every channel.
- Script: red 100 and blue 200 dispatchers on coloured pipes into a relay connector, whose multi pipe runs to a receiver on a Signal Relay (a dispatcher on a multi wire would feed 200 on every channel). A dispatcher on that relay carries a multi pipe to a relay connector, whose red and blue pipes end in receivers reading 100 and 200. A receiver on a coloured pipe from a dispatcher on the same relay reads 200.
Done when: `nix develop -c ./gradlew test` and `scripts/inworld-solid-wires.sh` and `scripts/inworld-big-wire.sh`
Status: done

## Step 3: A relay block's channels follow the receiver end
Files: src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/ConnectorType.java, scripts/inworld-solid-wires.sh, scripts/inworld-big-wire.sh
Do:
- `ConnectorBlockEntity.wires`: the hop from a dispatcher or big connector to a receiver on its relay block is `SAME` when that receiver is channelled, else `ANY`. The dispatcher's own wires no longer matter.
- Update the `ConnectorType` Javadoc on what a dispatcher feeds: all channels it is wired on; from a relay block, a channelled receiver's channels as is (a coloured dispatcher takes its own colour), else the receiver's value on every channel.
- `scripts/inworld-solid-wires.sh`: the green pipe from the dispatcher at 2 -64 14 becomes red, and its receiver at 2 -63 16 reads 100, not 200, so the check tells `SAME` from `ANY`. Add: a red pipe beside a blue pipe and beside a multi pipe has no arm toward either.
- `scripts/inworld-big-wire.sh`: the yellow pipe at 102 319 1..2 becomes red and its receiver still reads 200 (yellow would now read 150, through the bottom relay's `ANY` hop).
Done when: `nix develop -c ./gradlew test` and `scripts/inworld-solid-wires.sh` and `scripts/inworld-big-wire.sh`
Status: done

## Step 4: Surface wires rise to connectors on any face and in front
Files: src/main/java/com/aerostone/SurfaceWireBlock.java, scripts/inworld-solid-wires.sh
Do:
- In `sides`:
  - A joined connector beside the wire becomes `PIPE` unless it stands on the wire's own face (that one stays `CONNECTOR`).
  - A joined connector in front of the face (`pos.relative(facing)`) becomes `PIPE` toward the facing, like a pipe there.
- `links` follows from that unchanged. `SurfaceWireModel`'s `PIPE` drawing already reaches the post tip at the cell centre.
- Script:
  - a floor wire carries signal from a dispatcher hanging from the ceiling directly above it;
  - camera screenshots of floor wires meeting a wall-mounted and a ceiling-mounted connector beside them, and of pipes meeting a post from its side and along its axis (pipes are unchanged; this shows whether they need work too).
Done when: `nix develop -c ./gradlew test` and `scripts/inworld-solid-wires.sh`
Status: todo

## Step 5: Connectors stand on wire pipes
Files: src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/WirePipeBlock.java, scripts/inworld-solid-wires.sh
Do:
- `ConnectorBlock`:
  - New `public static final BooleanProperty ON_PIPE` (`on_pipe`): the block it is attached to is a wire pipe (a `WirePipeBlock` that is not a `SurfaceWireBlock`).
  - Set it in `getStateForPlacement` and in `updateShape` when the attached side changes.
  - `canSurvive` also accepts such a pipe.
  - The blockstate JSONs stay valid, since variant keys are partial (`docs/notes.md`).
- `WirePipeBlock`:
  - `joins` is false for a connector mounted on this pipe (a neighbour connector whose `FACING` is the direction from the pipe to it), so no arm is drawn.
  - `links` adds the cells of connectors mounted on it.
  - The connector side needs no change: `ConnectorBlockEntity.wires` already takes neighbouring block wires whose `links` contain it.
- Script:
  - a receiver placed on top of a red pipe that leads from a dispatcher reads its value;
  - the pipe has `up=false`;
  - breaking the pipe pops the receiver.
Done when: `nix develop -c ./gradlew test` and `grep -q on_pipe src/main/java/com/aerostone/ConnectorBlock.java` and `scripts/inworld-solid-wires.sh`
Status: todo

## Step 6: Foot for connectors on pipes
Files: src/main/resources/assets/aerostone/models/block/connector_foot.json (new), art/connector_foot.bbmodel (new), src/main/resources/assets/aerostone/blockstates/dispatcher_connector.json, src/main/resources/assets/aerostone/blockstates/relay_connector.json, src/main/resources/assets/aerostone/blockstates/receiver_connector.json, src/main/resources/assets/aerostone/blockstates/big_wire_connector.json, scripts/inworld-solid-wires.sh
Do:
- One shared Blockbench model `connector_foot`: a 2x2 stem like the post's, from the base (y 0) down into the pipe core (y -6, 1 px inside the core so no face is shared), in `aerostone:block/wire_pipe` untinted (a neutral grey).
- The four connector blockstates become multipart: the existing model per `facing` with the same rotations, plus the foot when `on_pipe=true`, rotated alike.
- Script: screenshots of connectors standing on the top, side and underside of a pipe.
Done when: `test -f src/main/resources/assets/aerostone/models/block/connector_foot.json` and `grep -q on_pipe src/main/resources/assets/aerostone/blockstates/relay_connector.json` and `nix develop -c ./gradlew test` and `scripts/inworld-solid-wires.sh`
Status: todo

## Step 7: Inside-corner model part
Files: src/main/resources/assets/aerostone/models/block/surface_wire_inner.json (new), src/main/resources/assets/aerostone/models/block/multi_surface_wire_inner.json (new), art/surface_wire.bbmodel
Do:
- Add the part `inner`: the `arm` part cut 2 px short of the cell edge ([6,0,2] to [10,2,6] on the floor pointing north), with no face at its cut end. The multi version only swaps the texture, like the other multi parts.
- Where two faces of one cell meet, one wire draws `arm` and the other draws `inner`, so they share no face plane.
- Nothing uses the part yet.
Done when: `test -f src/main/resources/assets/aerostone/models/block/surface_wire_inner.json` and `grep -q surface_wire_inner src/main/resources/assets/aerostone/models/block/multi_surface_wire_inner.json` and `nix develop -c ./gradlew test`
Status: todo

## Step 8: Several surface wires per cell
Files: src/main/java/com/aerostone/SurfaceWireBlock.java, src/main/java/com/aerostone/client/SurfaceWireModel.java, src/main/resources/data/aerostone/loot_table/blocks/surface_wire.json, src/main/resources/data/aerostone/loot_table/blocks/multi_surface_wire.json, src/main/resources/assets/aerostone/models/block/surface_wire_wall.json (delete), src/main/resources/assets/aerostone/models/block/multi_surface_wire_wall.json (delete), scripts/inworld-solid-wires.sh
Do:
- State: as in Decisions. Drop `FACING` and the `createBlockStateDefinition` override. The default state is `down=true`.
- Placement, as `MultifaceBlock` does:
  - `canBeReplaced` only by this block's item (the same colour for coloured wires) with a free face that has support;
  - `getStateForPlacement` adds the first free supported face along the nearest looking directions, keeping the cell's colour.
- Survival and shape:
  - `canSurvive`: some face is supported.
  - `updateShape` removes faces that lost support, and each removed face drops one item of the cell's colour. When the cell empties, the result is air, whose loot drops them instead: no double drops.
  - Drop only when `state` is the one in the world. `updateFromNeighbourShapes` also runs `updateShape` on candidate states (placement, `setblock`, `fill`), which must not spawn items.
  - The shape is the union of the face slabs.
- `sides` returns facing -> (side -> `Side`). Enum: `NONE, WIRE, OUTER, INNER, CONNECTOR, PIPE`. For a face with facing f and a side d at right angles to it, with n = pos+d:
  - the cell has a wire on its d side: `INNER` (no link);
  - n is a joined connector: `CONNECTOR` on face f, else `PIPE` (step 4);
  - n is a joined pipe: `PIPE`;
  - n is a joined surface cell with a face of facing f: `WIRE`;
  - n is air and n-f is a joined surface cell with a face of facing d: `OUTER`;
  - the front rule from step 4 still applies.
- `links`: the union over faces, with no duplicates. Adjacent cell for `WIRE`/`CONNECTOR`/`PIPE`/front, `pos+d-f` for `OUTER`, nothing for `INNER`. Add the `shortcut:` comment on one node per cell.
- `SurfaceWireModel`:
  - Draw each face in turn.
  - `INNER`: the face whose facing comes first in `Direction` order draws `arm`, the other draws `inner`.
  - `OUTER` caps keep their rule.
  - Draw the core and each pipe arm at most once per cell, plus one stub from the core to every face that has a `PIPE` side.
  - Drop the `wall` part.
- Loot: one item per present face, as vanilla glow lichen's loot does (`set_count` add per face property), keeping the colour copy on the coloured wire.
- Script:
  - `setblock` cells with several faces;
  - signal round an inside corner (floor and wall in one cell), and up a step (wall wire plus outside corner);
  - `setblock` air under one face of a two-face cell leaves the other face and drops one item;
  - if Blockpilot can use a held item (`docs/notes.md`), a red surface wire item cannot be added to a blue cell;
  - screenshots of the corners.
  - Port the script's earlier `surface_wire[facing=...]` lines to face properties.
Done when: `nix develop -c ./gradlew test` and `! grep -q BlockStateProperties.FACING src/main/java/com/aerostone/SurfaceWireBlock.java` and `test ! -e src/main/resources/assets/aerostone/models/block/surface_wire_wall.json` and `scripts/inworld-solid-wires.sh`
Status: todo

## Step 9: Cut sides stored per wire cell
Files: src/main/java/com/aerostone/WireBlockEntity.java (new), src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/WirePipeBlock.java, src/main/java/com/aerostone/SurfaceWireBlock.java, scripts/inworld-solid-wires.sh
Do:
- `WireBlockEntity`:
  - registered for the four block wires; `WirePipeBlock` becomes an `EntityBlock`;
  - holds the mask (Decisions), saved, and synced to clients like `ConnectorBlockEntity`;
  - `public static boolean isCut(BlockGetter level, BlockPos pos, Direction side)` is false where there is no entity;
  - `public void setCut(int mask)`.
- Whenever the mask changes, by `setCut` or by `data merge`:
  - the server re-runs the arms of this cell and its neighbours (neighbour shape updates);
  - clients redraw the cell and its neighbours.
- Pipes:
  - arm d = `joins` && !isCut(pos, d) && !isCut(pos+d, d.opposite);
  - mounted connectors in `links` honour the pipe's own bit.
- Surface wires: `sides` drops a linking side cut at either end (back bits as in Decisions). `INNER` ignores cuts.
- Script, writing `cut` with `data merge` (bit 1 << `Direction.get3DDataValue()`):
  - cutting one end of a pipe run and of a surface run stops the signal; the pipe arm goes false;
  - cutting the far end only also stops it;
  - an outside-corner cut stops it;
  - clearing the bits restores the signal.
Done when: `nix develop -c ./gradlew test` and `grep -q isCut src/main/java/com/aerostone/WirePipeBlock.java` and `scripts/inworld-solid-wires.sh` and `scripts/inworld-big-wire.sh`
Status: todo

## Step 10: Wire Cutter cuts and rejoins block wire sides, with a shear sound
Files: src/main/java/com/aerostone/WireCutterItem.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/WirePipeBlock.java, src/main/java/com/aerostone/SurfaceWireBlock.java, src/test/java/com/aerostone/WireAimTest.java (new), scripts/inworld-solid-wires.sh
Do:
- Pure aim helper (primitive types only, `Direction.get3DDataValue()` indices), returning the side aimed at from the hit point's offset from the cell centre:
  - pipe: the dominant axis when the point lies outside the 6 px core, else the clicked face;
  - surface wire: the face whose 2 px slab holds the point (from the cell's face mask), then the dominant direction within that face's plane.
  - `WireAimTest` covers the core, an arm, a floor wire's edge and a cell with two faces.
- Toggle (`WirePipeBlock`, overridden where surface wires differ):
  - if the side links somewhere, set this cell's bit;
  - if it is cut at either end, clear this bit and the far ends' back bits, worked out without cuts;
  - otherwise change nothing.
- `WireCutterItem.useOn`:
  - on a block wire: PASS when `ConnectorBlockEntity.pick` finds a hanging wire in front, else toggle the aimed side;
  - a connector keeps cutting all its wires;
  - anything else stays PASS.
- Play `SoundEvents.SHEEP_SHEAR` on the server whenever the cutter cuts or rejoins something: a block wire side, a connector's wires, or a hanging wire in `useOnWire`.
- Script: if Blockpilot can use a held item on a block (`docs/notes.md`), cut and rejoin one pipe side and one surface side with the cutter. Otherwise skip that case and say so in the step report.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.WireAimTest` and `nix develop -c ./gradlew test` and `grep -q SHEEP_SHEAR src/main/java/com/aerostone/WireCutterItem.java` and `scripts/inworld-solid-wires.sh`
Status: todo

## Step 11: Map the changes
Files: docs/architecture.md
Do:
- Rewrite the block wires line: faces per cell, the `Side` kinds, one node per cell, `WireBlockEntity` cuts.
- Update the multi-wire rules in `ConnectorType` and Current features, and the `SAME` relay hop (taken when the receiver on the relay block is channelled) in the `SignalNetwork` line.
- Add the connector `on_pipe` foot and the cutter's block-wire toggle and sound.
- Mention `scripts/inworld-solid-wires.sh` and this plan.
- Add to Known gaps:
  - one colour per surface-wire cell;
  - all faces of a cell join;
  - breaking removes every face;
  - old saves' surface wires load as floor wires.
Done when: `grep -q WireBlockEntity docs/architecture.md && grep -q on_pipe docs/architecture.md && grep -q redpower-wires docs/architecture.md`
Status: todo

## Revisions
- After steps 1-2, from the user's answers: new step 3 makes the relay-block hop `SAME` whenever the receiver end is channelled (superseding step 2's both-ends rule), so a coloured dispatcher picks its own channel; it also fixes the two script checks that rule changes. Old steps 3-10 are now 4-11, unchanged apart from cross-references.
- Decisions now record as confirmed: the gearbox reads the strongest channel, colours and multi meet only through a relay, other colours never join, and old surface wires get no migration.
