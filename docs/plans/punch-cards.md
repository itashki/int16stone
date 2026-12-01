# Punch Cards, Punch Card Table and Schematicannon Support
Goal: A dyeable Punch Card item copies a Signal Circuit's design (not its sides) and writes it into another circuit. A Punch Card Table exports a card's design to a file on the client and imports a file back onto a card through the server, the way Create's schematic table does. Create's schematicannon prints circuits with their design, rotated correctly.
Decisions:
- One item, `punch_card`, with a new data component `aerostone:circuit` (`Aerostone.CIRCUIT_DESIGN`, `DataComponentType<CompoundTag>`, persistent `CompoundTag.CODEC`, network-synced `ByteBufCodecs.COMPOUND_TAG`). Empty = no component. Filled cards glint (`isFoil`) instead of having a second model or texture. We ruled out a second `filled_punch_card` item: it means more files and it gains nothing.
- The card holds the design only: `SignalCircuitBlockEntity.write(circuit)` without `signs` (the sides configuration) and `outputs`. Per-node runtime fields may stay in the tag, because loading goes through `applyDesign`, which resets them. That is the conservative reading of "circuit state": flip-flop and timer memory are not copied.
- Loading reuses `applyDesign` and keeps the target's own `signs`. Without them `read()` would fall back to the default signs and wipe the target's sides. Like an edit, loading keeps the survival rule that a newly added gate kind must be in the inventory (not consumed), so a card cannot bypass it. Memory of nodes whose id and kind match carries over, the same as with an edit.
- Click matrix, all in `PunchCardItem.useOn`. The circuit block passes every non-wrench item to default interaction, and a sneaking player skips the block entirely (see docs/notes.md "Block use"). On a circuit:
  - An empty card saves, sneaking or not.
  - A filled card loads only while sneaking; otherwise it does nothing (PASS).
  - Work happens on the server; feedback is an action-bar message (saved / loaded / missing parts).
- Writing a card: a single card is written in place, including in creative. From a stack, one card is split off and the filled card goes to the inventory, or is dropped if the inventory is full. Use `ItemUtils.createFilledResult(stack, player, filled, false)`; the 3-argument overload leaves the held stack untouched in creative (verified in the sources jar).
- Dyeing is vanilla only:
  - The card joins the item tag `#minecraft:dyeable`, so the built-in `crafting_special_armordye` recipe dyes it. That recipe copies the stack, so a filled card keeps its design.
  - The card colour is `DataComponents.DYED_COLOR`. It tints the grayscale model layer 0 through an item colour handler, like leather armour. Layer 1 (holes and edge) is not tinted, and an undyed card is not tinted at all.
- Clearing is a shapeless recipe `punch_card -> punch_card`. Its result has no components, so a filled card crafts to an empty one, and an empty card crafts to an empty card, which is harmless. Known limit: clearing also removes the dye. Keeping the dye would need a custom recipe class, which we ruled out; re-dyeing costs one dye. NeoForge's components ingredient cannot match "has any value", so a recipe that accepts only filled cards is not possible this way.
- Schematicannon, with no Java for the NBT part:
  - Add `data/create/tags/block/safe_nbt.json` (`replace: false`, `aerostone:signal_circuit`). Create then copies the full block entity NBT. Without Create the file is inert.
  - Rotation and mirroring: signs are per face, so a rotated schematic would put sides on the wrong faces. `create/CreateIntegration` registers a `MovedBlockTransformerRegistries.BLOCK_ENTITY_TRANSFORMERS` entry that permutes the faces through `StructureTransform`. The same entry covers circuits moved on contraptions.
  - We ruled out implementing `TransformableBlockEntity` on the core block entity: that would load a Create class without Create.
  - Gate items are not charged by the cannon, which matches the editor's has-but-not-consume rule.
  - Not in scope: connectors are not tagged, so their wires do not survive a print.
- Table: block `punch_card_table` with no block entity and a slotless `PunchCardTableMenu` (pattern: `SignalCircuitMenu`). It acts on the card in the main hand, which removes the need for an inventory, slots and dropping contents on break.
  - This is a smaller design than Create's table with its input and output slots. The user did not choose it; it is the conservative choice here.
  - Export is client-only. The design is already on the client through the synced component, so it is written to `<gameDir>/punchcards/<name>.nbt` with no packet.
  - Import sends one serverbound payload, `PunchCardUploadPayload(CompoundTag design)`. The server never stores a file: the card carries the data. We push back on Create-style server storage and chunked upload: a design is at most `MAX_NODES`/`MAX_WIRES`, the same size the editor already sends in `CircuitEditPayload`.
- Trust boundary: the server rebuilds every incoming tag as `card(read(tag))` and never stores raw client NBT. File names typed by the user are sanitised (no path separators) and never overwrite an existing file.

## Step 1: Face remap and schematicannon support
Files: src/main/java/com/aerostone/Circuit.java, src/test/java/com/aerostone/CircuitTest.java, src/main/java/com/aerostone/create/CreateIntegration.java, src/main/resources/data/create/tags/block/safe_nbt.json
Do:
- Add pure `Circuit.remapFaces(IntUnaryOperator to)`. `to` maps an old face ordinal (Direction order) to its new ordinal: the sign that was on face f moves to face `to(f)`.
- Test a Y rotation and a mirror (each sign follows its face, no sign lost or duplicated) and the identity (no change).
- Register a block entity transformer for `Aerostone.SIGNAL_CIRCUIT_BE`. It maps each Direction through the `StructureTransform`, in the same mirror/rotate order `StructureTransform.apply(BlockState)` uses for facings (check it in the jar). It must also handle rotation around a non-Y axis (contraptions), and it marks the entity changed.
- Timing: `register(bus)` runs from the `Aerostone` constructor, before `SIGNAL_CIRCUIT_BE` is bound. Do the registration in an `FMLCommonSetupEvent` listener (inside `enqueueWork`) that `register(bus)` adds; calling `.get()` earlier crashes startup whenever Create is installed.
- Add the `safe_nbt` tag file.
Done when: `nix develop -c ./gradlew test --tests 'com.aerostone.CircuitTest'`; `grep -q aerostone:signal_circuit src/main/resources/data/create/tags/block/safe_nbt.json`; `grep -q FMLCommonSetupEvent src/main/java/com/aerostone/create/CreateIntegration.java`
Status: todo

## Step 2: Punch Card item and circuit save/load
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/PunchCardItem.java, src/main/java/com/aerostone/SignalCircuitBlockEntity.java, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- Register `CIRCUIT_DESIGN` and the `punch_card` item (`PUNCH_CARD`, stacks to 64), and add it to the creative tab.
- On `SignalCircuitBlockEntity`, add:
  - `static CompoundTag card(Circuit c)`: the design without `signs` and `outputs`.
  - `boolean applyCard(CompoundTag card, Player player)`: a copy with this circuit's current `signs` put in, passed to `applyDesign`.
- `PunchCardItem` implements the click matrix and the card-writing rule in Decisions, with `isFoil` when the component is present.
- Add lang entries for the item and the three action-bar messages.
Done when: `nix develop -c ./gradlew test`; `grep -q punch_card src/main/resources/assets/aerostone/lang/en_us.json`
Status: todo

## Step 3: Punch Card assets, dyeing and recipes
Files: art/PunchCardTextures.java, src/main/resources/assets/aerostone/textures/item/punch_card.png, src/main/resources/assets/aerostone/textures/item/punch_card_overlay.png, src/main/resources/assets/aerostone/models/item/punch_card.json, src/main/resources/data/minecraft/tags/item/dyeable.json, src/main/resources/data/aerostone/recipe/punch_card.json, src/main/resources/data/aerostone/recipe/punch_card_clear.json, src/main/java/com/aerostone/client/AerostoneClient.java
Do:
- Textures: write a generator in the style of `art/GateTextures.java` (run as `java art/PunchCardTextures.java`) that draws two 16x16 layers. `punch_card` is a light grayscale card body, tinted. `punch_card_overlay` holds the punched holes and the edge, not tinted.
- Model: `minecraft:item/generated` with layer0 = body and layer1 = overlay.
- Dyeing: add `aerostone:punch_card` to `dyeable.json` (`replace: false`). In `AerostoneClient`, register an item colour handler for `PUNCH_CARD`: tint index 0 gets `DyedItemColor.getOrDefault(stack, -1)`, any other index -1. Mirror vanilla's leather armour handler in `ItemColors` for the alpha handling.
- Recipes: shapeless paper + redstone gives 1 `punch_card`. Shapeless `punch_card` gives `punch_card`, which clears it (see Decisions).
Done when: `nix develop -c ./gradlew test`; `test -f src/main/resources/assets/aerostone/textures/item/punch_card_overlay.png`; `grep -q aerostone:punch_card src/main/resources/data/minecraft/tags/item/dyeable.json`; `test -f src/main/resources/data/aerostone/recipe/punch_card_clear.json`
Status: todo

## Step 4: In-world check for punch cards
Files: scripts/inworld-punchcard.sh
Do: Write the script in the style of `scripts/inworld-circuit.sh` (it starts the client itself and exits non-zero on any failed check). It covers:
- Circuit A, set by `data merge` to an ADD design with non-default signs.
- An empty card `use`d on A becomes filled: the held card's `aerostone:circuit` component has nodes and no `signs`.
- Circuit B, with different signs and an empty design: `use <B> sneak` with the filled card (see docs/notes.md "Blockpilot") leaves B with A's nodes and B's own `signs` unchanged.
- A filled card `use`d on a third, empty circuit without sneaking changes nothing.
- A dyed card (given with `dyed_color`) still saves and loads.
Fix any bug the script finds in step 2's code.
Done when: `sh scripts/inworld-punchcard.sh`
Status: todo

## Step 5: Punch Card Table block, menu and upload payload
Files: src/main/java/com/aerostone/PunchCardTableBlock.java, src/main/java/com/aerostone/PunchCardTableMenu.java, src/main/java/com/aerostone/PunchCardUploadPayload.java, src/main/java/com/aerostone/Aerostone.java, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- Registration: register the block, item and menu (`PUNCH_CARD_TABLE`, `PUNCH_CARD_TABLE_ITEM`, `PUNCH_CARD_TABLE_MENU`); the menu carries the table pos the way `SIGNAL_CIRCUIT_MENU` does. Add the item to the creative tab.
- Opening: right-click with any item or an empty hand opens the menu through `useWithoutItem`; `useItemOn` passes, so a held card still opens it.
- `PunchCardTableMenu` is slotless, and `stillValid` checks the distance to the table.
- `PunchCardUploadPayload(CompoundTag design)` is a playToServer payload registered like `CircuitEditPayload`. Its handler is enqueued and requires that the open menu is a valid `PunchCardTableMenu` and that the main hand holds a `punch_card`. It then writes `card(read(design))` onto that card with the card-writing rule; an import overwrites a filled card and keeps its dye.
- Add lang entries for the block and the screen strings step 6 uses.
Done when: `nix develop -c ./gradlew test`; `grep -q PunchCardUploadPayload::register src/main/java/com/aerostone/Aerostone.java`
Status: todo

## Step 6: Punch Card Table screen with file export and import
Files: src/main/java/com/aerostone/client/PunchCardTableScreen.java, src/main/java/com/aerostone/client/AerostoneClient.java
Do: Register the screen for `PUNCH_CARD_TABLE_MENU`. All file IO stays in `client/`. The directory is `FMLPaths.GAMEDIR/punchcards`, created when the screen opens. The screen:
- Lists its `*.nbt` files, sorted, in a scrollable, selectable list.
- Import: enabled when a file is selected and the main hand holds a punch card. Reads the file with `NbtIo.readCompressed` and a bounded `NbtAccounter`, then sends `PunchCardUploadPayload(SignalCircuitBlockEntity.card(read(tag)))`, so the payload is never larger than an editor save.
- Export: enabled when the held card is filled. Takes a name from an `EditBox`, keeps only `[A-Za-z0-9_-]` (empty becomes `card`), adds `_2`, `_3` and so on if the name exists, writes the component with `NbtIo.writeCompressed`, and refreshes the list.
- IO errors show as a red status line and never crash.
Done when: `nix develop -c ./gradlew test`; `grep -q punchcards src/main/java/com/aerostone/client/PunchCardTableScreen.java`
Status: todo

## Step 7: Punch Card Table assets
Files: art/PunchCardTextures.java, src/main/resources/assets/aerostone/textures/block/punch_card_table_top.png, src/main/resources/assets/aerostone/textures/block/punch_card_table_side.png, src/main/resources/assets/aerostone/blockstates/punch_card_table.json, src/main/resources/assets/aerostone/models/block/punch_card_table.json, src/main/resources/assets/aerostone/models/item/punch_card_table.json, src/main/resources/data/aerostone/loot_table/blocks/punch_card_table.json, src/main/resources/data/aerostone/recipe/punch_card_table.json
Do:
- Textures: extend the generator to draw a table top (a card on wood) and a wood side.
- Models: the block model is a full cube using `minecraft:block/cube_bottom_top`, with the oak planks texture on the bottom. The item model inherits the block model.
- Loot: the block drops itself.
- Recipe: shaped, a punch card over a crafting table, between two redstone.
Done when: `nix develop -c ./gradlew test`; `test -f src/main/resources/assets/aerostone/blockstates/punch_card_table.json`; `test -f src/main/resources/data/aerostone/loot_table/blocks/punch_card_table.json`
Status: todo

## Step 8: Docs
Files: docs/architecture.md
Do:
- Add the Punch Card (dyeable), the table (held card, client `punchcards/` folder) and the schematicannon support (safe_nbt tag, face transformer, wires not kept) to "Where things live" and "Current features". Name `scripts/inworld-punchcard.sh` there.
- Update the circuit "Known gaps" line: a card now saves a design, but breaking the block still loses it.
Done when: `grep -q -i "punch card" docs/architecture.md`; `grep -q inworld-punchcard docs/architecture.md`
Status: todo
