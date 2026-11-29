# Remove solid block wires
Goal: Remove every solid (RedPower-style) block wire from the mod: Wire Pipe, Multi Wire Pipe, Surface Wire and Multi Surface Wire, with their block entity, models, cutter side-toggling and connector `on_pipe` foot. Keep only the Immersive Engineering-style hanging wires (connectors and wire coils, including multi and big).
Decisions:
- The working tree was clean when this plan was written, so there are no uncommitted changes to discard. No step runs `git checkout`/`git clean`: that would also delete this plan.
- Delete, do not deprecate: no placeholder blocks, no migration. Old worlds lose placed pipes and surface wires (NeoForge drops missing registry entries), and connectors saved with `on_pipe` load with the default state. This is the conservative reading of "remove all solid wires". Tell the user.
- Keep what hanging wires also use: `SignalNetwork` (`MULTI`, `ANY`, `SAME`), the relay-block hop and `channelled()` (multi coils still make a receiver channelled), `ConnectorType.accepts`, the coil dye recipes, and right-click dyeing and cutting of hanging wires.
- Big connectors lose their block-wire input. From now on they are reached only through the relay blocks they sit on. That is enough to keep the feature, so the in-world check is rewritten around relay hops instead of being dropped.
- Old plans in `docs/plans/` stay as history, and `docs/notes.md` needs no change.
- Order: strip connector-side uses first (they compile against the block classes either way). Then delete the classes together with `ConnectorBlock.ON_PIPE` and the four connector blockstates' `on_pipe` parts, because `WirePipeBlock` and `ConnectorBlock` reference each other and a multipart `when` on a missing property breaks the blockstate. Then do the mechanical resource deletions. `gradlew test` never loads JSON, so the rewritten in-world script (with a strict log check) is the gate for dangling resource references.

## Step 1: Strip block wires from connector logic and the cutter
Files: src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/WireCutterItem.java, src/main/java/com/aerostone/ConnectorType.java
Do:
- `ConnectorBlockEntity.wires`: drop the branch where the node itself is a pipe and the neighbour scan for pipes linking to this connector. A connector's edges are now its hanging links plus the relay-block hop.
- `ConnectorBlockEntity.channelled`: drop the neighbour pipe scan, so it is true for a big connector with any link or any connector with a `MULTI` link.
- Fix the comments that mention block wires (the `r == be` self-edge guard stays, so reword its reason; also the `channelled` Javadoc).
- `WireCutterItem`: drop the block-wire branch. It cuts all of a connector's wires, or passes so `useOnWire` handles an aimed hanging wire, as before. Update its Javadoc.
- `ConnectorType` class Javadoc: a big connector's other links are the relay blocks it sits on (no block wires).
Done when: `nix develop -c ./gradlew test` and `! grep -qE "WirePipeBlock|block wire" src/main/java/com/aerostone/ConnectorBlockEntity.java src/main/java/com/aerostone/WireCutterItem.java src/main/java/com/aerostone/ConnectorType.java`
Status: done

## Step 2: Delete block wire classes, the on_pipe state and the connector foot
Files: src/main/java/com/aerostone/{WirePipeBlock,SurfaceWireBlock,WireBlockItem,WireBlockEntity,WireAim}.java, src/main/java/com/aerostone/client/SurfaceWireModel.java, src/test/java/com/aerostone/WireAimTest.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/client/AerostoneClient.java, src/main/resources/assets/aerostone/blockstates/{dispatcher,relay,receiver,big_wire}_connector.json, models/block/connector_foot.json, art/connector_foot.bbmodel
Do:
- Delete the seven Java files listed first (WireAim and its test exist only for block wires).
- `Aerostone`: remove the four block wire blocks and items, the `wire` block entity type (`WIRE_BE`) and their creative-tab entries.
- `AerostoneClient`: remove the block wire item and block tints and the `aerostone:surface_wire` geometry loader registration. Keep coil tints.
- `ConnectorBlock`: remove `ON_PIPE` and `isPipe`. A connector survives only on a sturdy face. `updateShape` keeps breaking it when its base goes (drop the property update). Placement sets only `FACING`.
- In the four connector blockstates, remove every multipart part whose `when` names `on_pipe`. Keep the rest, valid JSON. Delete the `connector_foot` model and its `.bbmodel`.
Done when: `nix develop -c ./gradlew test` and `! grep -rqE "WirePipeBlock|SurfaceWire|WireBlock|WireAim|ON_PIPE|on_pipe|connector_foot" src` and `for f in src/main/resources/assets/aerostone/blockstates/*_connector.json; do python3 -m json.tool "$f" > /dev/null || exit 1; done`
Status: done

## Step 3: Delete block wire resources, art and the solid-wire check
Files: src/main/resources/assets/aerostone/{blockstates,models/block,models/item,textures/block}/ (wire_pipe*, multi_wire_pipe*, surface_wire*, multi_surface_wire*), src/main/resources/data/aerostone/{loot_table/blocks,recipe,recipe/dye}/ (same names, `dye/*_wire_pipe.json`, `dye/*_surface_wire.json`), src/main/resources/assets/aerostone/lang/en_us.json, art/{wire_pipe,multi_wire_pipe,surface_wire,multi_surface_wire}.bbmodel, scripts/inworld-solid-wires.sh
Do:
- Delete by glob every resource and art file named for the four block wires. That is about 90 files and all of it is mechanical: blockstates, block and item models (core, arms, reaches, caps, dots, inner), textures, loot tables, base recipes and the 32 block-wire dye recipes. The 16 `dye/*_wire_coil.json` recipes stay.
- Remove the six block wire lang keys (plain, `.colored`, multi for pipe and surface wire), keeping `en_us.json` valid.
- Delete `scripts/inworld-solid-wires.sh`.
- Check that no kept recipe, model or tag references a deleted id.
Done when: `nix develop -c ./gradlew test` and `test -z "$(find src art scripts -name '*wire_pipe*' -o -name '*surface_wire*' -o -name 'inworld-solid-wires.sh')"` and `! grep -rqE "wire_pipe|surface_wire" src art` and `python3 -m json.tool src/main/resources/assets/aerostone/lang/en_us.json > /dev/null`
Status: done

## Step 4: Rewrite the big wire in-world check without block wires
Files: scripts/inworld-big-wire.sh
Do:
- Keep the harness (background `runClient`, `--wait-ready`, one script, `quit`), the two big connectors ~396 apart linked under `tick freeze` by `data merge` (channel 16), the screenshot, and the break check (breaking the near big connector drops exactly one big wire coil and clears the far link).
- Replace every pipe with hanging coil links written the same way (both ends' `uuid` and `links`, under the existing freeze). Use one colour, red (channel 14), for every coil, so the expected values do not depend on `ANY`/`SAME`. Keep each link short (within `SNAP_LENGTH`) and give each receiver one wire.
- Topology: near end: an emitter (signal 200) with a dispatcher, coil to a receiver connector on the relay block that the near big connector sits on (place that relay before the link checks). Far end: the far big connector on its relay block, a dispatcher on the same relay block, coil to a receiver on a solid block. Assert the far receiver reads 200. The path is far dispatcher, relay hop to far big, big link, near big, relay hop to near receiver, coil to the source.
- Drop the assertions that only tested block wires: pipes joining big connectors directly, the blue-pipe 0 check, `multi_wire_pipe[south=true]`, and the green/red pipe relay benches.
- Make the final check also fail on any `aerostone:` or `com.aerostone` line at WARN or ERROR in `run/logs/latest.log`, as in `docs/plans/block-wire-joins.md` Step 3. This is the gate for dangling model, texture or blockstate references left by Steps 2 and 3.
Done when: `nix develop -c ./gradlew test` and `! grep -qE "wire_pipe|surface_wire" scripts/inworld-big-wire.sh` and `scripts/inworld-big-wire.sh` (Bash tool 10-minute timeout, no dev client already running)
Status: done

## Step 5: Update the architecture map
Files: docs/architecture.md
Do:
- Remove the `WirePipeBlock` / `SurfaceWireBlock` / `WireBlockItem` / `WireBlockEntity` entry, `SurfaceWireModel` in `client/`, `WireAimTest` in tests, the solid block wires and block wire joins feature lines, and the surface-wire known gaps.
- Rewrite the channel feature line so it covers only hanging wires: multi coil, dyeing, a cutter that cuts connector wires or one aimed wire, no `on_pipe`. Make the dye recipe count 16. Say big connectors join only big wires and the relay blocks.
- Note in one line that block wires were removed (plan `docs/plans/remove-block-wires.md`).
Done when: `nix develop -c ./gradlew test` and `! grep -qiE "WirePipe|SurfaceWire|on_pipe|WireAim|surface wire|wire pipe" docs/architecture.md`
Status: done
