# Dispatcher, relay and receiver connectors, with their own art
Goal: Split the signal connector into three types, dispatcher, relay and receiver, and enforce the requested wiring rules: a relay takes at most one dispatcher, a receiver takes one wire, from a relay or a dispatcher, and receivers never wire to receivers. Give every block and item (the three connectors, Signal Transmitter, Signal Receiver, Signal Wire Coil) its own model and texture, made in Blockbench.
Decisions:
- The rules, read literally:
  - A receiver takes one wire in total ("only one relay or dispatcher"), and never one to another receiver.
  - A relay takes at most one wire that ends at a dispatcher. Its other wires are free.
  - A dispatcher has no limit of its own. Dispatcher-dispatcher and relay-relay wires stay allowed because nothing forbids them.
  - A wire is made only when both ends accept it. A refused wire shows the existing "Can't connect these".
- The rules live in a pure enum, `ConnectorType.accepts(other, wires, dispatchers)`, with no Minecraft types, so JUnit tests it without the game's bootstrap (like `SignalNetwork`).
  - `ConnectorBlockEntity` supplies the counts. `wires` is its link count, which is exact. `dispatchers` resolves its loaded far ends through `find()`.
  - `shortcut:` a dispatcher whose chunk is not loaded isn't counted, so a relay could take a second one; rare with 16-block wires.
- What the types do. This is my reading of the names; the request only lists the wiring rules:
  - Only a dispatcher feeds the Signal Transmitter it sits on into the network.
  - A Signal Receiver reads only the receiver connectors mounted on it. Without these two rules a relay on a transmitter would dispatch, and "one dispatcher per relay" would mean nothing.
  - The network search is unchanged: max wins over everything wired together.
  - Any connector still mounts on any sturdy face.
- Registry:
  - Three blocks, `dispatcher_connector`, `relay_connector` and `receiver_connector`, each a `ConnectorBlock` built with its `ConnectorType`, each with a `BlockItem`.
  - They share one block entity type, still registered as `connector`, so the wire renderer, the Sable handling and the NBT stay as they are.
  - `aerostone:connector` goes away. The relay inherits its recipe, loot table, blockstate and models through `git mv`.
  - No registry alias: the mod is unreleased. Old dev worlds lose their connectors, and every check uses a fresh world.
- Recipes: the old connector recipe with its top slot changed, 4 per craft. Relay: copper ingot (unchanged). Dispatcher: redstone torch. Receiver: lightning rod. They don't clash with each other, the other mod recipes or vanilla.
- In-world checks use Blockpilot's shell client `run/blockpilot/blockpilot` (checked against this dev client: the same harness linked connectors, read "Signal: 200" and left a clean log, and its test world was deleted afterwards).
  - A script is `cmd; cmd`. The client exits 0 only if every step answered ok. A `?` step that errs still makes it exit 1, so the `delete world` cleanup runs as its own call with its result ignored.
  - `create world <name> flat` makes a creative world with cheats on.
  - `server <command>` errs when an `execute if/unless` test fails. This is how link counts are asserted (`execute if data block … links[0]`).
  - `use <pos>` aims at the 4-px posts and right-clicks them reliably.
  - `assert messages kind=actionbar match=signal:*200 count>=1` reads the receiver's action bar. A predicate is one token, with no blanks.
  - Blockpilot keeps an unfocused game ticking. `option` can't change `pauseOnLostFocus`, and doesn't need to.
  - The checks run in the fresh world `aerostone-connectors` (`run/` is gitignored). Close any running dev client first, and don't touch the game window during a check.
  - `help <command>` documents any command; the `blockpilot` MCP tools do the same things interactively.
- Art (Steps 4-8), following CLAUDE.md's asset tools:
  - Use Blockbench through the `blockbench` MCP tools (`create_project`, `create_texture`, the paint tools, `place_cube`, `set_cube_uv`, `apply_texture`, `set_display_transform`, `set_camera_angle`, `capture_screenshot`, `list_export_formats`, `export_model`, `risky_eval`).
    - If they are not available in the session, ESCALATE ("Blockbench with its MCP plugin must be running before /work starts"). Don't switch to scripted PNGs.
    - Only create new projects; leave the user's open ones alone.
  - Each asset is one `java_block` project saved as `art/<id>.bbmodel` with its textures embedded. That file is the editable source, so there is no `.pxo`.
  - Textures are 16x16, painted with the paint tools or pixel by pixel through `risky_eval` on the texture canvas. Export them as PNGs to `src/main/resources/assets/aerostone/textures/block/` (the coil's to `textures/item/`).
  - Writing files:
    - `export_model` and saving can take a `path`.
    - If Blockbench asks for a filesystem permission, never click through the prompt with `emulate_clicks` or `fill_dialog`. Use embedded results instead (`export_model` with `result_format='embedded'`, and the bbmodel codec for the project file) and write the files with the normal tools.
    - For a PNG, have `risky_eval` return the texture's data URL and decode it with `base64 -d`.
  - Model files:
    - Connector block models are exported with the Java Block codec.
    - The transmitter and receiver are full cubes. Their block model is a hand-written `"parent": "minecraft:block/cube_column"` with the painted `_top` texture as `end` and `_side` as `side`: vanilla's full-cube template, with face culling built in. Their Blockbench project holds a 16x16x16 cube only to paint and preview the textures on.
    - The coil's item model is a hand-written `"parent": "minecraft:item/generated"` with `layer0`.
  - Every texture value is `aerostone:block/<name>` or `aerostone:item/<name>`, never `minecraft:`. Set the texture's namespace and folder in Blockbench, or fix the exported JSON.
  - Connector block models:
    - Keep `"parent": "minecraft:block/block"`, which gives vanilla's hand and ground views.
    - Add `display.gui` (rotation [30, 225, 0], translation [0, 4, 0], scale [1.2, 1.2, 1.2]; tune it in Blockbench's display mode) so the small post fills an inventory slot.
    - Connector item models are `{"parent": "aerostone:block/<id>"}`.
  - Connector geometry:
    - Drawn facing up; the blockstate rotates the other five.
    - Every element stays inside the post box [6,0,6]-[10,8,10], so `ConnectorBlock`'s selection shape still fits.
    - The top centre is [8,8,8], where wires attach.
    - Faces at y=0 get `"cullface": "down"`.
    - Each face's `uv` is a texture region of exactly the face's size in pixels, so nothing stretches. `particle` is the block's texture.
  - Style:
    - Vanilla-like: a small palette per texture, darker edges on each part, light from the top-left, no noise.
    - Colour shows the role, shared by connectors and devices: dispatcher and Signal Transmitter redstone red; receiver connector and Signal Receiver lapis blue; relay copper with white ceramic. The coil's wire matches the dark red the renderer draws (#990D0D).
  - Before finishing an asset, look at it with `capture_screenshot` from a few angles and fix what looks off.
- Verification:
  - JUnit covers the rules. Step 2 checks them in a world, so a failure points at code rather than art.
  - Art steps run one Python asset check. It requires:
    - blockstates and models that reach only aerostone models and textures
    - parents limited to `block/block`, `cube_column` and `item/generated`
    - 16x16 PNGs, all different from each other
    - six facing variants per connector
    - connector elements inside the post box, reaching y=8
    - a `.bbmodel` with textures in `art/`
  - Step 9 repeats the world check after the art and fails on any ERROR line, or any WARN that names an aerostone resource (missing models and textures log as WARN).
  - `/work` runs the full build once after the last step.
- Not built (not asked):
  - more specific refusal messages
  - directional signal flow
  - limits on dispatcher-dispatcher or relay-relay wires
  - placement limits per type
  - a registry alias for old saves
  - emissive or animated textures
  - `.pxo` files
  - GameTests (Blockpilot covers the in-world check)

## Step 1: Wiring rules for the three connector types
Files: src/main/java/com/aerostone/ConnectorType.java, src/test/java/com/aerostone/ConnectorTypeTest.java
Do:
- `ConnectorType.java`:
  - `public enum ConnectorType { DISPATCHER, RELAY, RECEIVER }` with only `java.*` imports, if any.
  - A one-line comment on the enum: a dispatcher feeds the transmitter it sits on into the network, a relay only passes signals on, and a receiver is what a Signal Receiver reads.
  - `public boolean accepts(ConnectorType other, int wires, int dispatchers)`: whether a connector of this type takes a new wire to one of type `other`. `wires` is how many wires it already has; `dispatchers` is how many of those end at a dispatcher. It returns:
    - DISPATCHER: `true`
    - RELAY: `other != DISPATCHER || dispatchers == 0`
    - RECEIVER: `other != RECEIVER && wires == 0`
  - Give `accepts` a one-line Javadoc that ends: "A wire needs both ends to accept it."
- `ConnectorTypeTest.java` (JUnit 5, `import static com.aerostone.ConnectorType.*`), one test per rule:
  - `relayTakesOneDispatcher`: RELAY accepts DISPATCHER at (0, 0), not at (1, 1).
  - `relayWithDispatcherStillTakesOthers`: RELAY accepts RELAY and RECEIVER at (1, 1).
  - `receiverTakesOneWireFromRelayOrDispatcher`: RECEIVER accepts RELAY and DISPATCHER at (0, 0). It accepts neither RELAY at (1, 0) nor DISPATCHER at (1, 1).
  - `receiversNeverWireToReceivers`: RECEIVER does not accept RECEIVER at (0, 0).
  - `dispatcherHasNoLimitOfItsOwn`: DISPATCHER accepts all three types at (5, 0).
Done when: `nix develop -c ./gradlew test --tests com.aerostone.ConnectorTypeTest` and `nix develop -c ./gradlew test`
Status: done

## Step 2: Three connector blocks that follow the rules, checked in a world
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/SignalReceiverBlock.java, src/main/resources/data/aerostone/recipe/relay_connector.json (git mv from connector.json), src/main/resources/data/aerostone/loot_table/blocks/relay_connector.json (git mv from connector.json)
Do:
- `ConnectorBlock`:
  - Add `private final ConnectorType type`, set from a new first constructor parameter: `ConnectorBlock(ConnectorType type, Properties properties)`.
  - Add a getter `public ConnectorType type()`.
  - Extend the class comment: there is one block per type, and its type decides which wires it takes.
- `ConnectorBlockEntity`:
  - `public ConnectorType type()` returns `((ConnectorBlock) getBlockState().getBlock()).type()`. The cast holds because `CONNECTOR_BE` is valid only for the three connector blocks.
  - `public boolean accepts(ConnectorBlockEntity other)`:
    - Count the links whose `find(level, id)` is non-null with `type() == ConnectorType.DISPATCHER`.
    - Return `type().accepts(other.type(), links.size(), dispatchers)`.
    - Add the `shortcut:` comment from Decisions.
- `Aerostone`:
  - Replace `CONNECTOR` and `CONNECTOR_ITEM` with three block/item pairs in the same style:
    - `DISPATCHER_CONNECTOR` / `DISPATCHER_CONNECTOR_ITEM` (`dispatcher_connector`)
    - `RELAY_CONNECTOR` / `RELAY_CONNECTOR_ITEM` (`relay_connector`)
    - `RECEIVER_CONNECTOR` / `RECEIVER_CONNECTOR_ITEM` (`receiver_connector`)
  - Each block is `new ConnectorBlock(ConnectorType.X, BlockBehaviour.Properties.of().strength(0.5f).noOcclusion())`.
  - `CONNECTOR_BE` keeps its name and its id `connector`, and lists all three blocks: `BlockEntityType.Builder.of(ConnectorBlockEntity::new, DISPATCHER_CONNECTOR.get(), RELAY_CONNECTOR.get(), RECEIVER_CONNECTOR.get())`.
  - In the creative listener, accept the three items in that order where `CONNECTOR_ITEM` was.
- `WireCoilItem.useOn`:
  - The connector test becomes `level.getBlockState(pos).getBlock() instanceof ConnectorBlock`.
  - Extend the existing "invalid" condition, after the already-linked test, with `|| !a.accepts(b) || !b.accepts(a)`, commented: both ends must accept the wire.
  - Otherwise keep the order of the checks.
- `SignalReceiverBlock`:
  - Only mounted receiver connectors count: `cs.is(Aerostone.RECEIVER_CONNECTOR.get())` replaces the `CONNECTOR` test.
  - `source` returns 0 unless `be.type() == ConnectorType.DISPATCHER`.
  - Update the class comment to match.
- Data: `git mv` both `src/main/resources/data/aerostone/recipe/connector.json` and `src/main/resources/data/aerostone/loot_table/blocks/connector.json` to `relay_connector.json`. In both, `aerostone:connector` becomes `aerostone:relay_connector`: the recipe's result id, the loot entry's name and its `random_sequence` (`aerostone:blocks/relay_connector`).
- Leave the lang file, the other connectors' drops and recipes, and all models to later steps. Until then, the connectors render as missing models, which the world check doesn't mind.
- Run the last `Done when` command with the Bash tool's 10-minute timeout. It opens the game for a minute or two, and its own timeouts keep it under 10 minutes. If a step errs, `build/inworld.out` names it.
Done when: `nix develop -c ./gradlew test` and `! grep -rqE '\bCONNECTOR(_ITEM)?\b' src/main/java` and `! test -e src/main/resources/data/aerostone/recipe/connector.json` and `! test -e src/main/resources/data/aerostone/loot_table/blocks/connector.json` and `python3 -c 'import json; d="src/main/resources/data/aerostone/"; r=json.load(open(d+"recipe/relay_connector.json")); l=json.load(open(d+"loot_table/blocks/relay_connector.json")); assert r["result"]["id"]=="aerostone:relay_connector" and l["pools"][0]["entries"][0]["name"]=="aerostone:relay_connector" and l["random_sequence"]=="aerostone:blocks/relay_connector"'` and `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-connectors" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-connectors flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_transmitter; server data merge block ~1 ~-1 ~ {signal:200}; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~-1 ~ aerostone:signal_receiver; server setblock ~-1 ~ ~ aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~2 aerostone:relay_connector[facing=up]; server setblock ~ ~ ~-2 aerostone:dispatcher_connector[facing=up]; server setblock ~2 ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~-2 ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~-2 ~-1 ~-2 aerostone:signal_transmitter; server data merge block ~-2 ~-1 ~-2 {signal:250}; server setblock ~-2 ~ ~-2 aerostone:relay_connector[facing=up]; server give @p aerostone:wire_coil 16; select aerostone:wire_coil; use ~1,0,0; use ~0,0,2; wait 5t; server execute if data block ~ ~ ~2 links[0]; use ~0,0,-2; use ~0,0,2; wait 5t; server execute unless data block ~ ~ ~-2 links[0]; use ~0,0,2; use ~-1,0,0; wait 5t; server execute if data block ~-1 ~ ~ links[0]; use ~1,0,0; use ~-1,0,0; wait 5t; server execute unless data block ~-1 ~ ~ links[1]; use ~2,0,2; use ~-2,0,2; wait 5t; server execute unless data block ~2 ~ ~2 links[0]; use ~1,0,0; use ~2,0,2; wait 5t; server execute if data block ~2 ~ ~2 links[0]; use ~-2,0,-2; use ~0,0,2; wait 5t; server execute if data block ~-2 ~ ~-2 links[0]; use ~-1,-1,0; wait 10t; assert messages kind=actionbar match=signal:*200 count>=1" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0'`
Status: done

## Step 3: Names, drops and recipes for the dispatcher and receiver connectors
Files: src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/loot_table/blocks/dispatcher_connector.json, src/main/resources/data/aerostone/loot_table/blocks/receiver_connector.json, src/main/resources/data/aerostone/recipe/dispatcher_connector.json, src/main/resources/data/aerostone/recipe/receiver_connector.json
Do:
- Lang: replace `"block.aerostone.connector": "Signal Connector"` with three keys:
  - `"block.aerostone.dispatcher_connector": "Dispatcher Connector"`
  - `"block.aerostone.relay_connector": "Relay Connector"`
  - `"block.aerostone.receiver_connector": "Receiver Connector"`
- Loot tables: copies of `loot_table/blocks/relay_connector.json`, with the entry name and `random_sequence` changed to the new id.
- Recipes: copies of `recipe/relay_connector.json` (`[" C ", "TRT"]`, 4 per craft) with the top slot changed:
  - `dispatcher_connector`: key `D` = `minecraft:redstone_torch`, pattern `[" D ", "TRT"]`, result `aerostone:dispatcher_connector` x4.
  - `receiver_connector`: key `L` = `minecraft:lightning_rod`, pattern `[" L ", "TRT"]`, result `aerostone:receiver_connector` x4.
Done when: `python3 -c 'import json; d="src/main/resources/data/aerostone/"; ks=("dispatcher_connector","relay_connector","receiver_connector"); rs=[json.load(open(d+"recipe/"+k+".json")) for k in ks]; assert all(r["type"]=="minecraft:crafting_shaped" and r["result"]["id"]=="aerostone:"+k and set("".join(r["pattern"]))-{" "}==set(r["key"]) and all(v["item"].startswith("minecraft:") for v in r["key"].values()) for k,r in zip(ks,rs)); assert all(json.load(open(d+"loot_table/blocks/"+k+".json"))["pools"][0]["entries"][0]["name"]=="aerostone:"+k for k in ks); assert len({str([[r["key"][c]["item"] if c!=" " else "" for c in row] for row in r["pattern"]]) for r in rs})==3; l=json.load(open("src/main/resources/assets/aerostone/lang/en_us.json")); assert all("block.aerostone."+k in l for k in ks) and "block.aerostone.connector" not in l'`
Status: done

## Step 4: Relay connector and wire coil art
Files: art/relay_connector.bbmodel, art/wire_coil.bbmodel, src/main/resources/assets/aerostone/textures/block/relay_connector.png, src/main/resources/assets/aerostone/textures/item/wire_coil.png, src/main/resources/assets/aerostone/models/block/relay_connector.json (git mv from connector.json), src/main/resources/assets/aerostone/blockstates/relay_connector.json (git mv from connector.json), src/main/resources/assets/aerostone/models/item/relay_connector.json (git mv from connector.json), src/main/resources/assets/aerostone/models/item/wire_coil.json
Do:
- Follow "Art" in Decisions.
- Relay connector:
  - `git mv` the old `blockstates/connector.json`, `models/block/connector.json` and `models/item/connector.json` to `relay_connector.json`.
  - In the blockstate, point all six variants at `aerostone:block/relay_connector` and keep their rotations.
  - Make the item model `{"parent": "aerostone:block/relay_connector"}`.
  - In Blockbench, build the post: a base plate, a copper core and two white ceramic insulator discs, with a copper tip at the top centre. Paint `relay_connector` (one texture).
  - Export the block model over `models/block/relay_connector.json`, with the display and geometry rules from Decisions. Save the texture PNG and `art/relay_connector.bbmodel`.
- Wire coil:
  - Paint a 16x16 `wire_coil` texture: a spool wound with the dark-red wire, on a transparent background. Save it as `textures/item/wire_coil.png` and the project as `art/wire_coil.bbmodel`.
  - The item model becomes `{"parent": "minecraft:item/generated", "textures": {"layer0": "aerostone:item/wire_coil"}}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' relay_connector wire_coil` and `! test -e src/main/resources/assets/aerostone/blockstates/connector.json` and `! test -e src/main/resources/assets/aerostone/models/block/connector.json` and `! test -e src/main/resources/assets/aerostone/models/item/connector.json`
Status: done

## Step 5: Dispatcher connector art
Files: art/dispatcher_connector.bbmodel, src/main/resources/assets/aerostone/textures/block/dispatcher_connector.png, src/main/resources/assets/aerostone/models/block/dispatcher_connector.json, src/main/resources/assets/aerostone/blockstates/dispatcher_connector.json, src/main/resources/assets/aerostone/models/item/dispatcher_connector.json
Do:
- Work as in Step 4 for the relay. Open `art/relay_connector.bbmodel` to match its scale and palette, then start a new project for `dispatcher_connector`.
- Silhouette: a dark base and a red emitter head that reads as "sends".
- The blockstate is a copy of `relay_connector.json` pointing at `aerostone:block/dispatcher_connector`. The item model is `{"parent": "aerostone:block/dispatcher_connector"}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' dispatcher_connector`
Status: todo

## Step 6: Receiver connector art
Files: art/receiver_connector.bbmodel, src/main/resources/assets/aerostone/textures/block/receiver_connector.png, src/main/resources/assets/aerostone/models/block/receiver_connector.json, src/main/resources/assets/aerostone/blockstates/receiver_connector.json, src/main/resources/assets/aerostone/models/item/receiver_connector.json
Do:
- Work as in Step 5, matching the relay and dispatcher projects in `art/`.
- Silhouette: a dark base and a blue dish cap that reads as "collects".
- The blockstate points at `aerostone:block/receiver_connector`. The item model is `{"parent": "aerostone:block/receiver_connector"}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' receiver_connector`
Status: todo

## Step 7: Signal Transmitter art
Files: art/signal_transmitter.bbmodel, src/main/resources/assets/aerostone/textures/block/signal_transmitter_side.png, src/main/resources/assets/aerostone/textures/block/signal_transmitter_top.png, src/main/resources/assets/aerostone/models/block/signal_transmitter.json, src/main/resources/assets/aerostone/blockstates/signal_transmitter.json, src/main/resources/assets/aerostone/models/item/signal_transmitter.json
Do:
- Follow "Art" in Decisions. In a new Blockbench project with one 16x16x16 cube, paint two textures:
  - `signal_transmitter_side`: a dark stone casing with a lighter frame and a red emitter, such as a lit core behind a grille or outward arcs.
  - `signal_transmitter_top`: the same casing with a mounting pad where a dispatcher sits.
- Save `art/signal_transmitter.bbmodel` and both PNGs.
- Hand-write the block model: `{"parent": "minecraft:block/cube_column", "textures": {"end": "aerostone:block/signal_transmitter_top", "side": "aerostone:block/signal_transmitter_side"}}`.
- The blockstate becomes `{"variants": {"": {"model": "aerostone:block/signal_transmitter"}}}`. The item model becomes `{"parent": "aerostone:block/signal_transmitter"}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' signal_transmitter`
Status: todo

## Step 8: Signal Receiver art
Files: art/signal_receiver.bbmodel, src/main/resources/assets/aerostone/textures/block/signal_receiver_side.png, src/main/resources/assets/aerostone/textures/block/signal_receiver_top.png, src/main/resources/assets/aerostone/models/block/signal_receiver.json, src/main/resources/assets/aerostone/blockstates/signal_receiver.json, src/main/resources/assets/aerostone/models/item/signal_receiver.json
Do:
- Work as in Step 7. Open `art/signal_transmitter.bbmodel` and reuse its casing and frame, so the two read as a pair.
  - `signal_receiver_side`: the casing with a blue lens or inward arcs.
  - `signal_receiver_top`: the casing with a mounting pad where a receiver connector sits.
- The block model is `cube_column` with `aerostone:block/signal_receiver_top` as `end` and `aerostone:block/signal_receiver_side` as `side`.
- The blockstate becomes `{"variants": {"": {"model": "aerostone:block/signal_receiver"}}}`. The item model becomes `{"parent": "aerostone:block/signal_receiver"}`.
Done when: `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' signal_receiver`
Status: todo

## Step 9: In-game check of the rules and the art
Files: none expected (only files from Steps 2-8, if a check or a screenshot shows a problem)
Do:
- Run the `Done when` commands, the world check with the Bash tool's 10-minute timeout. The world check is Step 2's, now with every model and texture in place. It also fails on any ERROR line, or any WARN that names an aerostone resource, in the fresh log.
- Then look at the art in the game:
  - In the same kind of world, place every block. Put a connector of each type upright and one on a wall (`server setblock … [facing=north]` against a stone block), with both devices beside them.
  - Give all six items so they show on the hotbar.
  - Take Blockpilot screenshots (`face <pos>`, `camera at <pos> look <pos>`, `screenshot crop=…`) and read the PNG paths they return.
  - Fix stretched UVs, wrong rotations on walls, or a clipped or tiny inventory icon in Blockbench as in Steps 4-8, then re-run the checks.
  - Finish with `quit`.
- Give the user this in-world checklist (things the scripts don't cover):
  1. JEI lists the three connector recipes, and each connector drops itself when broken.
  2. In survival, these show "Can't connect these" and cost no coil: a second dispatcher on a relay, a second wire on a receiver, and receiver to receiver.
  3. The art looks right by day and by night, on walls and ceilings, and in the hand.
  4. Sable regression check: on a moving sub-level, a transmitter, dispatcher, relay, receiver connector and Signal Receiver chain still shows its value.
Done when: `sh -c 'B=run/blockpilot/blockpilot; mkdir -p build; touch build/smoke-start; nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 & G=$!; $B --wait-ready 300 "delete world aerostone-connectors" > /dev/null 2>&1; $B --timeout 180 "create world aerostone-connectors flat; server tp @p 0.5 ~ 0.5; server setblock ~1 ~-1 ~ aerostone:signal_transmitter; server data merge block ~1 ~-1 ~ {signal:200}; server setblock ~1 ~ ~ aerostone:dispatcher_connector[facing=up]; server setblock ~-1 ~-1 ~ aerostone:signal_receiver; server setblock ~-1 ~ ~ aerostone:receiver_connector[facing=up]; server setblock ~ ~ ~2 aerostone:relay_connector[facing=up]; server setblock ~ ~ ~-2 aerostone:dispatcher_connector[facing=up]; server setblock ~2 ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~-2 ~ ~2 aerostone:receiver_connector[facing=up]; server setblock ~-2 ~-1 ~-2 aerostone:signal_transmitter; server data merge block ~-2 ~-1 ~-2 {signal:250}; server setblock ~-2 ~ ~-2 aerostone:relay_connector[facing=up]; server give @p aerostone:wire_coil 16; select aerostone:wire_coil; use ~1,0,0; use ~0,0,2; wait 5t; server execute if data block ~ ~ ~2 links[0]; use ~0,0,-2; use ~0,0,2; wait 5t; server execute unless data block ~ ~ ~-2 links[0]; use ~0,0,2; use ~-1,0,0; wait 5t; server execute if data block ~-1 ~ ~ links[0]; use ~1,0,0; use ~-1,0,0; wait 5t; server execute unless data block ~-1 ~ ~ links[1]; use ~2,0,2; use ~-2,0,2; wait 5t; server execute unless data block ~2 ~ ~2 links[0]; use ~1,0,0; use ~2,0,2; wait 5t; server execute if data block ~2 ~ ~2 links[0]; use ~-2,0,-2; use ~0,0,2; wait 5t; server execute if data block ~-2 ~ ~-2 links[0]; use ~-1,-1,0; wait 10t; assert messages kind=actionbar match=signal:*200 count>=1" > build/inworld.out 2>&1; R=$?; $B --timeout 60 quit > /dev/null 2>&1; wait $G; cat build/inworld.out; test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"'` and `python3 -c 'import json,sys,glob; A="src/main/resources/assets/aerostone/"; L=lambda p: json.load(open(A+p+".json")); ok=lambda t: t.startswith("aerostone:") and (lambda b: b[:8]==b"\x89PNG\r\n\x1a\n" and b[16:24]==bytes([0,0,0,16]*2))(open(A+"textures/"+t[10:]+".png","rb").read()); ids=sys.argv[1:]; ms={i: L(("models/item/" if i=="wire_coil" else "models/block/")+i) for i in ids}; assert all(m.get("parent") in ("minecraft:block/block","minecraft:block/cube_column","minecraft:item/generated") for m in ms.values()), ms; ts={i: [t for t in m.get("textures",{}).values() if not t.startswith("#")] for i,m in ms.items()}; assert all(t and all(map(ok,t)) and any(x.split("/")[-1].startswith(i) for x in t) for i,t in ts.items()), ts; assert all({v["model"] for v in L("blockstates/"+i)["variants"].values()}=={"aerostone:block/"+i} and L("models/item/"+i)["parent"]=="aerostone:block/"+i for i in ids if i!="wire_coil"); assert all(sorted(L("blockstates/"+i)["variants"])==sorted("facing="+d for d in ("down","up","north","south","west","east")) for i in ids if i.endswith("_connector")); assert all(json.load(open("art/"+i+".bbmodel"))["textures"] for i in ids); p=glob.glob(A+"textures/**/*.png",recursive=True); assert len({open(f,"rb").read() for f in p})==len(p), "two textures are identical"; assert all(ms[i].get("elements") and all(all(6<=e[f][k]<=10 for f in ("from","to") for k in (0,2)) and 0<=e["from"][1] and e["to"][1]<=8 for e in ms[i]["elements"]) and max(e["to"][1] for e in ms[i]["elements"])==8 for i in ids if i.endswith("_connector")), "connector elements must fit [6,0,6]-[10,8,10] and reach y=8"' dispatcher_connector relay_connector receiver_connector signal_transmitter signal_receiver wire_coil` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'`
Status: todo
