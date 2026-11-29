# Portable Signal Reader, Wrench, own creative tab, one item per coil colour
Goal: Add a Portable Signal Reader that shows the signal on the hanging wire you aim at, once per click or live while the button is held, and a Wrench that is now the only way to open the Signal Emitter GUI. Move every mod item into an Aerostone creative tab, split the coloured Wire Coil into 16 items so JEI lists each colour, and let middle-click on a hanging wire pick its coil.
Decisions:
- Coil colours today: they are one item (`wire_coil`) with a `minecraft:base_color` component. JEI collapses components unless a subtype plugin registers them, and JEI is only a `runtimeOnly` dependency here, so it has no API to compile against. The user asked for separate items, so the plan registers 16 `<color>_wire_coil` items (`DyeColor.getName()` order, e.g. `light_blue_wire_coil`) and drops the component. Ruled out: a JEI subtype plugin (it would add a compile dependency and leave one item in the recipe book).
- Ids: `wire_coil` gets an alias to `black_wire_coil` (`ITEMS.addAlias`, see docs/notes.md), so saved stacks of the old id load as black coils. Dyed stacks already in inventories become black, because their colour lived in the component. Placed wires are unaffected: links store channel ints, not items.
- The colour lives on the item: `WireCoilItem` takes a `DyeColor` (null for multi and big). `WireCoilItem.coil(int channel)` and `WireCoilItem.color(ItemStack)` keep their signatures and are still the only colour-to-item mapping. The name keeps the shared `item.aerostone.wire_coil.colored` key, so no new lang lines are needed per colour. All 16 items share the existing `wire_coil` / `wire_coil_wire` textures, tinted on layer 1.
- Recipes take any coloured coil through an item tag `aerostone:wire_coils` (the 16 items). Dye recipes and the multi coil recipe use the tag.
- Creative tab: one `aerostone` tab registered through `DeferredRegister<CreativeModeTab>`, and the items leave the Redstone tab. The Signal Gearbox joins the tab from `CreateIntegration` when Create is loaded. The user asked for the mod's own tab, so moving the items out is the conservative reading.
- Pick-block: vanilla `pickBlock()` never fires its input event on a MISS hit (docs/notes.md), so a wire in open air can't be caught there. A client `ClientTickEvent.Pre` handler runs before `handleKeybinds`. When `ConnectorBlockEntity.pick(player)` hits a wire, it drains `keyPickItem.consumeClick()` itself and repeats vanilla's creative and survival tail with `WireCoilItem.coil(channel)`. Otherwise it leaves the clicks for vanilla. It needs no packet: links and `LOADED_CONNECTORS` exist on the client, and `pick` already stops at a nearer block.
- Portable reader: uses `Item.use`, `startUsingItem` and `onUseTick` (server side), not the `RightClickItem` event, because `useOnWire` cancels the click and a cancelled click can't start a held use. A click shows one reading on the action bar. Holding refreshes it every tick, so a changing value shows live. Releasing ends the use. Like a spyglass, it slows the player while held. Reading: run the `SignalNetwork.signals` search from the picked wire's end (`hit.end()`). A coloured wire of channel c shows channel c's value or "no signal". A multi or big wire shows every channel that has a signal, or "no signal".
- Wrench: a plain `Item` (stack size 1). The emitter opens its menu only from `useItemOn` with a wrench in hand. An empty hand or any other item passes to the default interaction. `scripts/inworld-signal.sh` sets emitters with `data merge`, so it still works.
- Item ids: `portable_signal_reader`, `wrench`. Recipes: the reader is shapeless `aerostone:reader` + `minecraft:iron_ingot`. The wrench is shaped `I I` / ` I ` / ` I ` of iron ingots.
- Skipped: reading a connector block with the portable reader (only hanging wires, as asked), a Create wrench tag, migrating dyed stacks, and an in-world script for the new items.

## Step 1: Aerostone creative tab
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/create/CreateIntegration.java, src/main/resources/assets/aerostone/lang/en_us.json
Do: Register a creative mode tab `aerostone` (title `itemGroup.aerostone` = "Aerostone", icon the connector) listing the items in today's Redstone-tab order. Remove the Redstone-tab listeners in both files. The gearbox is added to the new tab only when Create is loaded. Expose the tab as `Aerostone.TAB` (a `DeferredHolder<CreativeModeTab, CreativeModeTab>`) so later steps and `CreateIntegration` can key on it.
Done when: `nix develop -c ./gradlew test` and `! grep -rq REDSTONE_BLOCKS src/main/java` and `grep -q itemGroup.aerostone src/main/resources/assets/aerostone/lang/en_us.json`
Status: done

## Step 2: One item per coil colour (code and item models)
Files: src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/client/AerostoneClient.java, src/main/resources/assets/aerostone/models/item/<color>_wire_coil.json (16; `git mv` wire_coil.json to black_wire_coil.json), src/main/resources/assets/aerostone/lang/en_us.json
Do: Replace `WIRE_COIL` with `Aerostone.WIRE_COILS`, 16 holders indexed by `DyeColor.getId()`, registered as `<color>_wire_coil`. Add the `wire_coil` to `black_wire_coil` alias before registering. `WireCoilItem` carries its `DyeColor`, drops the `BASE_COLOR` default component, and reads its colour from the item. `coil(channel)` returns the matching item with no components. `getName` uses the fixed key `item.aerostone.wire_coil.colored`. Register the layer-1 tint for all 16 items. The 16 item model files are identical copies of today's `wire_coil.json`. The tab lists the 16 coils in colour order, as before. Remove the now-unused `item.aerostone.wire_coil` lang line. The 16 model files are mechanical copies (write them with a loop), so they don't count against the step size.
Done when: `nix develop -c ./gradlew test` and `! grep -rq "BASE_COLOR\|\bWIRE_COIL\b" src/main/java` and `test $(ls src/main/resources/assets/aerostone/models/item/*_wire_coil.json | grep -vc "multi_\|big_") -eq 16`
Status: todo

## Step 3: Coil tag and recipes
Files: src/main/resources/data/aerostone/tags/item/wire_coils.json, src/main/resources/data/aerostone/recipe/dye/*.json (16), src/main/resources/data/aerostone/recipe/wire_coil.json, src/main/resources/data/aerostone/recipe/multi_wire_coil.json
Do: Tag `aerostone:wire_coils` lists the 16 coloured coils. Each dye recipe takes `#aerostone:wire_coils` + its dye and yields `aerostone:<color>_wire_coil` with no components. The base recipe yields `black_wire_coil`. The multi coil recipe takes the tag. Keep the recipe file names (they are recipe ids). The 16 dye recipes differ only in the colour; write them with a loop.
Done when: `nix develop -c ./gradlew test` and `! grep -rq "aerostone:wire_coil\"\|base_color" src/main/resources/data` and `for f in src/main/resources/data/aerostone/recipe/dye/*.json src/main/resources/data/aerostone/tags/item/wire_coils.json; do python3 -m json.tool "$f" >/dev/null || exit 1; done`
Status: todo

## Step 4: Middle-click picks a hanging wire's coil
Files: src/main/java/com/aerostone/client/AerostoneClient.java (or a new client class on the game bus), src/main/java/com/aerostone/ConnectorBlockEntity.java
Do: On `ClientTickEvent.Pre`, with a player, a level and no screen open, call `ConnectorBlockEntity.pick(player)`. On a hit, drain `options.keyPickItem.consumeClick()`. If it had a click, apply vanilla's pick tail (docs/notes.md) to `WireCoilItem.coil(channel)`: creative puts it in the selected slot, survival selects or swaps in a matching stack and otherwise does nothing. No hit leaves the clicks for vanilla. Add `int channel()` to `ConnectorBlockEntity.Hit`, or an equivalent accessor, for this step and Step 7. Make sure the handler is on the game event bus: `AerostoneClient`'s other handlers are mod-bus events.
Done when: `nix develop -c ./gradlew test` and `grep -rq keyPickItem src/main/java/com/aerostone/client`
Status: todo

## Step 5: Wrench opens the emitter GUI
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/SignalEmitterBlock.java, src/main/resources/assets/aerostone/models/item/wrench.json, src/main/resources/assets/aerostone/textures/item/wrench.png, art/wrench.bbmodel, src/main/resources/data/aerostone/recipe/wrench.json, src/main/resources/assets/aerostone/lang/en_us.json
Do: Register `Aerostone.WRENCH` (`wrench`, "Wrench", stack size 1) and list it in the tab after the Wire Cutter. `SignalEmitterBlock` opens its menu only on `useItemOn` with the wrench. Remove `useWithoutItem`. Other items and an empty hand fall through to the default interaction. Make the 16x16 texture the way `wire_cutter` was made: Blockbench through MCP, with the source in `art/`. If Blockbench is not reachable, write the PNG directly and skip the `.bbmodel`, and say so in the commit.
Done when: `nix develop -c ./gradlew test` and `test -f src/main/resources/assets/aerostone/textures/item/wrench.png` and `! grep -q useWithoutItem src/main/java/com/aerostone/SignalEmitterBlock.java`
Status: todo

## Step 6: Wire reading helpers
Files: src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/SignalNetwork.java, src/test/java/com/aerostone/SignalNetworkTest.java
Do: Add a public `int[] networkSignals()` on `ConnectorBlockEntity` that runs the search `serverTick` runs today, and have `serverTick` use it. Add a pure static `SignalNetwork.shownChannels(int wireChannel, int[] signals)` returning `List<Integer>`. It lives in `SignalNetwork` so the test loads no Minecraft classes. A colour channel c gives `[c]`, even when it has no signal. `MULTI` and `BIG` give every channel whose value is not `NONE`, in channel order. Cover it in `SignalNetworkTest`, including a channel holding `NONE`.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.SignalNetworkTest`
Status: todo

## Step 7: Portable Signal Reader
Files: src/main/java/com/aerostone/PortableReaderItem.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/models/item/portable_signal_reader.json, src/main/resources/assets/aerostone/textures/item/portable_signal_reader.png, art/portable_signal_reader.bbmodel, src/main/resources/data/aerostone/recipe/portable_signal_reader.json, src/main/resources/assets/aerostone/lang/en_us.json
Do: `PortableReaderItem` ("Portable Signal Reader", stack size 1, in the tab after the Reader) does three things:
- `use`: when `ConnectorBlockEntity.pick(player)` hits a wire, start using and show the reading. Otherwise pass.
- use duration: effectively unbounded, with no use animation.
- `onUseTick`: on the server, re-pick and re-show every tick. Aiming off any wire shows nothing new.
The reading is `hit.end().networkSignals()` filtered by `SignalNetwork.shownChannels(hit.channel(), ...)`, shown on the action bar. It uses colour names from `color.minecraft.<name>`, values as ints, and one "no signal" text for `NONE` or an empty list. Make the texture as in Step 5.
Done when: `nix develop -c ./gradlew test` and `test -f src/main/resources/assets/aerostone/textures/item/portable_signal_reader.png` and `grep -q portable_signal_reader src/main/resources/assets/aerostone/lang/en_us.json`
Status: todo

## Step 8: Architecture map
Files: docs/architecture.md
Do: Update the map. The entry point registers the `aerostone` creative tab, not the Redstone tab. Coils are 16 `<color>_wire_coil` items plus multi and big, and the `wire_coil` alias and `aerostone:wire_coils` tag replace `base_color`. Add `PortableReaderItem` and the wrench (the emitter GUI needs it), and the client pick-block handler under `client/`. Point to this plan under Current features.
Done when: `grep -q PortableReaderItem docs/architecture.md && grep -q wire_coils docs/architecture.md && ! grep -q "Redstone creative tab" docs/architecture.md`
Status: todo
