# Universal connector and int16 channel signals
Goal: Replace the Dispatcher, Relay, Receiver and Big Wire connectors with one `connector` whose role comes from the block it sits on, and make every signal a per-channel int16 (-32768..32767) or "no signal", where the biggest value on a channel wins. Remove the Signal Relay and Signal Reader Relay blocks, keep the Signal Emitter (all channels, all sides) and add the Reader, which shows all 16 channels.
Decisions:
- The connector's role depends on its base block (`base()`, the block it is mounted on). If the base is the Signal Emitter, the connector is a source: the emitter's value goes on all 16 channels. If the base is any other block whose registry namespace is `aerostone` (Reader, Decoder, Signal Gearbox), the connector is a receiver. Any other base makes it a plain relay. Every connector is also a node of the wire graph, so each one relays every channel on to its other wires. This rule is the user's own wording ("a special block from this mod"). It needs no code in the receiver blocks, and core code never touches the `create/` package, which must not load without Create.
- Side-awareness is per block, not per face, because no block has mixed sides. The emitter always emits on all 16 channels, so a source gives one value per node, not one per channel. Skipped: per-face rules and per-channel emitters.
- Signal values are plain `int`s holding int16 values, with the sentinel `SignalNetwork.NONE = Integer.MIN_VALUE` for "no signal". The sentinel is below every real value, so plain `Math.max` gives "biggest wins" and "anything beats none".
- The search stays server-side and pull-based, as it is now. Only receiver connectors search, once per tick, and they store `int[16]` signals that are synced to the client, because the Reader renders them on the client and the emitter entity is not synced. Relay and source connectors hold all-NONE and do not search.
- The channels go one way: a wire of colour c carries channel c, and multi and big wires carry all 16. A connector joins all of its wires on each channel. Relay blocks and their ANY/SAME hops are removed. Nothing hops between connectors through a block. The Reader takes the max per channel over the connectors on its sides, but it does not pass signals from one side to another.
- The emitter always emits a number (default 0). Its menu data slot syncs as a short, which fits int16 exactly but leaves no room for a "no signal" value (see `docs/notes.md`, Menu sync).
- Conservative choices for things the user did not mention:
  - The Big Wire Coil stays. It now joins any two connectors. "Big" becomes a per-wire property: the channel value `SignalNetwork.BIG = 17`, carried like MULTI.
  - The Signal Decoder stays. It outputs the max over the channels, clamped to redstone 0-15. No signal gives 0. The old `/16` scaling is dropped because it overflows `POWER` once values are int16.
  - The Signal Gearbox stays. It reads the max over the channels, and no signal counts as 0. `GearboxSpeed` is unchanged, so negative values clamp to 1 RPM rather than reversing.
- Two connectors on the same plain block are not joined, because the relay blocks that used to join them are removed. To bridge them, wire them together.
- Any connector takes any number of wires of any kind. The only refusals are a wire to itself, a duplicate wire and a wire across dimensions. `ConnectorType` and its wiring rules are deleted.
- New ids are `connector` and `reader`, as the user named them. The block entity type id `connector` stays. Existing worlds lose their old connectors, relays and reader relays (missing registry entries become air). There is no migration because nobody asked for one.

## Step 1: Per-channel int16 network
Files: src/main/java/com/aerostone/SignalNetwork.java, src/test/java/com/aerostone/SignalNetworkTest.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/SignalDecoderBlock.java, src/main/java/com/aerostone/create/SignalGearboxBlock.java, src/main/java/com/aerostone/create/SignalGearboxBlockEntity.java, src/main/java/com/aerostone/client/ReaderRelayRenderer.java
Do:
- Rewrite `SignalNetwork` with these constants: `NONE = Integer.MIN_VALUE`, `MIN_SIGNAL = Short.MIN_VALUE`, `MAX_SIGNAL = Short.MAX_VALUE`, `CHANNELS = 16`, `MULTI = 16`, `BIG = 17`. Keep `record Wire<T>(T to, int channel)`. Delete `ANY`, `SAME` and `maxSignal`.
- Add `static <T> int[] signals(T start, Function<T, ? extends Collection<Wire<T>>> wires, ToIntFunction<T> source)`. It returns `int[CHANNELS]`. Entry k is the max of `source` over every node reachable from `start` (start included) along wires whose channel is k, MULTI or BIG. A non-source returns NONE, and so does a channel with no source.
- Add `static int max(int[] signals)`: the largest entry, or NONE if every entry is NONE.
- Rewrite the tests to cover:
  - a negative-only channel
  - an empty channel (NONE)
  - 0 beating -5, and -5 beating NONE
  - a coloured wire carrying only its own channel
  - MULTI and BIG carrying every channel
  - the max of two sources on one channel
  - a relay chain, and a cycle
- `ConnectorBlockEntity`:
  - Replace `signal` with `int[] signals` (all NONE) and the accessor `int[] signals()`.
  - Store it as the int array tag `signals`. On load, an array of the wrong length gives all NONE, and each other value stays NONE or is clamped to MIN..MAX.
  - Receivers still search by type in this step, and dispatchers on emitters are the sources. On a change (`Arrays.equals`), keep the current `changed()` and neighbour update.
  - Drop the relay-block hops from `wires()`. The relay blocks become plain blocks until Step 5.
  - `read(level, base)` now returns `int[CHANNELS]`, the max per channel over the receivers on `base`.
- Decoder: power = clamp(`max(read)`, 0, 15), with NONE giving 0.
- Gearbox block and entity: pass `max(read)` (NONE gives 0) where they now pass `read`.
- Reader relay renderer: interim, show `max(read)`, or `-` for NONE.
Done when: `nix develop -c ./gradlew test` and `! grep -qE "maxSignal|SignalNetwork.ANY|SignalNetwork.SAME" -r src/main/java`
Status: done

## Step 2: Emitter takes the full int16 range
Files: src/main/java/com/aerostone/SignalEmitterBlockEntity.java, src/main/java/com/aerostone/SignalEmitterBlock.java, src/main/java/com/aerostone/SignalMenu.java, src/main/java/com/aerostone/client/SignalScreen.java
Do:
- The emitter value is MIN_SIGNAL..MAX_SIGNAL (default 0). It is clamped on load, and `clickMenuButton` accepts exactly that range (negative button ids arrive intact, see `docs/notes.md`).
- The screen's box accepts an optional leading `-` and up to 5 digits. It sends the value clamped to the range, and sends nothing for an empty box or a lone `-`.
- Update the "0-255" javadoc.
Done when: `nix develop -c ./gradlew test` and `grep -q "MIN_SIGNAL" src/main/java/com/aerostone/SignalMenu.java`
Status: done

## Step 3: One universal connector (code)
Files: src/main/java/com/aerostone/ConnectorType.java (delete), src/test/java/com/aerostone/ConnectorTypeTest.java (delete), src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/client/ConnectorRenderer.java
Do:
- `ConnectorBlock` has no type. `Aerostone` registers one block and item, `CONNECTOR` / `CONNECTOR_ITEM` with id `connector`, in place of the four old ones. `CONNECTOR_BE` (id unchanged) is valid for that block only. The creative tab lists the one connector.
- Roles come from the base block, as in Decisions. The search's source is the emitter's value when a node's base is the Signal Emitter, and NONE otherwise. Only connectors whose base is a non-emitter `aerostone` block search, store signals and update their neighbours. All others keep all-NONE signals. `read(level, base)` takes every connector mounted on `base`.
- `WireCoilItem` drops the `accepts` checks. Its channel is BIG for the big coil, MULTI for the multi coil, or the dye id otherwise.
- Wire properties are per link:
  - the snap length in `serverTick`: `BIG_SNAP_LENGTH` for a BIG link, `SNAP_LENGTH` otherwise
  - the coil `cut()` drops: `WireCoilItem.coil(channel)` returns the big coil for BIG
  - the dye guard in `useOnWire`: channels at or above MULTI take no dye
  - the load clamp: 0..BIG
- `snapLength()` (used by `pick` and the renderer's culling) becomes the connector's longest link limit: `BIG_SNAP_LENGTH` if it has any BIG link.
- Renderer: a BIG link draws at double width and cycles colours like MULTI.
Done when: `nix develop -c ./gradlew test` and `test ! -e src/main/java/com/aerostone/ConnectorType.java` and `! grep -rqE "ConnectorType|DISPATCHER|RECEIVER_CONNECTOR|RELAY_CONNECTOR|BIG_WIRE_CONNECTOR" src/main/java src/test/java`
Status: done

## Step 4: Connector assets
Files: src/main/resources/assets/aerostone/{blockstates,models/block,models/item,textures/block}/, src/main/resources/data/aerostone/{loot_table/blocks,recipe}/, src/main/resources/assets/aerostone/lang/en_us.json, art/
Do:
- Make the `connector` assets by renaming the `relay_connector` ones (blockstate, block and item models, texture, loot table, recipe, `art/*.bbmodel`) and updating every id and texture reference inside them.
- Delete every file for `dispatcher_connector`, `receiver_connector` and `big_wire_connector`. That includes the `big_wire_connector` recipe, which uses `relay_connector`.
- Lang: drop the four old connector names and add `block.aerostone.connector` "Connector". Keep the big wire coil and its messages.
Done when: `nix develop -c ./gradlew test` and `test -z "$(find src art -name '*dispatcher_connector*' -o -name '*receiver_connector*' -o -name '*relay_connector*' -o -name '*big_wire_connector*')"` and `! grep -rqE "dispatcher_connector|receiver_connector|relay_connector|big_wire_connector" src art` and `python3 -m json.tool src/main/resources/assets/aerostone/lang/en_us.json > /dev/null`
Status: todo

## Step 5: Remove the Signal Relay, rename the reader relay to Reader
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/SignalReaderRelayBlock.java -> ReaderBlock.java, src/main/java/com/aerostone/SignalReaderRelayBlockEntity.java -> ReaderBlockEntity.java, src/main/java/com/aerostone/client/ReaderRelayRenderer.java -> ReaderRenderer.java, src/main/java/com/aerostone/client/AerostoneClient.java, resources and art for `signal_relay` and `signal_reader_relay`, lang
Do:
- Delete the `signal_relay` block, its item, its tab entry and all of its resources (blockstate, models, `signal_relay_side` texture, loot table, recipe, lang entry, art).
- Rename the reader relay to `reader`:
  - Java holders: `READER`, `READER_ITEM`, `READER_BE`, with ids `reader`.
  - Classes: `ReaderBlock`, `ReaderBlockEntity`, `ReaderRenderer`.
  - Resources renamed: blockstate, models, `reader_top`/`reader_side` textures, loot table, recipe, art. Update the references inside them.
  - Lang: `block.aerostone.reader` "Reader".
- The Reader's javadoc says it is a receiver on all sides. It no longer relays.
- The resource work is only renames and deletes (with `git mv`/`git rm`); the only Java changes are the class renames, the holders and the removed registration.
Done when: `nix develop -c ./gradlew test` and `! grep -rqiE "signal_relay|reader_relay|ReaderRelay|SIGNAL_RELAY" src art`
Status: todo

## Step 6: Reader shows all 16 channels
Files: src/main/java/com/aerostone/client/ReaderRenderer.java
Do:
- On each of the four horizontal faces, draw two columns of eight rows: channels 0-7 top to bottom in the left column (face px 0-6) and channels 8-15 in the right column (px 10-16). This keeps clear of a connector post mounted at the centre of the face, which covers px 6-10.
- Each cell shows that channel's value from `read(level, pos)` in its dye's text colour. A NONE cell stays blank, so 0 looks different from no signal.
- A cell must fit `-32768`, and the dark channels (black, gray, brown) must stay readable on the face, for example with outlined or glowing text.
Done when: `nix develop -c ./gradlew test` and `grep -q "CHANNELS" src/main/java/com/aerostone/client/ReaderRenderer.java`
Status: todo

## Step 7: In-world check for the new signal model
Files: scripts/inworld-big-wire.sh -> scripts/inworld-signal.sh
Do:
- Rewrite the script, renamed, for the new blocks. Keep its launch, freeze and `data merge` link setup and its log WARN/ERROR gate.
- It must cover this path: an emitter at -1234 with a connector on it, a red (14) wire to a connector on stone (relay), a big wire (channel 17) of about 396 blocks to a far connector on stone, and a red wire to a connector on a Reader.
- It must check that:
  - the Reader's connector has `signals` entry 14 = -1234 and another entry = NONE (-2147483648)
  - a second connector on another side of the same Reader, fed 500 on red from a second emitter, holds 500
  - a screenshot of the Reader is taken. The builder opens it and confirms that the red cell (channel 14, right column) shows the expected number and that the empty cells are blank
  - breaking a big-wire end drops exactly one big wire coil and clears the far link
- Check the array syntax in the game first. For example, `execute store result score` from `data get block ... signals[14]` then `if score ... matches`.
Done when: `nix develop -c ./gradlew test` and `test ! -e scripts/inworld-big-wire.sh` and `scripts/inworld-signal.sh` (Bash tool 10-minute timeout, no dev client already running)
Status: todo

## Step 8: Update the architecture map
Files: docs/architecture.md
Do:
- Describe:
  - the one connector and its roles by base block
  - `SignalNetwork.signals`/`NONE`/`MULTI`/`BIG` and int16 values
  - the per-link big wire
  - Emitter, Reader, Decoder and Gearbox as they now behave
  - `scripts/inworld-signal.sh`
- Remove the Dispatcher, Relay, Receiver and Big Wire connectors, the relay blocks, `ConnectorType`, ANY/SAME and 0-255.
- Point to this plan.
Done when: `nix develop -c ./gradlew test` and `! grep -qE "Dispatcher|Reader Relay|Signal Relay|ConnectorType|ANY|SAME|inworld-big-wire" docs/architecture.md`
Status: todo
