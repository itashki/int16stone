# Big Wire Connector and Big Wire Coil
Goal: Add a Big Wire Connector and a Big Wire Coil whose wire joins two big connectors up to 400 blocks apart, so a wire spanning the whole build height (384) never snaps. Hanging wires of any other coil do not attach to a big connector. Signals get in and out only through block wires (pipes, surface wires) next to it, or through the Signal Relay or Signal Reader Relay it is mounted on.
Decisions:
- Ids: `big_wire_connector` ("Big Wire Connector") and `big_wire_coil` ("Big Wire Coil"). The user wrote both "big coil connector" and "big wire connector"; the second matches the coil's name.
- New `ConnectorType.BIG`, a fourth connector type, with no new block class or flag. A big connector's links are always big wires, so its type alone decides wire length, the coil it drops and how it joins. Nothing has to be added per link and the save format stays the same. Ruled out: a per-link "big" flag, which only matters if big connectors also took ordinary coils, and the user ruled that out.
- A big wire carries every channel (`SignalNetwork.MULTI`), like a multi wire, and takes no dye (`useOnWire` already skips MULTI). This means one item instead of 16 dyed variants. Through block wires the channels pass along unchanged: a red pipe at one end reaches only red at the other. `SignalNetwork` does not change.
- I read "relay block" as the Signal Relay and Signal Reader Relay blocks, not the Relay Connector. A Relay Connector would need a hanging wire, which the user excluded. On such a block a big connector works in both directions. It feeds the big network what the receivers on that block read, as a dispatcher would. The dispatchers on that block read the big network, as if it were a receiver there. So either end can be an input or an output. Like every relay hop, this hop merges the channels into one value. Its own `signal` stays 0: a big connector is not a reader, so reader relays and decoders ignore it, and it is no source on an emitter.
- Lengths: `BIG_MAX_LENGTH = 400` (placing; `useOn` rejects with `>=`, so 384 needs headroom) and `BIG_SNAP_LENGTH = 420` (slack, like 16/20). A vertical wire is at most 383 between block centres; the in-world check uses a horizontal offset to go past 384.
- The model fits the existing connector post box ([6,0,6]-[10,8,10]), so `ConnectorBlock` and its shapes are reused unchanged. "Big" is the reach, not the block size. Big wires are drawn twice as thick so they can be told apart from multi wires. The sag formula is unchanged (about 19 blocks of belly on a 384-block horizontal wire; nothing visible on a vertical one). `pick` shares that formula and still matches what is drawn.
- Unloaded far ends now happen often, so the coil drop must not duplicate. A connector being cut drops the coil only if the far end is loaded (and unlinks it) or if its own UUID is the lower one. That gives exactly one coil in either break order. The far end's dead link is harmless and stays. This replaces the shortcut comment in `cut`.
- Accepted limits (not built; the user can ask): no chunk loading. The signal crosses a big wire, and the client draws it, only while both ends are loaded. A vertical wire is always in one chunk column, so it always works. A long horizontal span can drop the signal when one end leaves loaded range. Ruled out: forceload tickets, a cross-chunk saved index.
- Rendering: `BlockEntityRenderer.shouldRender` culls past 64 blocks (see `docs/notes.md`), and only the lower-UUID end draws. So the cull distance and the render box must grow with the connector's snap length.

## Step 1: The BIG connector type and its wiring rule
Files: src/main/java/com/aerostone/ConnectorType.java, src/test/java/com/aerostone/ConnectorTypeTest.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/WireCoilItem.java
Do:
- Add `BIG` to `ConnectorType` and update its Javadoc.
- New signature `accepts(ConnectorType other, int wires, boolean multi, boolean big)`. When `big` is set, or either end is BIG, the result is `big && this == BIG && other == BIG`. Otherwise the existing rule applies unchanged.
- `ConnectorBlockEntity.accepts(other, multi, big)` passes it through. `WireCoilItem` passes `false` for now (Step 3 adds the big coil).
- Tests:
  - Update the existing calls.
  - Add: a big coil joins BIG to BIG only, whatever the number of wires.
  - Add: no ordinary or multi coil joins a BIG end, from either side.
  - Add: a big coil joins no pair of non-BIG ends.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.ConnectorTypeTest` and `grep -q 'BIG' src/main/java/com/aerostone/ConnectorType.java`
Status: done

## Step 2: Register the Big Wire Connector block
Files: src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/blockstates/big_wire_connector.json, src/main/resources/assets/aerostone/models/block/big_wire_connector.json, src/main/resources/assets/aerostone/models/item/big_wire_connector.json, src/main/resources/assets/aerostone/textures/block/big_wire_connector.png, art/big_wire_connector.bbmodel, src/main/resources/data/aerostone/loot_table/blocks/big_wire_connector.json, src/main/resources/data/aerostone/recipe/big_wire_connector.json, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- Register `BIG_WIRE_CONNECTOR` (`new ConnectorBlock(ConnectorType.BIG, ...)`, same properties as the other connectors) and its item. Add it to `CONNECTOR_BE`'s valid blocks and to the creative tab after the receiver connector. Follow "Adding a block or item" in `docs/architecture.md`, with `relay_connector` as the pattern (six-facing blockstate, item model parented on the block model).
- The model is a distinct big-wire look that stays inside [6,0,6]-[10,8,10] and reaches y=8. Its texture is a new 16x16 PNG that is not a copy of an existing one. The source goes in `art/`.
- Recipe: shaped `[" B ", "TRT"]` (B copper_block, T terracotta, R aerostone:relay_connector), giving 1.
- Lang: `block.aerostone.big_wire_connector` is "Big Wire Connector".
- With Step 1's rule it takes no hanging wire yet; that is expected.
Done when: `nix develop -c ./gradlew test` and `grep -q 'ConnectorType.BIG' src/main/java/com/aerostone/Aerostone.java` and `test -f art/big_wire_connector.bbmodel` and `grep -q big_wire_connector src/main/resources/assets/aerostone/lang/en_us.json`
Status: done

## Step 3: The Big Wire Coil and long wires on the server
Files: src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/models/item/big_wire_coil.json, src/main/resources/assets/aerostone/textures/item/big_wire_coil_wire.png, art/big_wire_coil.bbmodel, src/main/resources/data/aerostone/recipe/big_wire_coil.json, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- `WireCoilItem` gains a `big` kind:
  - A big coil links with channel `MULTI`, has no colour component and keeps its plain name.
  - It passes `big = true` to `accepts`.
  - It rejects at `BIG_MAX_LENGTH = 400` with a new message `message.aerostone.wire.too_far_big` ("Too far: big wires reach 400 blocks").
  - Ordinary and multi coils keep their current behaviour.
  - Add `BIG_SNAP_LENGTH = 420` next to `SNAP_LENGTH`.
- Register `BIG_WIRE_COIL` and add it to the creative tab after the multi coil. It needs no tint handler.
- Its item model is `minecraft:item/generated` with layer0 `aerostone:item/wire_coil` and layer1 the new `big_wire_coil_wire` texture (16x16, not a copy). Keep a source in `art/` as `wire_coil` does.
- Recipe: shaped `["MMM", "MCM", "MMM"]` (M aerostone:multi_wire_coil, C copper_block), giving 1. Lang: `item.aerostone.big_wire_coil` is "Big Wire Coil".
- `ConnectorBlockEntity`:
  - Add `public int snapLength()`: `BIG_SNAP_LENGTH` for a BIG connector, otherwise `SNAP_LENGTH`. It is used by `serverTick`'s snap check and by `pick`'s range prefilter, and by the renderer in Step 5.
  - `cut` drops a Big Wire Coil from a BIG connector and keeps `WireCoilItem.coil(channel)` otherwise.
  - `cut` follows the drop rule from Decisions: drop only if the far end is loaded, or if this end's UUID is the lower one.
Done when: `nix develop -c ./gradlew test` and `grep -q 'BIG_SNAP_LENGTH' src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q too_far_big src/main/resources/assets/aerostone/lang/en_us.json` and `test -f src/main/resources/data/aerostone/recipe/big_wire_coil.json`
Status: done

## Step 4: Big connectors join block wires and relay blocks
Files: src/main/java/com/aerostone/WirePipeBlock.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, scripts/inworld-big-wire.sh
Do:
- `WirePipeBlock.joins`: a multi pipe or multi surface wire joins a BIG connector as it joins a RELAY. Coloured block wires already join any connector.
- `ConnectorBlockEntity.wires()`: a BIG connector whose base is a Signal Relay or Signal Reader Relay gets the same one-way hop to `receiversOn(base)` that a DISPATCHER gets.
- `receiversOn` also returns BIG connectors facing out of that base. That way the dispatchers on the block read the big network.
- Leave the asking connector out of its own hop: a self-edge would merge every channel of its block wires.
- `source()` and `read()` keep their behaviour (BIG is no source and its `signal` stays 0).
- Write `scripts/inworld-big-wire.sh` (executable). It must exit non-zero on any failed check. Pattern: the `sh -c` runClient/blockpilot harness in Step 3's `Done when` of `docs/plans/block-wire-joins.md`: start `runClient` in the background, `--wait-ready`, run one script, `quit`, fail on `/(ERROR|FATAL)]` in `run/logs/latest.log`. The script must cover:
  - A flat world. A bottom big connector at the lowest buildable y and a top big connector at y=319, offset about 100 blocks horizontally, so the centres are more than 384 and less than 400 apart.
  - Link the two by `data merge block` (`uuid`, `links:[{uuid, channel:16}]`) between `tick freeze` and `tick unfreeze`. Otherwise `serverTick` unlinks a half-written link before the other end is written.
  - After 40 ticks both ends still list the link.
  - Block wire path: emitter, dispatcher and a red pipe into the bottom big connector. A red pipe from the top big connector to a receiver connector reads the value, and a blue path at the top reads 0.
  - Relay path in each direction: a receiver on a Signal Relay reads a network, and the big connector on that relay carries it. At the other end, a dispatcher on the far big connector's Signal Relay feeds a receiver that then reads the value.
  - A multi wire pipe next to a big connector has that arm set.
  - Breaking one end with `setblock ... air destroy`: exactly one `aerostone:big_wire_coil` (count 1) drops, and the other end's `links` is empty.
Done when: `nix develop -c ./gradlew test` and `test -x scripts/inworld-big-wire.sh` and `scripts/inworld-big-wire.sh` (run with the Bash tool's 10-minute timeout, no dev client already running)
Status: done

## Step 5: Draw long wires
Files: src/main/java/com/aerostone/client/ConnectorRenderer.java, scripts/inworld-big-wire.sh
Do:
- `getRenderBoundingBox` inflates by `be.snapLength()`.
- Override `shouldRender` so a connector draws while the camera is within `snapLength() + getViewDistance()` of it. Otherwise a 384-block wire vanishes once its drawing end is 64 blocks away.
- Draw a BIG connector's wires with twice the ribbon half-width. Everything else is unchanged.
- Extend the script: before it breaks an end, it takes one screenshot of the big wire from near its top end, more than 64 blocks from the bottom end. Point the camera so the wire is in frame.
Done when: `nix develop -c ./gradlew test` and `grep -q shouldRender src/main/java/com/aerostone/client/ConnectorRenderer.java` and `scripts/inworld-big-wire.sh`
Status: done

## Step 6: Update the project map
Files: docs/architecture.md
Do:
- `ConnectorType` gains BIG and its rule.
- Add a "Big wire connector" entry under Current features, pointing to this plan, with its limits: no chunk loading, and it joins only big wires, block wires and the relay blocks.
- `snapLength()` replaces the bare `SNAP_LENGTH` mention in Known gaps.
- Mention `scripts/inworld-big-wire.sh`.
Done when: `grep -q big-wire-connector docs/architecture.md && grep -q snapLength docs/architecture.md` and `nix develop -c ./gradlew test`
Status: todo
