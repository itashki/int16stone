# Big Wire Connector as a reel stand
Goal: The Big Wire Connector becomes a stand for a big cable reel. The connector where a big wire was started carries a reel wound with that wire, and the far end stays a bare stand. Big wires run straight with no sag. When the distance between the two ends changes, the reel turns (paying out or winding in) and a reeling sound plays.
Decisions:
- Reel owner: each link records whether this end holds the reel, in a `Set<UUID> reels` on `ConnectorBlockEntity` kept apart from `links`, so the many readers of `links` stay untouched. It is saved and synced as `reel:1b` on that link's NBT entry. `WireCoilItem.useOn` gives the reel to the first-clicked end (`a`). Old saves and schematic-printed links (`resolvePending`) have no owner, so one `serverTick` rule covers both: when a big link has both ends loaded and neither end holds its reel, the lower-UUID end takes it. That means `CreateIntegration` and the open-wire format stay as they are. Shortcut: a printed wire may put the reel at the other end from the original.
- "The other stays empty" is read as a bare stand with no reel. This is the conservative reading. A connector with several big wires shows one reel if it owns any of them.
- Pending start: from the first click, the reel shows on the start connector, but only for the player holding the coil. The client already reads the held coil's `LINK_START` (as `WirePreview` does), so the server needs no new state. Other players see the reel once the wire is linked.
- Straight wires: `WireCoilItem.sag` gains the link's channel and returns 0 for `SignalNetwork.BIG`, so the renderer (`ribbon`, which `glow` and `ReaderHud` also use) and the server-side wire pick (`ConnectorBlockEntity.pick`) all agree from one change. Plain wires on a big connector keep their sag.
- Spin keeps no state: angle = (sum of the render-frame lengths of the big wires whose reel this end holds) / `REEL_RADIUS`. A longer wire turns the reel one way and a shorter wire turns it back, so the direction follows from the length. Each frame already moves the ends with Sable's `renderPose(partialTick)`, so the spin is smooth.
- Sound runs on the server, from the reel end's `serverTick`, which already measures every link each tick. Everyone nearby hears it, and no packet is needed. It reuses vanilla `SoundEvents.FISHING_BOBBER_RETRIEVE` (already the coil's "reel" sound), with a deadband and a minimum interval because sub-level physics jitters (see `SNAP_LENGTH`'s comment), and a pitch that shows the direction. It plays at `world(level, worldPosition)`, not at the plot position. A custom `.ogg` was ruled out: there is no audio asset to ship, and `sounds.json` would add work for little gain.
- Models: the stand is the static block model, and the reel is a second block model that the block entity renderer draws and spins. NeoForge loads extra models through `ModelEvent.RegisterAdditional` with `ModelResourceLocation.standalone(id)`, where `id` `int16stone:block/big_wire_reel` loads `models/block/big_wire_reel.json` (see `docs/notes.md`). The axle runs through the block centre, so the existing centre-to-centre wire ends still meet the reel. Both models are authored for `facing=up` with the axle along X, and the blockstate's rotation turns them.
- Ruled out (ultra): turning the reel to face its wire (it would need a new blockstate property shared with the plain connector), the reel shrinking as wire pays out, carrying the reel owner through schematics, and showing a pending reel to other players.
- Long wires: the client measures a reel link only while its far end is loaded on the client, so on a very long big wire the reel can sit still while the server's sound plays. That is accepted.
- Test: the play-or-not and pitch decision is a pure static helper in a new `Reel` class with a small JUnit test, because tests here only load pure classes. Everything else is Minecraft-bound and is checked in-world.
- Art: the textures come from `art/ReelTextures.java` (the `GateTextures` pattern). The `.bbmodel` sources come from Blockbench through MCP. If Blockbench is not reachable, hand-write the model JSON, skip the `.bbmodel`, and say so in the commit, as `docs/plans/portable-reader-wrench.md` did.
- Verification: the length of a wire only changes when an end sits on a Sable sub-level, so spin and sound are a human in-world check. The script covers reel ownership NBT, the models loading and a clean log.

## Step 1: Straight big wires
Files: src/main/java/com/int16stone/WireCoilItem.java, src/main/java/com/int16stone/client/ConnectorRenderer.java, src/main/java/com/int16stone/ConnectorBlockEntity.java
Do: Change `WireCoilItem.sag` to `sag(double t, double len, int channel)`, returning 0 when `channel == SignalNetwork.BIG` and the current curve otherwise. Pass the channel from `ConnectorRenderer.ribbon` (it already has it; the red preview's -1 keeps the curve, and the preview passes a zero `down` anyway) and from `ConnectorBlockEntity.pick` (the link's channel). This makes `ReaderHud`'s highlight of a big wire straight with no edit there. No other callers exist.
Done when: `nix develop -c ./gradlew test` and `grep -q 'sag(double t, double len, int channel)' src/main/java/com/int16stone/WireCoilItem.java`
Status: done

## Step 2: Reel ownership per link
Files: src/main/java/com/int16stone/ConnectorBlockEntity.java, src/main/java/com/int16stone/WireCoilItem.java
Do: Add `private final Set<UUID> reels` and these methods:
- `public void holdReel(UUID other)`, which marks it and calls `changed()` on a change.
- `public boolean holdsReel(UUID other)`.
- `public boolean holdsAnyReel()`, true if any big link here holds its reel.
Save the set as `reel` (boolean) on each link's compound in `saveAdditional`, and read it in `loadAdditional` (clear it with the other maps). Clear the entry in `unlink` and `cut`. In `WireCoilItem.useOn`, after both `link` calls, call `a.holdReel(b.uuid())` for a big channel only. In `serverTick`, for each BIG link whose far end is loaded and where neither end `holdsReel`, the end with the lower UUID calls `holdReel` (on the far end when the far end has the lower UUID; both ends tick, so either way is fine).
Done when: `nix develop -c ./gradlew test` and `grep -q 'holdsReel' src/main/java/com/int16stone/ConnectorBlockEntity.java` and `grep -q 'holdReel' src/main/java/com/int16stone/WireCoilItem.java`
Status: done

## Step 3: Reeling sound
Files: src/main/java/com/int16stone/ConnectorBlockEntity.java, src/main/java/com/int16stone/Reel.java, src/test/java/com/int16stone/ReelTest.java
Do: Add a pure `Reel` class (no Minecraft imports) with `static float pitch(double before, double now)`. It returns 0 for no sound: when `before` is NaN or `|now - before|` is within the deadband. Otherwise it returns a lower pitch for paying out (`now > before`) and a higher pitch for winding in. `ReelTest` covers the NaN case, the deadband, and both directions. In `serverTick`, at an end that holds a reel, sum the lengths it already measures for its big reel links. Keep the previous tick's sum and a cooldown in transient (unsaved) fields. When `Reel.pitch` returns a non-zero value (deadband about 0.02 blocks per tick) and the cooldown has run out (about 4 ticks), play `FISHING_BOBBER_RETRIEVE` (`SoundSource.BLOCKS`) at `world(level, worldPosition)`. Use that pitch. Play nothing on the first measurement after load (the previous sum starts as NaN), and nothing when the set of measured reel links changes (a link was added or removed, or a far end loaded or unloaded): just re-base the sum. That way linking, cutting and chunk loading stay silent.
Done when: `nix develop -c ./gradlew test --tests com.int16stone.ReelTest` and `nix develop -c ./gradlew test` and `grep -q 'FISHING_BOBBER_RETRIEVE' src/main/java/com/int16stone/ConnectorBlockEntity.java`
Status: todo

## Step 4: Stand and reel models
Files: src/main/resources/assets/int16stone/models/block/big_wire_connector.json, src/main/resources/assets/int16stone/models/block/big_wire_reel.json, src/main/resources/assets/int16stone/textures/block/big_wire_connector.png, src/main/resources/assets/int16stone/textures/block/big_wire_reel.png, art/big_wire_connector.bbmodel, art/big_wire_reel.bbmodel, art/ReelTextures.java, src/main/java/com/int16stone/ConnectorBlock.java
Do: Rework `big_wire_connector` into a reel stand (base plate, two uprights, a bare axle) and add `big_wire_reel`: two round-ish flanges and a core wound with wire that reads as the big wire (it draws in all 16 colours). Both models are authored for `facing=up`. The axle runs along X through the block centre (8,8,8), and the reel is centred on that axle with radius at most 7 px so it fits inside the stand. Keep the item model parented to the stand, and keep the GUI display transform sensible. Draw the 16x16 textures with `art/ReelTextures.java` in the style of `art/GateTextures.java`. Make the models in Blockbench through MCP, and keep the `.bbmodel` sources in `art/`. If Blockbench is not reachable, hand-write the JSON, skip the `.bbmodel` files, and say so in the commit. Give big connectors their own `VoxelShape` per `FACING` covering the stand (the plain connector's shapes stay as they are). The blockstate file does not change.
Done when: `nix develop -c ./gradlew test` and `test -f src/main/resources/assets/int16stone/models/block/big_wire_reel.json` and `test -f src/main/resources/assets/int16stone/textures/block/big_wire_reel.png` and `python3 -I -c 'import json,sys; [json.load(open(f)) for f in sys.argv[1:]]' src/main/resources/assets/int16stone/models/block/big_wire_connector.json src/main/resources/assets/int16stone/models/block/big_wire_reel.json`
Status: todo

## Step 5: Draw and spin the reel
Files: src/main/java/com/int16stone/client/Int16stoneClient.java, src/main/java/com/int16stone/client/ConnectorRenderer.java
Do: Keep the reel's `ModelResourceLocation` constant in `ConnectorRenderer` (`REEL_MODEL`). Register it with `ModelResourceLocation.standalone(int16stone:block/big_wire_reel)` in `ModelEvent.RegisterAdditional` (mod bus, client only). In `ConnectorRenderer.render`, draw that model on a big connector when it `holdsAnyReel()`, or when the local player holds a big coil whose `LINK_START` is this connector's dimension and position. Apply the same rotation per `FACING` as `blockstates/big_wire_connector.json`, then rotate about the axle (X through the block centre, in model space) by `angle = sum of reel-link lengths / REEL_RADIUS`, where `REEL_RADIUS` is the wound core's radius in blocks. A pending reel has no links and so sits still. Measure the reel links' lengths in this loop's render frame. That means the per-link far-end computation must run for every link, not just the lower-UUID ones: only the wire drawing keeps the `uuid.compareTo(id) >= 0` skip, or the reel would spin on only half of the wires. Use the block atlas with a cutout render type and the given `packedLight`.
Done when: `nix develop -c ./gradlew test` and `grep -q 'RegisterAdditional' src/main/java/com/int16stone/client/Int16stoneClient.java` and `grep -q 'REEL_MODEL' src/main/java/com/int16stone/client/ConnectorRenderer.java`
Status: todo

## Step 6: In-world check and docs
Files: scripts/inworld-reel.sh, docs/architecture.md
Do: Write `scripts/inworld-reel.sh`, modelled on `scripts/inworld-wires.sh` (it starts the client, uses a fresh flat world `int16stone-reel`, and exits non-zero on any failed check). It must cover the following:
- Place two big connectors on stone about 6 blocks apart.
- Place a second pair whose start end is wall-mounted (`setblock ... int16stone:big_wire_connector[facing=north]` on the side of a stone block), so the screenshot also shows a reel that is not facing up.
- Give a `big_wire_coil`, select it and `use` it on A (`docs/notes.md` has the Blockpilot `use` syntax).
- Take a screenshot into `build/` (A should show the pending reel, B the bare stand), then `use` it on B. Link the wall pair the same way.
- Assert that each start end has `links[{reel:1b}]` and that each far end has a link but no `reel:1b`.
- Take a final screenshot into `build/` for a human to look at.
- End with the same clean-log check, which catches a missing reel model or texture warning.

In `docs/architecture.md`, update the Big Wire Connector entries (the feature line and the `ConnectorBlockEntity`/`ConnectorRenderer` mentions) to cover: the reel owner set, straight big wires, the standalone reel model, the server-side reeling sound, and this plan. Spin and sound on a moving Sable sub-level remain a manual check, so say that in the script's header comment.
Done when: `sh scripts/inworld-reel.sh`
Status: todo
