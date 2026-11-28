# Signal Emitter, relays, decoder, wire cutter and live wire colours
Goal: The signal range becomes 0-255, the Signal Transmitter is renamed Signal Emitter, and the Signal Receiver becomes the Signal Reader Relay, which passes what its receiver connectors read on to the dispatcher connectors mounted on it and shows the number on its sides instead of in the action bar. Add a Signal Relay that does the same without the number, a Signal Decoder that outputs the signal as 0-15 redstone, and a Wire Cutter that cuts a connector's wires. Wires are drawn black at 0 and get redder as their signal rises.
Decisions:
- Reading the request:
  - "emmiter" means Emitter and "reaader" means reader.
  - The devices keep the existing `Signal X` naming:
    - Signal Emitter: `signal_emitter`
    - Signal Reader Relay: `signal_reader_relay`
    - Signal Relay: `signal_relay`
    - Signal Decoder: `signal_decoder`
    - the item Wire Cutter: `wire_cutter`
  - "Rename receiver" means the Signal Receiver block. The receiver connector keeps its name: `receiver_connector`, `RECEIVER_CONNECTOR`, `ConnectorType.RECEIVER` and "Receiver Connector" stay.
  - The new Signal Relay block is not the Relay Connector (`relay_connector`, `ConnectorType.RELAY`), which doesn't change.
  - "Any connected dispatcher connectors" means the dispatcher connectors mounted on the reader relay. Dispatchers wired to its receiver connector are already in that network, so reading it that way would change nothing.
  - The reader relay's right-click action-bar readout goes away. The number on the block replaces it.
- Range:
  - `SignalNetwork.MAX_SIGNAL = 255` is the whole range change. The GUI cap, the menu's range check and the wire colour all use it. 256 values split evenly into 16 redstone levels.
  - Values read from NBT (old worlds, `/data`) are clamped to 0-255 where they load, in both the emitter and the connector. Nothing downstream then sees an out-of-range value; a decoder power above 15 would crash the server.
- Rename:
  - Ids, classes, registry fields, assets, data and the `art/` sources all move to the new names: `git mv` first, then text replacement, as the connector split did.
  - No registry alias, because the mod is unreleased. Old dev worlds lose their transmitters and receivers, and every check uses a fresh world.
  - `docs/plans/` keeps the old names as history.
- How a signal travels:
  - Why it changes: the old receiver searched once per right-click, but the decoder, the number and the wire colour all need a live value.
  - So each connector, in its existing server tick, runs `SignalNetwork.maxSignal` from itself and keeps the result in a new `signal` field. The field is saved and synced through the existing update tag. `changed()` runs only when the value changes.
  - Only a dispatcher on an emitter is a source.
  - A relay is one extra one-way edge in the same search: a dispatcher whose base block is a Signal Relay or Signal Reader Relay also reaches the receiver connectors mounted on that block. Those receivers don't reach back, so a relay carries its input network's value into its output networks and never the other way.
  - The search never reads another connector's stored `signal`. Every value comes from emitters through a fresh search, so a loop of relays drops to 0 with its emitters instead of latching. The in-world bench builds such a loop.
  - Every block or block-entity lookup in the search (a base block and its six neighbours) is guarded by `level.isLoaded`. On the server, a lookup in an unloaded chunk loads that chunk.
  - `shortcut:` every connector searches its whole network every tick. That is fine for small builds; share one search per network if big builds lag.
  - A connector whose value changes updates its neighbours, so the block it sits on (a decoder) re-reads it at once, as redstone does.
- Devices:
  - Signal Relay: a plain `Block` with no class of its own. All of its behaviour lives in the search.
  - Signal Reader Relay: the relay plus the number.
    - A block entity renderer needs a block entity, so the reader relay gets an empty `SignalReaderRelayBlockEntity`.
    - The renderer reads the client copies of its receiver connectors' values (`ConnectorBlockEntity.read`), so nothing new is synced.
    - It draws the number with the game font, full-bright like a display, on the four sides. The number sits in the band above each face's centre, where a connector mounted mid-face can't hide it.
  - Signal Decoder: vanilla `BlockStateProperties.POWER` (0-15), like the target block, with no block entity.
    - `neighborChanged` sets `POWER = read / 16`, and the block emits that as weak power on every side, as the target block and the daylight detector do.
    - 0-15 gives 0, 128 gives 8, and 240-255 gives 15.
  - Wire Cutter: right-click a connector to cut all of its wires.
    - Each wire gives its coil back, as breaking a connector does. That code moves from `ConnectorBlock.onRemove` into `ConnectorBlockEntity.cutWires()`, which both use.
    - Stack size 1, no durability.
  - Wire colour: red = signal / 255, with green and blue at 0. Black at 0, pure red at 255.
- Recipes: shaped, category redstone, 1 per craft. None of them clashes with vanilla or with the mod's other recipes.
  - Signal Relay: `["SSS", "RCR", "SSS"]` (S stone, R redstone, C copper ingot). It is the reader relay's recipe without the glass.
  - Signal Decoder: `["SSS", "RQR", "SSS"]`, Q = comparator.
  - Wire Cutter: `["I I", " I ", "K K"]` (I iron ingot, K stick).
- Art: only three new textures.
  - The relay and the decoder take their receiver connector on top, so they reuse `signal_reader_relay_top` as their `end`. Each gets one new side texture.
  - The cutter gets an item texture.
  - The Blockbench workflow, rules and style are the "Art" section of `docs/plans/connector-types.md`.
- Verification:
  - JUnit covers the one-way relay hop on `SignalNetwork`. Everything else depends on Minecraft and is checked in a world.
  - In-world checks use Blockpilot's shell client `run/blockpilot/blockpilot`, as in `docs/plans/connector-types.md`:
    - A script is `cmd; cmd`. The client exits 0 only if every step answered ok.
    - `server execute if/unless …` fails its step when its test fails.
    - `help <command>` documents any command, and the `blockpilot` MCP tools do the same things interactively.
  - What the checks assert:
    - signals, on the connectors' `signal` NBT (`server execute if data block <pos> {signal:200}`)
    - decoder power, on its blockstate
    - wires, on `links`
  - Every run uses the fresh world `aerostone-signals` and fails on any ERROR or FATAL line in the fresh log. The last step also fails on any WARN that names an aerostone resource.
  - The bench (Steps 2 and 7), relative to the player's block after `server tp @p 0.5 ~ 0.5`:
    - emitter A at `~1 ~-1 ~` (200), with a dispatcher on top at `~1 ~ ~`
    - Signal Relay at `~-1 ~ ~-1`, with a receiver on top at `~-1 ~1 ~-1` and a dispatcher on its east face at `~ ~ ~-1`
    - Signal Reader Relay at `~-1 ~ ~1`, with a receiver on top at `~-1 ~1 ~1` and a dispatcher on its east face at `~ ~ ~1`
    - an end receiver at `~ ~ ~2`. In Step 7 it sits on a Signal Decoder, with a redstone lamp at `~ ~-1 ~3`.
    - emitter B at `~3 ~-1 ~1` (250), with a dispatcher at `~3 ~ ~1`
    - wires: A to the relay's receiver, the relay's dispatcher to the reader relay's receiver, the reader relay's dispatcher to the end receiver, and B to the relay's dispatcher. Then a loop: the reader relay's dispatcher to A's dispatcher.
  - A connector that gets cut sits 3 blocks from the player on x. `Containers.dropItemStack` sets no pickup delay, so a creative player standing closer would pick up the coil before the check sees it.
  - Run each in-world `Done when` with the Bash tool's 10-minute timeout. Close any running dev client first, and don't touch the game window. `build/inworld.out` names a failing step.
  - `/work` runs the full build once, after the last step.
- Not built (not asked):
  - a number on the Signal Relay or the decoder, or on top faces
  - signal loss over distance or per relay hop
  - cutting one wire by aiming at it, and cutter durability or sounds
  - strong redstone power, and a decoder model that lights up
  - recolouring the wire coil item, which stays dark red
  - a registry alias for old saves
  - one shared search per network (see the shortcut)

## Step 1: Rename to Signal Emitter and Signal Reader Relay, and set the range to 0-255
Files: src/main/java/com/aerostone/SignalEmitterBlock.java, src/main/java/com/aerostone/SignalEmitterBlockEntity.java, src/main/java/com/aerostone/SignalReaderRelayBlock.java, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/SignalMenu.java, src/main/java/com/aerostone/ConnectorType.java, src/main/java/com/aerostone/SignalNetwork.java, src/main/resources/assets/aerostone/blockstates/signal_emitter.json, src/main/resources/assets/aerostone/blockstates/signal_reader_relay.json, src/main/resources/assets/aerostone/models/block/signal_emitter.json, src/main/resources/assets/aerostone/models/block/signal_reader_relay.json, src/main/resources/assets/aerostone/models/item/signal_emitter.json, src/main/resources/assets/aerostone/models/item/signal_reader_relay.json, src/main/resources/assets/aerostone/textures/block/signal_emitter_side.png, src/main/resources/assets/aerostone/textures/block/signal_emitter_top.png, src/main/resources/assets/aerostone/textures/block/signal_reader_relay_side.png, src/main/resources/assets/aerostone/textures/block/signal_reader_relay_top.png, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/recipe/signal_emitter.json, src/main/resources/data/aerostone/recipe/signal_reader_relay.json, src/main/resources/data/aerostone/loot_table/blocks/signal_emitter.json, src/main/resources/data/aerostone/loot_table/blocks/signal_reader_relay.json, art/signal_emitter.bbmodel, art/signal_reader_relay.bbmodel (each signal_emitter or signal_reader_relay path, and each renamed class, is a git mv from its transmitter or receiver name)
Do:
- `git mv` keeps the history:
  - Java in `src/main/java/com/aerostone/`:
    - `SignalTransmitterBlock.java` to `SignalEmitterBlock.java`
    - `SignalTransmitterBlockEntity.java` to `SignalEmitterBlockEntity.java`
    - `SignalReceiverBlock.java` to `SignalReaderRelayBlock.java`
  - JSON: in `assets/aerostone/blockstates/`, `assets/aerostone/models/block/`, `assets/aerostone/models/item/`, `data/aerostone/recipe/` and `data/aerostone/loot_table/blocks/` (all under `src/main/resources/`), `signal_transmitter.json` becomes `signal_emitter.json` and `signal_receiver.json` becomes `signal_reader_relay.json`.
  - Textures in `assets/aerostone/textures/block/`:
    - `signal_transmitter_side.png` and `signal_transmitter_top.png` become `signal_emitter_side.png` and `signal_emitter_top.png`.
    - `signal_receiver_side.png` and `signal_receiver_top.png` become `signal_reader_relay_side.png` and `signal_reader_relay_top.png`.
  - Art: `art/signal_transmitter.bbmodel` becomes `art/signal_emitter.bbmodel`, and `art/signal_receiver.bbmodel` becomes `art/signal_reader_relay.bbmodel`.
- Then, in every file under `src/` and `art/` (not `docs/`), make exactly these replacements, in this order:
  1. `SignalTransmitter` to `SignalEmitter`, `SIGNAL_TRANSMITTER` to `SIGNAL_EMITTER`, `signal_transmitter` to `signal_emitter`, and `Signal Transmitter` to `Signal Emitter`. Then any remaining `transmitter` (comments) becomes `emitter`.
  2. `SignalReceiver` to `SignalReaderRelay`, `SIGNAL_RECEIVER` to `SIGNAL_READER_RELAY`, `signal_receiver` to `signal_reader_relay`, and `Signal Receiver` to `Signal Reader Relay`.
  - Nothing else. Never replace a bare `receiver` or `RECEIVER`, because the receiver connector keeps its name.
  - These replacements cover:
    - the block, item and block entity ids, and the registry fields
    - `SignalMenu.stillValid`
    - the lang keys and names
    - recipe results, and loot entry names and `random_sequence`s
    - model and texture references
    - the `.bbmodel` project and texture names. Their PNG data is base64, which has no `_`, so only names match.
- `SignalNetwork.MAX_SIGNAL = 255`. The emitter's class comment says 0-255.
- `SignalEmitterBlockEntity.loadAdditional` uses `signal = Mth.clamp(tag.getInt("signal"), 0, SignalNetwork.MAX_SIGNAL)`, with the comment: NBT can come from an old world or `/data`, so keep it in range.
- Behaviour is otherwise unchanged: the reader relay still answers right-clicks until Step 2.
Done when: `nix develop -c ./gradlew test` and `! grep -rqi transmitter src art` and `! grep -rqE 'signal_receiver|SignalReceiver|SIGNAL_RECEIVER|Signal Receiver' src art` and `grep -q 'ConnectorType.RECEIVER' src/main/java/com/aerostone/Aerostone.java` and `grep -q 'MAX_SIGNAL = 255;' src/main/java/com/aerostone/SignalNetwork.java` and `grep -q 'clamp(tag.getInt("signal")' src/main/java/com/aerostone/SignalEmitterBlockEntity.java` and `python3 -c 'import json,glob,os,re; A="src/main/resources/assets/aerostone/"; D="src/main/resources/data/aerostone/"; P=lambda r,k,e: A+k+"/"+r.split(":",1)[1]+e; [os.path.isfile(P(v["model"],"models",".json")) or exit("missing model %s in %s" % (v["model"],f)) for f in glob.glob(A+"blockstates/*.json") for v in json.load(open(f))["variants"].values() if v["model"].startswith("aerostone:")]; ms={f: json.load(open(f)) for f in glob.glob(A+"models/**/*.json",recursive=True)}; [os.path.isfile(P(m["parent"],"models",".json")) or exit("missing parent of "+f) for f,m in ms.items() if m.get("parent","").startswith("aerostone:")]; [os.path.isfile(P(t,"textures",".png")) or exit("missing texture %s in %s" % (t,f)) for f,m in ms.items() for t in m.get("textures",{}).values() if t.startswith("aerostone:")]; s=open("src/main/java/com/aerostone/Aerostone.java").read(); bs=re.findall(r"BLOCKS\.register\(\"(\w+)\"",s); its=re.findall(r"ITEMS\.register\(\"(\w+)\"",s); L=json.load(open(A+"lang/en_us.json")); ls=lambda d: sorted(f.rsplit("/",1)[1][:-5] for f in glob.glob(D+d+"/*.json")); assert ls("loot_table/blocks")==sorted(bs), (ls("loot_table/blocks"),bs); assert ls("recipe")==sorted(its), (ls("recipe"),its); assert all(json.load(open(D+"loot_table/blocks/"+b+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+b for b in bs); assert all(json.load(open(D+"recipe/"+i+".json"))["result"]["id"]=="aerostone:"+i for i in its); n=sorted(k.split(".",2)[2] for k in L if k.split(".")[0] in ("block","item")); assert n==sorted(its), (n,its); assert all(("block." if i in bs else "item.")+"aerostone."+i in L for i in its); assert s.count("event.accept(")==len(its), "an item is missing from the creative tab"'` and `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); it=lambda i: i.startswith("wire_"); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if it(i) else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if not it(i)); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' signal_emitter signal_reader_relay`
Status: done

## Step 2: Connectors carry their network's signal, and relays pass it on one way
Files: src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/SignalReaderRelayBlock.java, src/main/java/com/aerostone/ConnectorType.java, src/main/java/com/aerostone/Aerostone.java, src/test/java/com/aerostone/SignalNetworkTest.java, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/recipe/signal_relay.json, src/main/resources/data/aerostone/loot_table/blocks/signal_relay.json
Do:
- `ConnectorBlockEntity`:
  - Add `private int signal` with a `public int signal()` getter.
    - `saveAdditional` writes it as "signal". That also syncs it, because the update tag is the saved tag.
    - `loadAdditional` reads it as `Mth.clamp(tag.getInt("signal"), 0, SignalNetwork.MAX_SIGNAL)`.
  - Move the search out of `SignalReaderRelayBlock` into private helpers here:
    - `base()`: `worldPosition.relative(getBlockState().getValue(ConnectorBlock.FACING).getOpposite())`.
    - `source()`: a DISPATCHER whose loaded base holds a `SignalEmitterBlockEntity` gives that emitter's `signal()`. Anything else gives 0.
    - `reach()`: the loaded far ends of `links`, found through `find` with nulls dropped. Keep the unloaded-parts `shortcut:` comment.
      - For a DISPATCHER whose loaded base block `is` `Aerostone.SIGNAL_RELAY` or `Aerostone.SIGNAL_READER_RELAY`, also add `receiversOn(level, base())`.
      - Comment: the relay hop goes one way; those receivers don't reach back.
    - `static receiversOn(Level level, BlockPos base)`: for each `Direction d`, take the connector at `c = base.relative(d)` when `level.isLoaded(c)`, its block entity is a `ConnectorBlockEntity` of type RECEIVER, and its FACING is `d`.
  - `public static int read(Level level, BlockPos base)` returns the highest `signal()` among `receiversOn(level, base)`, or 0. Javadoc: what a reader relay shows and a decoder turns into redstone.
  - At the end of `serverTick`, compute `int s = SignalNetwork.maxSignal(this, ConnectorBlockEntity::reach, ConnectorBlockEntity::source)`.
    - If `s != signal`: store it, call `changed()`, then call `level.updateNeighborsAt(worldPosition, getBlockState().getBlock())`.
    - Comment the neighbour update: it lets the block this sits on, such as a decoder, re-read it now.
    - Put the per-tick `shortcut:` comment from Decisions here.
  - The search must never read another connector's `signal` (see Decisions). `read` is only for the reader relay's number and the decoder.
- `SignalReaderRelayBlock`:
  - Delete `useWithoutItem` and its two helpers, so right-clicking no longer prints a message. Keep the constructor and drop unused imports.
  - Class comment: it passes what the receiver connectors on it read on to the dispatcher connectors on it; the search in `ConnectorBlockEntity` does the passing.
- `ConnectorType` class comment:
  - A dispatcher feeds into its network either the emitter it sits on, or what the receivers on the relay or reader relay under it read.
  - A relay connector only passes signals on.
  - A receiver connector is what the block under it reads.
- `Aerostone`:
  - Add `SIGNAL_RELAY = BLOCKS.register("signal_relay", () -> new Block(BlockBehaviour.Properties.of().strength(1.5f)))`, typed `DeferredHolder<Block, Block>`.
  - Add `SIGNAL_RELAY_ITEM`, a `BlockItem`. The creative listener accepts it right after the reader relay.
- Data:
  - Lang: `"block.aerostone.signal_relay": "Signal Relay"`.
  - Loot table: a copy of `signal_reader_relay.json`, with the entry name and `random_sequence` changed to `signal_relay`.
  - Recipe as in Decisions.
- `SignalNetworkTest` gets a new test, `relayHopCarriesSignalOneWay`:
  - Links: `u1`-`u2` and `d1`-`d2`-`d3` as two-way wires (`d1` linked to both `d2` and `d3`), plus `u2` in `d1`'s list only.
  - Comment: `d1` is a dispatcher on a relay whose receiver is `u2`.
  - Sources: `u1` = 200, `d3` = 250.
  - Assert 250 from `d2` and 200 from `u2`.
- The Signal Relay renders as a missing model until Step 6. The world check doesn't mind.
- Run the world check with the Bash tool's 10-minute timeout.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.SignalNetworkTest` and `nix develop -c ./gradlew test` and `! grep -q useWithoutItem src/main/java/com/aerostone/SignalReaderRelayBlock.java` and `grep -q updateNeighborsAt src/main/java/com/aerostone/ConnectorBlockEntity.java` and `python3 -c 'import json,glob,os,re; A="src/main/resources/assets/aerostone/"; D="src/main/resources/data/aerostone/"; P=lambda r,k,e: A+k+"/"+r.split(":",1)[1]+e; [os.path.isfile(P(v["model"],"models",".json")) or exit("missing model %s in %s" % (v["model"],f)) for f in glob.glob(A+"blockstates/*.json") for v in json.load(open(f))["variants"].values() if v["model"].startswith("aerostone:")]; ms={f: json.load(open(f)) for f in glob.glob(A+"models/**/*.json",recursive=True)}; [os.path.isfile(P(m["parent"],"models",".json")) or exit("missing parent of "+f) for f,m in ms.items() if m.get("parent","").startswith("aerostone:")]; [os.path.isfile(P(t,"textures",".png")) or exit("missing texture %s in %s" % (t,f)) for f,m in ms.items() for t in m.get("textures",{}).values() if t.startswith("aerostone:")]; s=open("src/main/java/com/aerostone/Aerostone.java").read(); bs=re.findall(r"BLOCKS\.register\(\"(\w+)\"",s); its=re.findall(r"ITEMS\.register\(\"(\w+)\"",s); L=json.load(open(A+"lang/en_us.json")); ls=lambda d: sorted(f.rsplit("/",1)[1][:-5] for f in glob.glob(D+d+"/*.json")); assert ls("loot_table/blocks")==sorted(bs), (ls("loot_table/blocks"),bs); assert ls("recipe")==sorted(its), (ls("recipe"),its); assert all(json.load(open(D+"loot_table/blocks/"+b+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+b for b in bs); assert all(json.load(open(D+"recipe/"+i+".json"))["result"]["id"]=="aerostone:"+i for i in its); n=sorted(k.split(".",2)[2] for k in L if k.split(".")[0] in ("block","item")); assert n==sorted(its), (n,its); assert all(("block." if i in bs else "item.")+"aerostone."+i in L for i in its); assert s.count("event.accept(")==len(its), "an item is missing from the creative tab"'` and `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-signals" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-signals flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_emitter; server data merge block ~1 ~-1 ~ {signal:200}; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~ ~-1 aerostone:signal_relay; server setblock ~-1 ~1 ~-1 aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~-1 aerostone:dispatcher_connector[facing=east]; server setblock ~-1 ~ ~1 aerostone:signal_reader_relay; server setblock ~-1 ~1 ~1 aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~1 aerostone:dispatcher_connector[facing=east]; server setblock ~ ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~3 ~-1 ~1 aerostone:signal_emitter; server data merge block ~3 ~-1 ~1 {signal:250}; server setblock ~3 ~ ~1 aerostone:dispatcher_connector[facing=up]; server give @p aerostone:wire_coil 16; select aerostone:wire_coil; use ~1,0,0; use ~-1,1,-1; wait 5t; use ~0,0,-1; use ~-1,1,1; wait 5t; use ~0,0,1; use ~0,0,2; wait 10t; server execute if data block ~-1 ~1 ~-1 {signal:200}; server execute if data block ~-1 ~1 ~1 {signal:200}; server execute if data block ~ ~ ~2 {signal:200}; use ~3,0,1; use ~0,0,-1; wait 10t; server execute if data block ~ ~ ~2 {signal:250}; server execute if data block ~-1 ~1 ~-1 {signal:200}; server data merge block ~1 ~-1 ~ {signal:999}; wait 10t; server execute if data block ~1 ~-1 ~ {signal:255}; server execute if data block ~ ~ ~2 {signal:255}; use ~0,0,1; use ~1,0,0; wait 5t; server data merge block ~1 ~-1 ~ {signal:0}; wait 10t; server execute if data block ~-1 ~1 ~-1 {signal:250}; server data merge block ~3 ~-1 ~1 {signal:0}; wait 10t; server execute if data block ~ ~ ~2 {signal:0}; server execute if data block ~-1 ~1 ~-1 {signal:0}" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log'`
Status: done

## Step 3: Live wire colours and the reader relay's number
Files: src/main/java/com/aerostone/client/ConnectorRenderer.java, src/main/java/com/aerostone/SignalReaderRelayBlockEntity.java, src/main/java/com/aerostone/SignalReaderRelayBlock.java, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/client/ReaderRelayRenderer.java, src/main/java/com/aerostone/client/AerostoneClient.java
Do:
- `ConnectorRenderer`: pass `be.signal() / (float) SignalNetwork.MAX_SIGNAL` into `ribbon` as `red`. Every vertex then uses `setColor(red, 0, 0, 1f)` instead of the fixed dark red.
- `SignalReaderRelayBlockEntity extends BlockEntity`:
  - Only a `(BlockPos, BlockState)` constructor, which passes `Aerostone.SIGNAL_READER_RELAY_BE.get()`.
  - Comment: it holds nothing; a block entity renderer needs a block entity to draw for.
- `Aerostone`: add `SIGNAL_READER_RELAY_BE`, registered as "signal_reader_relay" in the same style as `SIGNAL_EMITTER_BE`.
- `SignalReaderRelayBlock`:
  - Make it `implements EntityBlock`, with `newBlockEntity` returning the new block entity.
  - Extend the class comment: it shows the number on its four sides.
- `client/ReaderRelayRenderer implements BlockEntityRenderer<SignalReaderRelayBlockEntity>`:
  - Store `context.getFont()` in the constructor.
  - `render`:
    - `String text = String.valueOf(ConnectorBlockEntity.read(be.getLevel(), be.getBlockPos()))`.
    - For each `Direction d : Direction.Plane.HORIZONTAL`:
      1. `pushPose()`
      2. `translate(0.5, 0.5, 0.5)`
      3. `mulPose(Axis.YP.rotationDegrees(-d.toYRot()))`, which faces +Z outward, as vanilla wall signs do
      4. `translate(0, 0.3, 0.501)`: just outside the face, above its centre
      5. `scale(1/32f, -1/32f, 1/32f)`
      6. `font.drawInBatch(text, -font.width(text) / 2f, -4, 0xFFFFFFFF, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT)`
      7. `popPose()`
  - These values are a starting point; the screenshots decide.
- `AerostoneClient.registerRenderers` adds `event.registerBlockEntityRenderer(Aerostone.SIGNAL_READER_RELAY_BE.get(), ReaderRelayRenderer::new)`.
- Run the world check in `Done when` with the Bash tool's 10-minute timeout. Then read the four screenshots whose paths `build/inworld.out` lists, and check:
  - The wire is black at 0, dark red at 128 and bright red at 255.
  - The number reads 0, 128 and 255.
  - Across the two camera angles, all four sides show the number upright, left to right and above the face centre, with no z-fighting.
- Fix the renderer and re-run until it looks right. Extra angles can come from the `blockpilot` MCP tools.
Done when: `nix develop -c ./gradlew test` and `grep -q 'be.signal()' src/main/java/com/aerostone/client/ConnectorRenderer.java` and `! grep -q '0.6f, 0.05f, 0.05f' src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q 'implements EntityBlock' src/main/java/com/aerostone/SignalReaderRelayBlock.java` and `grep -q ReaderRelayRenderer src/main/java/com/aerostone/client/AerostoneClient.java` and `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-signals" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-signals flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_emitter; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~ ~1 aerostone:signal_reader_relay; server setblock ~-1 ~1 ~1 aerostone:receiver_connector[facing=up]; server give @p aerostone:wire_coil 4; select aerostone:wire_coil; use ~1,0,0; use ~-1,1,1; wait 10t; server execute if data block ~-1 ~1 ~1 links[0]; camera at ~3,2,4 look ~-1,0,1; wait 20t; screenshot; server data merge block ~1 ~-1 ~ {signal:128}; wait 10t; screenshot; server data merge block ~1 ~-1 ~ {signal:255}; wait 10t; screenshot; camera at ~-4,2,-2 look ~-1,0,1; wait 20t; screenshot" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log'`
Status: done

## Step 4: Signal Decoder
Files: src/main/java/com/aerostone/SignalDecoderBlock.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/recipe/signal_decoder.json, src/main/resources/data/aerostone/loot_table/blocks/signal_decoder.json
Do:
- `SignalDecoderBlock extends Block`:
  - `public static final IntegerProperty POWER = BlockStateProperties.POWER`, default 0, added in `createBlockStateDefinition`.
  - `neighborChanged(BlockState, Level, BlockPos, Block, BlockPos, boolean)`:
    - Server side only: `int power = ConnectorBlockEntity.read(level, pos) / 16`.
    - If that differs from the state's power, call `level.setBlock(pos, state.setValue(POWER, power), Block.UPDATE_ALL)`.
    - Comment: a receiver connector on it updates its neighbours when its value changes.
  - `isSignalSource` returns true. `getSignal` returns `POWER`, which is weak power on every side.
  - Class comment: turns what the receiver connectors on it read into redstone, 16 signal values per level.
- `Aerostone`: add `SIGNAL_DECODER` ("signal_decoder", `new SignalDecoderBlock(BlockBehaviour.Properties.of().strength(1.5f))`) and `SIGNAL_DECODER_ITEM`. The creative listener accepts it right after the Signal Relay.
- Data:
  - Lang: `"block.aerostone.signal_decoder": "Signal Decoder"`.
  - Loot table: a copy with the entry name and `random_sequence` changed to `signal_decoder`.
  - Recipe as in Decisions.
- The decoder renders as a missing model until Step 6.
- Run the world check with the Bash tool's 10-minute timeout.
Done when: `nix develop -c ./gradlew test` and `grep -q isSignalSource src/main/java/com/aerostone/SignalDecoderBlock.java` and `python3 -c 'import json,glob,os,re; A="src/main/resources/assets/aerostone/"; D="src/main/resources/data/aerostone/"; P=lambda r,k,e: A+k+"/"+r.split(":",1)[1]+e; [os.path.isfile(P(v["model"],"models",".json")) or exit("missing model %s in %s" % (v["model"],f)) for f in glob.glob(A+"blockstates/*.json") for v in json.load(open(f))["variants"].values() if v["model"].startswith("aerostone:")]; ms={f: json.load(open(f)) for f in glob.glob(A+"models/**/*.json",recursive=True)}; [os.path.isfile(P(m["parent"],"models",".json")) or exit("missing parent of "+f) for f,m in ms.items() if m.get("parent","").startswith("aerostone:")]; [os.path.isfile(P(t,"textures",".png")) or exit("missing texture %s in %s" % (t,f)) for f,m in ms.items() for t in m.get("textures",{}).values() if t.startswith("aerostone:")]; s=open("src/main/java/com/aerostone/Aerostone.java").read(); bs=re.findall(r"BLOCKS\.register\(\"(\w+)\"",s); its=re.findall(r"ITEMS\.register\(\"(\w+)\"",s); L=json.load(open(A+"lang/en_us.json")); ls=lambda d: sorted(f.rsplit("/",1)[1][:-5] for f in glob.glob(D+d+"/*.json")); assert ls("loot_table/blocks")==sorted(bs), (ls("loot_table/blocks"),bs); assert ls("recipe")==sorted(its), (ls("recipe"),its); assert all(json.load(open(D+"loot_table/blocks/"+b+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+b for b in bs); assert all(json.load(open(D+"recipe/"+i+".json"))["result"]["id"]=="aerostone:"+i for i in its); n=sorted(k.split(".",2)[2] for k in L if k.split(".")[0] in ("block","item")); assert n==sorted(its), (n,its); assert all(("block." if i in bs else "item.")+"aerostone."+i in L for i in its); assert s.count("event.accept(")==len(its), "an item is missing from the creative tab"'` and `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-signals" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-signals flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_emitter; server data merge block ~1 ~-1 ~ {signal:200}; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~-1 ~ aerostone:signal_decoder; server setblock ~-1 ~ ~ aerostone:receiver_connector[facing=up]; server setblock ~-2 ~-1 ~ minecraft:redstone_lamp; server give @p aerostone:wire_coil 4; select aerostone:wire_coil; use ~1,0,0; use ~-1,0,0; wait 10t; server execute if block ~-1 ~-1 ~ aerostone:signal_decoder[power=12]; server execute if block ~-2 ~-1 ~ minecraft:redstone_lamp[lit=true]; server data merge block ~1 ~-1 ~ {signal:128}; wait 10t; server execute if block ~-1 ~-1 ~ aerostone:signal_decoder[power=8]; server data merge block ~1 ~-1 ~ {signal:255}; wait 10t; server execute if block ~-1 ~-1 ~ aerostone:signal_decoder[power=15]; server data merge block ~1 ~-1 ~ {signal:15}; wait 10t; server execute if block ~-1 ~-1 ~ aerostone:signal_decoder[power=0]; server execute if block ~-2 ~-1 ~ minecraft:redstone_lamp[lit=false]" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log'`
Status: done

## Step 5: Wire Cutter
Files: src/main/java/com/aerostone/WireCutterItem.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/recipe/wire_cutter.json
Do:
- `ConnectorBlockEntity.cutWires()`, with the Javadoc: cuts every wire on this connector and drops one coil per wire.
  - If `links` is empty, return.
  - Otherwise move the cut from `ConnectorBlock.onRemove` here unchanged:
    - unlink this connector from every loaded far end (`find`)
    - keep the dead-link `shortcut:` comment
    - drop `links.size()` coils at `worldPosition`
  - Then call `links.clear()` and `changed()`.
- `ConnectorBlock.onRemove`:
  - Keep its guard: `!level.isClientSide && !moved && !state.is(newState.getBlock())` plus the block entity check.
  - Call `be.cutWires()` where the moved code was, and drop the imports it no longer uses.
- `WireCutterItem extends Item`, overriding `useOn`, in the wire coil's pattern:
  - PASS unless the clicked block entity is a `ConnectorBlockEntity`.
  - SUCCESS on the client.
  - On the server, call `be.cutWires()` and return CONSUME.
  - Class comment: right-click a connector to cut all its wires; each gives its coil back.
- `Aerostone`: add `WIRE_CUTTER` ("wire_cutter", `new WireCutterItem(new Item.Properties().stacksTo(1))`). The creative listener accepts it right after `WIRE_COIL`.
- Data:
  - Lang: `"item.aerostone.wire_cutter": "Wire Cutter"`.
  - Recipe as in Decisions.
  - The item model and texture come in Step 6.
- Run the world check with the Bash tool's 10-minute timeout.
Done when: `nix develop -c ./gradlew test` and `grep -q 'cutWires()' src/main/java/com/aerostone/ConnectorBlock.java` and `! grep -q dropItemStack src/main/java/com/aerostone/ConnectorBlock.java` and `python3 -c 'import json,glob,os,re; A="src/main/resources/assets/aerostone/"; D="src/main/resources/data/aerostone/"; P=lambda r,k,e: A+k+"/"+r.split(":",1)[1]+e; [os.path.isfile(P(v["model"],"models",".json")) or exit("missing model %s in %s" % (v["model"],f)) for f in glob.glob(A+"blockstates/*.json") for v in json.load(open(f))["variants"].values() if v["model"].startswith("aerostone:")]; ms={f: json.load(open(f)) for f in glob.glob(A+"models/**/*.json",recursive=True)}; [os.path.isfile(P(m["parent"],"models",".json")) or exit("missing parent of "+f) for f,m in ms.items() if m.get("parent","").startswith("aerostone:")]; [os.path.isfile(P(t,"textures",".png")) or exit("missing texture %s in %s" % (t,f)) for f,m in ms.items() for t in m.get("textures",{}).values() if t.startswith("aerostone:")]; s=open("src/main/java/com/aerostone/Aerostone.java").read(); bs=re.findall(r"BLOCKS\.register\(\"(\w+)\"",s); its=re.findall(r"ITEMS\.register\(\"(\w+)\"",s); L=json.load(open(A+"lang/en_us.json")); ls=lambda d: sorted(f.rsplit("/",1)[1][:-5] for f in glob.glob(D+d+"/*.json")); assert ls("loot_table/blocks")==sorted(bs), (ls("loot_table/blocks"),bs); assert ls("recipe")==sorted(its), (ls("recipe"),its); assert all(json.load(open(D+"loot_table/blocks/"+b+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+b for b in bs); assert all(json.load(open(D+"recipe/"+i+".json"))["result"]["id"]=="aerostone:"+i for i in its); n=sorted(k.split(".",2)[2] for k in L if k.split(".")[0] in ("block","item")); assert n==sorted(its), (n,its); assert all(("block." if i in bs else "item.")+"aerostone."+i in L for i in its); assert s.count("event.accept(")==len(its), "an item is missing from the creative tab"'` and `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-signals" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-signals flat; server tp @p 0.5 ~ 0.5; server setblock ~3 ~-1 ~ aerostone:signal_emitter; server data merge block ~3 ~-1 ~ {signal:200}; server setblock ~3 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~ ~ aerostone:receiver_connector[facing=up]; server give @p aerostone:wire_coil 4; select aerostone:wire_coil; use ~3,0,0; use ~-1,0,0; wait 10t; server execute if data block ~-1 ~ ~ {signal:200}; server give @p aerostone:wire_cutter; select aerostone:wire_cutter; use ~3,0,0; wait 2t; server execute if entity @e[type=item,distance=..6]; server execute unless data block ~3 ~ ~ links[0]; server execute unless data block ~-1 ~ ~ links[0]; wait 10t; server execute if data block ~-1 ~ ~ {signal:0}" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log'`
Status: done

## Step 6: Art for the Signal Relay, Signal Decoder and Wire Cutter
Files: art/signal_relay.bbmodel, art/signal_decoder.bbmodel, art/wire_cutter.bbmodel, src/main/resources/assets/aerostone/textures/block/signal_relay_side.png, src/main/resources/assets/aerostone/textures/block/signal_decoder_side.png, src/main/resources/assets/aerostone/textures/item/wire_cutter.png, src/main/resources/assets/aerostone/models/block/signal_relay.json, src/main/resources/assets/aerostone/models/block/signal_decoder.json, src/main/resources/assets/aerostone/blockstates/signal_relay.json, src/main/resources/assets/aerostone/blockstates/signal_decoder.json, src/main/resources/assets/aerostone/models/item/signal_relay.json, src/main/resources/assets/aerostone/models/item/signal_decoder.json, src/main/resources/assets/aerostone/models/item/wire_cutter.json
Do:
- Follow "Art" in the Decisions of `docs/plans/connector-types.md`:
  - Use Blockbench through the `blockbench` MCP tools. If they are missing, ESCALATE ("Blockbench with its MCP plugin must be running before /work starts"). Never fall back to scripted PNGs.
  - Only create new projects. Each asset is one `java_block` project, saved as `art/<id>.bbmodel` with its textures embedded.
  - Textures are 16x16 and use only `aerostone:` texture ids.
  - If Blockbench asks for a filesystem permission, use embedded results instead of clicking through the prompt.
  - Use the vanilla-like style: a small palette, darker edges, light from the top-left, no noise.
  - Look at each asset with `capture_screenshot` from a few angles before you finish it.
- Signal Relay:
  - Open `art/signal_reader_relay.bbmodel` for its casing and frame, then start a new project with one 16x16x16 cube.
  - Paint `signal_relay_side`: the same casing with a copper pass-through motif (relay copper, as on the relay connector) and no lens, so it reads as "passes it on, shows nothing".
  - Hand-write the block model: `{"parent": "minecraft:block/cube_column", "textures": {"end": "aerostone:block/signal_reader_relay_top", "side": "aerostone:block/signal_relay_side"}}`.
- Signal Decoder:
  - Use the same casing. Paint `signal_decoder_side` with a vanilla-redstone output motif, such as a row of level bars or a comparator-like face, so it reads as "turns the signal into redstone".
  - Its block model is `cube_column`, with `end` = `aerostone:block/signal_reader_relay_top` and `side` = `aerostone:block/signal_decoder_side`.
- Blockstates and item models for both blocks:
  - The blockstate is `{"variants": {"": {"model": "aerostone:block/<id>"}}}`. The empty key matches every POWER value, as vanilla's target block does.
  - The item model is `{"parent": "aerostone:block/<id>"}`.
- Wire Cutter:
  - Paint `wire_cutter` into `textures/item/`: side cutters with iron jaws and red grips, on a transparent background, like a vanilla tool icon.
  - Its item model is `{"parent": "minecraft:item/generated", "textures": {"layer0": "aerostone:item/wire_cutter"}}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); it=lambda i: i.startswith("wire_"); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if it(i) else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if not it(i)); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' signal_relay signal_decoder wire_cutter` and `python3 -c 'import re,os; s=open("src/main/java/com/aerostone/Aerostone.java").read(); A="src/main/resources/assets/aerostone/"; m=[b for b in re.findall(r"BLOCKS\.register\(\"(\w+)\"",s) if not os.path.isfile(A+"blockstates/"+b+".json")]+[i for i in re.findall(r"ITEMS\.register\(\"(\w+)\"",s) if not os.path.isfile(A+"models/item/"+i+".json")]; assert not m, m'` and `python3 -c 'import json,glob,os,re; A="src/main/resources/assets/aerostone/"; D="src/main/resources/data/aerostone/"; P=lambda r,k,e: A+k+"/"+r.split(":",1)[1]+e; [os.path.isfile(P(v["model"],"models",".json")) or exit("missing model %s in %s" % (v["model"],f)) for f in glob.glob(A+"blockstates/*.json") for v in json.load(open(f))["variants"].values() if v["model"].startswith("aerostone:")]; ms={f: json.load(open(f)) for f in glob.glob(A+"models/**/*.json",recursive=True)}; [os.path.isfile(P(m["parent"],"models",".json")) or exit("missing parent of "+f) for f,m in ms.items() if m.get("parent","").startswith("aerostone:")]; [os.path.isfile(P(t,"textures",".png")) or exit("missing texture %s in %s" % (t,f)) for f,m in ms.items() for t in m.get("textures",{}).values() if t.startswith("aerostone:")]; s=open("src/main/java/com/aerostone/Aerostone.java").read(); bs=re.findall(r"BLOCKS\.register\(\"(\w+)\"",s); its=re.findall(r"ITEMS\.register\(\"(\w+)\"",s); L=json.load(open(A+"lang/en_us.json")); ls=lambda d: sorted(f.rsplit("/",1)[1][:-5] for f in glob.glob(D+d+"/*.json")); assert ls("loot_table/blocks")==sorted(bs), (ls("loot_table/blocks"),bs); assert ls("recipe")==sorted(its), (ls("recipe"),its); assert all(json.load(open(D+"loot_table/blocks/"+b+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+b for b in bs); assert all(json.load(open(D+"recipe/"+i+".json"))["result"]["id"]=="aerostone:"+i for i in its); n=sorted(k.split(".",2)[2] for k in L if k.split(".")[0] in ("block","item")); assert n==sorted(its), (n,its); assert all(("block." if i in bs else "item.")+"aerostone."+i in L for i in its); assert s.count("event.accept(")==len(its), "an item is missing from the creative tab"'` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'`
Status: done

## Step 7: Final in-game check of the whole chain and the art
Files: none expected (only files from Steps 1-6, if a check or a screenshot shows a problem)
Do:
- Run the `Done when` commands, the world check with the Bash tool's 10-minute timeout.
  - The world check runs the whole bench from Decisions, with a decoder under the end receiver. It covers the relay chain, the one-way hop, the decoder and its lamp, the cutter, and the relay loop dropping to 0.
  - It fails on any ERROR or FATAL line, or on any WARN that names an aerostone resource (missing models and textures log as WARN).
- Read the three screenshots it lists:
  - First, every wire is black and every number shows 0.
  - Then every wire is red, the reader relay shows 255, the Signal Relay shows no number, and the lamp is lit.
  - The new art sits well beside the other devices.
- Fix anything that is off in the Step 1-6 files, then re-run.
- Give the user this checklist of things the scripts don't cover:
  1. JEI lists the recipes for the Signal Relay, Signal Decoder and Wire Cutter, and for the renamed Signal Emitter and Signal Reader Relay. Each block drops itself.
  2. Typing in the emitter GUI recolours the wires live and changes the reader relay's number.
  3. Redstone dust beside a decoder shows the level: 128 gives 8.
  4. In survival, the cutter returns one coil per wire.
  5. The number is readable by day and by night.
  6. Sable regression check: on a moving sub-level, an emitter, relay, reader relay and decoder chain still works, and its wires keep their colour.
Done when: `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-signals" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-signals flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_emitter; server data merge block ~1 ~-1 ~ {signal:200}; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~ ~-1 aerostone:signal_relay; server setblock ~-1 ~1 ~-1 aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~-1 aerostone:dispatcher_connector[facing=east]; server setblock ~-1 ~ ~1 aerostone:signal_reader_relay; server setblock ~-1 ~1 ~1 aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~1 aerostone:dispatcher_connector[facing=east]; server setblock ~ ~-1 ~2 aerostone:signal_decoder; server setblock ~ ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~ ~-1 ~3 minecraft:redstone_lamp; server setblock ~3 ~-1 ~1 aerostone:signal_emitter; server data merge block ~3 ~-1 ~1 {signal:250}; server setblock ~3 ~ ~1 aerostone:dispatcher_connector[facing=up]; server give @p aerostone:wire_coil 16; select aerostone:wire_coil; use ~1,0,0; use ~-1,1,-1; wait 5t; use ~0,0,-1; use ~-1,1,1; wait 5t; use ~0,0,1; use ~0,0,2; wait 5t; use ~3,0,1; use ~0,0,-1; wait 10t; server execute if data block ~-1 ~1 ~-1 {signal:200}; server execute if data block ~ ~ ~2 {signal:250}; server execute if block ~ ~-1 ~2 aerostone:signal_decoder[power=15]; server execute if block ~ ~-1 ~3 minecraft:redstone_lamp[lit=true]; server give @p aerostone:wire_cutter; select aerostone:wire_cutter; use ~3,0,1; wait 2t; server execute if entity @e[type=item,distance=..8]; server execute unless data block ~3 ~ ~1 links[0]; server execute unless data block ~ ~ ~-1 links[1]; wait 10t; server execute if data block ~ ~ ~2 {signal:200}; server execute if block ~ ~-1 ~2 aerostone:signal_decoder[power=12]; select aerostone:wire_coil; use ~0,0,1; use ~1,0,0; wait 5t; server data merge block ~1 ~-1 ~ {signal:0}; wait 10t; server execute if data block ~ ~ ~2 {signal:0}; server execute if block ~ ~-1 ~2 aerostone:signal_decoder[power=0]; server execute if block ~ ~-1 ~3 minecraft:redstone_lamp[lit=false]; camera at ~4,3,5 look ~0,0,0; wait 20t; screenshot; server data merge block ~1 ~-1 ~ {signal:255}; wait 10t; server execute if block ~ ~-1 ~2 aerostone:signal_decoder[power=15]; screenshot; camera at ~-4,3,-4 look ~0,0,0; wait 20t; screenshot" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"'` and `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); it=lambda i: i.startswith("wire_"); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if it(i) else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if not it(i)); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' dispatcher_connector relay_connector receiver_connector signal_emitter signal_reader_relay signal_relay signal_decoder wire_coil wire_cutter` and `python3 -c 'import re,os; s=open("src/main/java/com/aerostone/Aerostone.java").read(); A="src/main/resources/assets/aerostone/"; m=[b for b in re.findall(r"BLOCKS\.register\(\"(\w+)\"",s) if not os.path.isfile(A+"blockstates/"+b+".json")]+[i for i in re.findall(r"ITEMS\.register\(\"(\w+)\"",s) if not os.path.isfile(A+"models/item/"+i+".json")]; assert not m, m'` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'`
Status: todo
