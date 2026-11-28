# Signal wires: connectors, wire coils, transmitter and receiver
Goal: Add Immersive-Engineering-style signal wiring to Aerostone. A connector mounts on a block face, and a wire coil links two connectors with a visible sagging wire. A Signal Transmitter has a GUI that sets a 0-256 value, and a Signal Receiver shows the value its wire network carries. Every new block and item gets a survival recipe, and the dev client (`runClient`) also loads JEI and WTHIT to make testing easier.
Decisions:
- Signal range is 0-256 as asked, using one constant `SignalNetwork.MAX_SIGNAL = 256` (257 levels). If 0-255 (one byte) was meant, changing that constant is the whole fix. Both limits fit the menu sync (a short) and the container-button packet (a VAR_INT, checked).
- Topology follows IE, with a single connector block:
  - It mounts on any sturdy face and pops off like a torch when that block goes.
  - `FACING` is the direction it points. The block it sits on is `pos.relative(facing.getOpposite())`. Every step uses this convention.
  - To make a wire, right-click connector A and then connector B with a Signal Wire Coil. Wires reach at most 16 blocks and cost one coil each. A broken connector drops one coil per wire.
  - A connector on a transmitter feeds the transmitter's value into the network. On any other block it only relays.
- A network's value is the highest transmitter value reachable over wires: redstone-like "max wins", with no loss over distance.
  - It is worked out on demand when a receiver is right-clicked, by a breadth-first search from the connectors mounted on that receiver.
  - Nothing ticks and no network state is cached, so nothing goes stale when wires or chunks change. Connectors in unloaded chunks are skipped.
  - The search is a pure generic function in `SignalNetwork` with no Minecraft types. JUnit can then test it without Minecraft's bootstrap; loading any Block or BlockEntity subclass would set up the registries.
- The receiver shows the signal as an action-bar message when right-clicked. It has no block entity.
- The transmitter GUI is a vanilla container menu with no slots. `ContainerData` syncs the value to the client. The screen sends the typed value as the container button id through vanilla `clickMenuButton`, and the server checks its range. No custom network channel is needed.
- The pending wire start lives on the coil stack as a `GlobalPos` data component, because 1.21.1 items have no NBT.
- Wire rendering:
  - A block entity renderer (BER) on the connector draws each wire from its lower-`asLong` end as two crossed `RenderType.leash()` ribbons with a parabolic sag.
  - The render box is `INFINITE_EXTENT_AABB` and `shouldRenderOffScreen` returns true. Forge 52 frustum-checks `getRenderBoundingBox` and vanilla culls by section (both checked), so a wire would otherwise vanish when its end is off-screen.
- Art reuses vanilla models and textures only, so there are no new PNGs:
  - transmitter: lit redstone lamp
  - receiver: target block
  - connector: terracotta post with a copper top
  - coil: the lead item
  - Custom art can come later through Blockbench or Pixelorama (see CLAUDE.md).
- Code layout:
  - Registrations live in `Aerostone.java`. FML 52 first tries a constructor that takes `FMLJavaModLoadingContext` (checked).
  - Client-only classes live in `com.aerostone.client` behind `@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = MOD)`, so a dedicated server never loads them.
  - Blocks are `extends Block implements EntityBlock`. `BaseEntityBlock` renders INVISIBLE in 1.21.1 (checked).
  - Block subclass names must end in `Block` and Item subclass names in `Item`, or vanilla logs an ERROR in dev (checked).
- The dev-run mods are `runtimeOnly`, so they never go into the mod jar or `mods.toml`.
  - Forge 52 uses Mojang names in production too (`ForgeProdLaunchHandler.getNaming()` returns "mcp"), so published Forge 1.21.1 jars load in dev with no deobf step. FG7 has no deobf step anyway.
  - JEI 19.76.1.483 needs its MezzConfig 0.7.1 library mod. Both come from maven.blamejared.com.
  - JEI is `transitive = false`. Its POM also lists jei-common/lib/gui, which are already inside the forge jar and would duplicate packages.
  - JEI declares minecraft `[1.21,1.21.1)`. It loads only because FML's VersionSupportMatrix accepts 1.21 mods on 1.21.1 (checked). The smoke run proves it loaded.
  - The most popular WAILA successor, Jade, has no MinecraftForge 1.21.1 build (Modrinth lists only NeoForge and Fabric for 1.21.1). The WAILA mod here is therefore WTHIT forge-12.10.3, with its required badpackets forge-0.8.2, from Modrinth's maven.
  - `exclusiveContent` keeps each third-party group on its own repo.
- How it is verified:
  - JUnit covers the network search.
  - A timed `runClient` smoke run (Step 9) checks mod loading, registries, client setup and models.
  - Recipes and loot tables load only with a world, so they get structural checks here and an in-world check by the user.
- Usage: right-clicking the transmitter opens its GUI and right-clicking the receiver shows the value. To place a connector on either one, sneak-right-click, as with a furnace.
- References for builders:
  - Mojang-named Minecraft and Forge classes for `javap` are in `~/.gradle/caches/minecraftforge/forgegradle/mavenizer/caches/forge/net/minecraftforge/forge/1.21.1-52.1.20/official/1.21.1/recompiled.jar`.
  - Vanilla assets and data are in `~/.gradle/caches/minecraftforge/forgegradle/mavenizer/caches/minecraft_tasks/1.21.1/client.jar`.
  - `unzip` is not installed, so read the jars with Python's `zipfile`.
- Not built (not asked):
  - a live on-block receiver display
  - a WTHIT tooltip plugin showing transmitter and receiver values (WTHIT shows only block names)
  - vanilla redstone input or output on connectors
  - IE's 16 colour channels
  - wire line-of-sight checks
  - coil cost based on wire length
  - custom textures
  - pickaxe mineable tags (the blocks break fine by hand)
  - recipe-book advancements (JEI shows the recipes)
  - a custom creative tab (items go in the vanilla Redstone Blocks tab)

## Step 1: Unit-test setup and the network search
Files: build.gradle, src/main/java/com/aerostone/SignalNetwork.java, src/test/java/com/aerostone/SignalNetworkTest.java
Do:
- `build.gradle`:
  - Add to `dependencies`: `testImplementation platform('org.junit:junit-bom:5.14.5')`, `testImplementation 'org.junit.jupiter:junit-jupiter'` and `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'`. Gradle 9 no longer adds the launcher itself.
  - Add `tasks.named('test') { useJUnitPlatform() }`.
  - Change nothing else.
- `SignalNetwork.java`:
  - `public final class SignalNetwork` with only `java.util` imports and no Minecraft types.
  - `public static final int MAX_SIGNAL = 256;`
  - `public static <T> int maxSignal(T start, Function<T, ? extends Collection<T>> links, ToIntFunction<T> source)`: a breadth-first search from `start` with a visited `HashSet`. It returns the highest `source` over every node reached, including `start`, or 0 if there is none.
  - A one-line class comment: a network carries the strongest source reachable over wires (redstone-like max wins, no loss over distance).
- `SignalNetworkTest.java` (JUnit 5): use String nodes, with links and sources backed by Maps. Cover three cases:
  - two sources (10 and 200) in one chain give 200
  - a node with no links and source 0, with a separate network holding 255, gives 0
  - a cycle a-b-c-a with source 42 on c gives 42 (the search terminates)
Done when: `nix develop -c ./gradlew test --tests com.aerostone.SignalNetworkTest`
Status: done

## Step 2: Connector block
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/resources/assets/aerostone/blockstates/connector.json, src/main/resources/assets/aerostone/models/block/connector.json, src/main/resources/assets/aerostone/models/item/connector.json, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/loot_table/blocks/connector.json
Do:
- `Aerostone.java`:
  - Add `public Aerostone(FMLJavaModLoadingContext context)`, with `IEventBus bus = context.getModEventBus()`.
  - Add static `DeferredRegister`s for `Registries.BLOCK`, `Registries.ITEM` and `Registries.BLOCK_ENTITY_TYPE`, each created with `MODID` and registered on `bus`.
  - Add `RegistryObject`s:
    - `CONNECTOR`, the block "connector": `new ConnectorBlock(BlockBehaviour.Properties.of().strength(0.5f).noOcclusion())`
    - `CONNECTOR_ITEM`: `new BlockItem(CONNECTOR.get(), new Item.Properties())`
    - `CONNECTOR_BE`: `BlockEntityType.Builder.of(ConnectorBlockEntity::new, CONNECTOR.get()).build(null)`
  - On `bus`, add one `BuildCreativeModeTabContentsEvent` listener that accepts `CONNECTOR_ITEM` when `event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS`. Later steps add their items to this same listener.
- `ConnectorBlock extends Block implements EntityBlock`:
  - Property `BlockStateProperties.FACING`, defaulting to UP.
  - Copy vanilla `AmethystClusterBlock`'s mechanics, without waterlogging:
    - `getStateForPlacement` uses `ctx.getClickedFace()` and returns null unless the state `canSurvive`.
    - `canSurvive` checks `level.getBlockState(attached).isFaceSturdy(level, attached, facing)`.
    - `updateShape` returns air when `direction == facing.getOpposite()` and the block can no longer survive.
    - `getShape` gives a 4 px post from the mounted face to the block center: `Block.box(6, 0, 6, 10, 8, 10)` for UP, rotated for the other five facings.
  - `newBlockEntity` returns `new ConnectorBlockEntity(pos, state)`.
  - 1.21.1 signatures (all `protected`): `canSurvive(BlockState, LevelReader, BlockPos)`, `updateShape(BlockState, Direction, BlockState, LevelAccessor, BlockPos, BlockPos)` and `getShape(BlockState, BlockGetter, BlockPos, CollisionContext)`.
- `ConnectorBlockEntity`:
  - A `HashSet<BlockPos> links` with a `links()` getter.
  - `link(BlockPos)` and `unlink(BlockPos)`: when the set changes, call `setChanged()` and `level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS)`.
  - `saveAdditional` and `loadAdditional(CompoundTag, HolderLookup.Provider)` store the links as a long array "links" via `BlockPos.asLong` and `BlockPos.of`. Always write the array, even when empty. Clear the set before loading.
  - Override `getUpdateTag(HolderLookup.Provider)` to return `saveWithoutMetadata(registries)`, and `getUpdatePacket()` to return `ClientboundBlockEntityDataPacket.create(this)`. Forge's default client handlers then call `loadWithComponents`.
- Assets:
  - Blockstate: copy the six `facing=` variants and their x/y rotations from vanilla `assets/minecraft/blockstates/amethyst_cluster.json`, with model `aerostone:block/connector`.
  - Block model:
    - parent `minecraft:block/block`, with one element from [6,0,6] to [10,8,10]
    - sides and bottom use `minecraft:block/terracotta`, with `"cullface": "down"` on the bottom
    - the top uses `minecraft:block/copper_block`
    - particle is terracotta
    - The wire attaches at the post's top center, which is the block center for every facing.
  - Item model: `{"parent": "aerostone:block/connector"}`.
  - Lang: `"block.aerostone.connector": "Signal Connector"`.
  - Loot table: copy vanilla `data/minecraft/loot_table/blocks/target.json` with the name `aerostone:connector`. The 1.21 folder is singular: `loot_table/`, not `loot_tables/`.
Done when: `nix develop -c ./gradlew test` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'` and `python3 -c 'import json; v=json.load(open("src/main/resources/assets/aerostone/blockstates/connector.json"))["variants"]; assert sorted(v)==sorted("facing="+d for d in ("down","up","north","south","west","east")), v'` and `test -f src/main/resources/data/aerostone/loot_table/blocks/connector.json` and `test -f src/main/resources/assets/aerostone/models/item/connector.json`
Status: done

## Step 3: Wire coil linking
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/resources/assets/aerostone/models/item/wire_coil.json, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- `Aerostone.java`:
  - Add a `DeferredRegister` for `Registries.DATA_COMPONENT_TYPE`, registered on `bus`.
  - Add `LINK_START` ("link_start"): `DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC).build()`.
  - Add `WIRE_COIL` ("wire_coil"): `new WireCoilItem(new Item.Properties())`, and add it to the creative listener.
- `WireCoilItem`, with `public static final int MAX_LENGTH = 16`, overrides `useOn(UseOnContext)`:
  - If the clicked block is not a connector, return PASS. On the client, return SUCCESS.
  - On the server, take `GlobalPos start = stack.remove(LINK_START.get())`. The second click always ends a pending wire, whatever the outcome.
  - If `start` is null: set `LINK_START` to `GlobalPos.of(level.dimension(), pos)` and show "start".
  - Otherwise check in this order. The cheap checks come before touching another chunk, because a creative client can forge component values.
    1. Different dimension: show "invalid".
    2. Same position: show "cancelled".
    3. `!start.pos().closerThan(pos, MAX_LENGTH)`: show "too_far".
    4. The block entity at `start.pos()` is not a `ConnectorBlockEntity`, or the two are already linked: show "invalid".
    5. Otherwise call `link` on both block entities, toward each other, then `stack.consume(1, player)` (a no-op in creative) and show "connected".
  - Show messages with `player.displayClientMessage(Component.translatable("message.aerostone.wire.<key>"), true)`, which uses the action bar. Return CONSUME on the server.
- `ConnectorBlock.onRemove(BlockState, Level, BlockPos, BlockState newState, boolean)`:
  - When `!level.isClientSide && !state.is(newState.getBlock())` and the block entity is a `ConnectorBlockEntity`:
    - call `unlink(pos)` on every linked `ConnectorBlockEntity`
    - drop `new ItemStack(WIRE_COIL.get(), links().size())` with `Containers.dropItemStack` (one coil back per wire)
  - Then call super, which removes the block entity.
- Assets:
  - Item model: `{"parent": "minecraft:item/lead"}`.
  - Lang:
    - `"item.aerostone.wire_coil": "Signal Wire Coil"`
    - `message.aerostone.wire.start`: "Wire start set"
    - `message.aerostone.wire.connected`: "Wire connected"
    - `message.aerostone.wire.cancelled`: "Wire cancelled"
    - `message.aerostone.wire.too_far`: "Too far: wires reach 16 blocks"
    - `message.aerostone.wire.invalid`: "Can't connect these"
Done when: `nix develop -c ./gradlew test` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'` and `python3 -c 'import json; l=json.load(open("src/main/resources/assets/aerostone/lang/en_us.json")); [l["message.aerostone.wire."+k] for k in ("start","connected","cancelled","too_far","invalid")]; l["item.aerostone.wire_coil"]'` and `test -f src/main/resources/assets/aerostone/models/item/wire_coil.json`
Status: done

## Step 4: Wire rendering
Files: src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/client/AerostoneClient.java, src/main/java/com/aerostone/client/ConnectorRenderer.java
Do:
- `ConnectorBlockEntity`: override Forge's `getRenderBoundingBox()` to return `INFINITE_EXTENT_AABB`. Forge's default falls back to the small collision box, so wires would be culled whenever the connector itself leaves view.
- `AerostoneClient`:
  - Annotate with `@Mod.EventBusSubscriber(modid = Aerostone.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)`.
  - Add a static `@SubscribeEvent` method for `EntityRenderersEvent.RegisterRenderers` that calls `event.registerBlockEntityRenderer(Aerostone.CONNECTOR_BE.get(), ConnectorRenderer::new)`.
- `ConnectorRenderer implements BlockEntityRenderer<ConnectorBlockEntity>`:
  - The constructor takes a `BlockEntityRendererProvider.Context`.
  - `shouldRenderOffScreen` returns true. Vanilla then moves the block entity to the global list, so a culled chunk section doesn't hide its wires.
  - `render`: the pose is already at the connector's block corner.
    - Only draw links where `be.getBlockPos().asLong() < other.asLong()`, so each wire is drawn once.
    - Add a code comment: `shortcut: a wire is drawn only from its lower end, so it is missing if that end's chunk is not loaded on the client; fine for 16-block wires`.
  - Wire shape:
    - It runs from (0.5, 0.5, 0.5) to `(other - pos) + 0.5` in 16 segments, with `y -= 4 * t * (1 - t) * 0.05f * length`.
    - Draw two ribbons, each from its own `buffers.getBuffer(RenderType.leash())` call:
      - one offset ±0.03 vertically
      - one offset ±0.03 horizontally, perpendicular to the wire's XZ direction (use the X axis for a vertical wire)
    - `leash()` is a TRIANGLE_STRIP type, and `BufferSource` ends the batch on every `getBuffer`, so separate strips never join (checked).
  - Each segment point adds two vertices: `addVertex(pose.last().pose(), x, y, z).setColor(0.6f, 0.05f, 0.05f, 1f).setLight(packedLight)`. The format is POSITION_COLOR_LIGHTMAP, so every vertex needs both colour and light.
Done when: `nix develop -c ./gradlew test` and `grep -q shouldRenderOffScreen src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q getRenderBoundingBox src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q registerBlockEntityRenderer src/main/java/com/aerostone/client/AerostoneClient.java`
Status: done

## Step 5: Signal transmitter with GUI
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/SignalTransmitterBlock.java, src/main/java/com/aerostone/SignalTransmitterBlockEntity.java, src/main/java/com/aerostone/SignalMenu.java, src/main/java/com/aerostone/client/SignalScreen.java, src/main/java/com/aerostone/client/AerostoneClient.java, src/main/resources/assets/aerostone/blockstates/signal_transmitter.json, src/main/resources/assets/aerostone/models/item/signal_transmitter.json, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/loot_table/blocks/signal_transmitter.json
Do:
- `Aerostone.java`:
  - Add `SIGNAL_TRANSMITTER` ("signal_transmitter", `strength(1.5f)`), its `BlockItem` and `SIGNAL_TRANSMITTER_BE`.
  - Add a `Registries.MENU` `DeferredRegister`, registered on `bus`, with `SIGNAL_MENU` = `new MenuType<>(SignalMenu::new, FeatureFlags.DEFAULT_FLAGS)`.
  - Add the item to the creative listener.
- `SignalTransmitterBlockEntity extends BlockEntity implements MenuProvider`:
  - `int signal`, saved as "signal", with a `signal()` getter.
  - A `ContainerData` field with count 1: `get` returns `signal`, and `set` stores it and calls `setChanged()`.
  - `getDisplayName()` returns the block's name.
  - `createMenu(id, inv, player)` returns `new SignalMenu(id, data, ContainerLevelAccess.create(level, worldPosition))`.
  - No client sync: receivers read the value on the server.
- `SignalTransmitterBlock extends Block implements EntityBlock`: `useWithoutItem(BlockState, Level, BlockPos, Player, BlockHitResult)` returns SUCCESS on the client. On the server it calls `player.openMenu(be)` and returns CONSUME, as vanilla's furnace does.
- `SignalMenu extends AbstractContainerMenu`, with no slots:
  - The client constructor `(int id, Inventory inv)` calls `this(id, new SimpleContainerData(1), ContainerLevelAccess.NULL)`.
  - The server constructor `(int id, ContainerData data, ContainerLevelAccess access)` calls `addDataSlots(data)`, which keeps the client copy in sync.
  - `signal()` returns `data.get(0)`.
  - `clickMenuButton(Player, int id)` is how the client sends a new value, so treat `id` as untrusted input: return false unless `0 <= id <= SignalNetwork.MAX_SIGNAL`; otherwise call `data.set(0, id)` and return true.
  - `stillValid` returns `stillValid(access, player, Aerostone.SIGNAL_TRANSMITTER.get())`. `quickMoveStack` returns `ItemStack.EMPTY`.
- `SignalScreen extends AbstractContainerScreen<SignalMenu>`:
  - Set `imageHeight = 60`.
  - `init()`:
    - Add an `EditBox` that accepts digits only (`setFilter(s -> s.matches("\\d{0,3}"))`), with the screen title as its narration label, and focus it with `setInitialFocus`.
    - Its responder takes any non-empty value, caps it with `Math.min(Integer.parseInt(s), SignalNetwork.MAX_SIGNAL)`, and sends it with `minecraft.gameMode.handleInventoryButtonClick(menu.containerId, value)`. The value applies as you type, so there is no Set button.
  - `keyPressed`: copy vanilla `AnvilScreen`. Let Escape through. Otherwise keys go to the box while `canConsumeInput()`, so typing never fires the inventory key that closes the screen.
  - `renderBg` fills a dark panel. `renderLabels` draws, in white, the title and `Component.translatable("message.aerostone.signal", menu.signal())`.
- `AerostoneClient`: add an `FMLClientSetupEvent` handler that calls `event.enqueueWork(() -> MenuScreens.register(Aerostone.SIGNAL_MENU.get(), SignalScreen::new))`. `MenuScreens.register` is public in Forge 52 (checked).
- Assets:
  - Blockstate: `{"variants": {"": {"model": "minecraft:block/redstone_lamp_on"}}}`.
  - Item model: `{"parent": "minecraft:block/redstone_lamp_on"}`.
  - Lang: `"block.aerostone.signal_transmitter": "Signal Transmitter"` and `"message.aerostone.signal": "Signal: %s"`.
  - Loot table: same as Step 2.
Done when: `nix develop -c ./gradlew test` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'` and `grep -q clickMenuButton src/main/java/com/aerostone/SignalMenu.java` and `grep -q 'MenuScreens.register' src/main/java/com/aerostone/client/AerostoneClient.java` and `test -f src/main/resources/data/aerostone/loot_table/blocks/signal_transmitter.json` and `test -f src/main/resources/assets/aerostone/models/item/signal_transmitter.json`
Status: done

## Step 6: Signal receiver
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/SignalReceiverBlock.java, src/main/resources/assets/aerostone/blockstates/signal_receiver.json, src/main/resources/assets/aerostone/models/item/signal_receiver.json, src/main/resources/assets/aerostone/lang/en_us.json, src/main/resources/data/aerostone/loot_table/blocks/signal_receiver.json
Do:
- `Aerostone.java`: add `SIGNAL_RECEIVER` ("signal_receiver", `new SignalReceiverBlock(BlockBehaviour.Properties.of().strength(1.5f))`, no block entity) and its `BlockItem`. Add the item to the creative listener.
- `SignalReceiverBlock extends Block`: `useWithoutItem` returns SUCCESS on the client. On the server:
  - Start with `signal = 0`. For each of the 6 directions `d`, look at `c = pos.relative(d)`. If `c` is a connector with `FACING == d`, it is mounted on this receiver: set `signal = max(signal, SignalNetwork.maxSignal(c, links, source))`.
  - `links(p)` returns the `ConnectorBlockEntity`'s links filtered by `level.isLoaded`, or an empty list for anything else. Add a code comment: `shortcut: unloaded parts of a network are skipped, fine while wires are short`.
  - `source(p)`: if `p` holds a connector whose mounting block `p.relative(facing.getOpposite())` has a `SignalTransmitterBlockEntity`, return its `signal()`; otherwise return 0. Links to removed connectors therefore count as nothing.
  - Show `Component.translatable("message.aerostone.signal", signal)` in the action bar and return CONSUME.
- Assets:
  - Blockstate: `{"variants": {"": {"model": "minecraft:block/target"}}}`.
  - Item model: `{"parent": "minecraft:block/target"}`.
  - Lang: `"block.aerostone.signal_receiver": "Signal Receiver"`.
  - Loot table: same as Step 2.
Done when: `nix develop -c ./gradlew test` and `python3 -c 'import json,glob; [json.load(open(f)) for f in glob.glob("src/main/resources/**/*.json", recursive=True)]'` and `python3 -c 'import json; l=json.load(open("src/main/resources/assets/aerostone/lang/en_us.json")); [l[k] for k in ("block.aerostone.connector","item.aerostone.wire_coil","block.aerostone.signal_transmitter","block.aerostone.signal_receiver","message.aerostone.signal")]'` and `test -f src/main/resources/assets/aerostone/blockstates/signal_receiver.json` and `test -f src/main/resources/assets/aerostone/models/item/signal_receiver.json` and `test -f src/main/resources/data/aerostone/loot_table/blocks/signal_receiver.json`
Status: done

## Step 7: Recipes
Files: src/main/resources/data/aerostone/recipe/connector.json, src/main/resources/data/aerostone/recipe/wire_coil.json, src/main/resources/data/aerostone/recipe/signal_transmitter.json, src/main/resources/data/aerostone/recipe/signal_receiver.json
Do:
- Use the 1.21.1 format; copy vanilla `data/minecraft/recipe/repeater.json`:
  - `"type": "minecraft:crafting_shaped"` and `"category": "redstone"`
  - key ingredients as `{"item": "minecraft:..."}`
  - result as `{"id": "aerostone:...", "count": N}`
  - the folder is singular `recipe/`
- Key letters: C copper_ingot, T terracotta, R redstone, S stone, K stick, P repeater, G glass. The recipes:
  - connector x4: `[" C ", "TRT"]` (ceramic insulator with a copper contact)
  - wire_coil x4: `[" C ", "RKR", " C "]`
  - signal_transmitter x1: `["SRS", "RPR", "SRS"]`
  - signal_receiver x1: `["SGS", "RCR", "SSS"]`
- None of these clashes with a vanilla pattern. Don't add recipe-book advancements.
- These files load only when a world opens, so Step 9 does not check them. The user checks them in a world.
Done when: `python3 -c 'import json,os; d="src/main/resources/data/aerostone/recipe"; n={"connector","wire_coil","signal_transmitter","signal_receiver"}; assert {f[:-5] for f in os.listdir(d)}==n, os.listdir(d); rs={k: json.load(open(d+"/"+k+".json")) for k in n}; assert all(r["type"]=="minecraft:crafting_shaped" and r["result"]["id"]=="aerostone:"+k and set("".join(r["pattern"]))-{" "}==set(r["key"]) and all(v["item"].startswith("minecraft:") for v in r["key"].values()) for k,r in rs.items())'` and `! test -e src/main/resources/data/aerostone/recipes` and `! test -e src/main/resources/data/aerostone/loot_tables`
Status: done

## Step 8: JEI and WTHIT in the dev run
Files: build.gradle
Do:
- In `repositories`, after `mavenCentral()`, add two `exclusiveContent` blocks:
  - `forRepository { maven { url = 'https://maven.blamejared.com' } }` with `filter { includeGroup 'mezz.jei'; includeGroup 'net.mezzdev.config' }`
  - `forRepository { maven { url = 'https://api.modrinth.com/maven' } }` with `filter { includeGroup 'maven.modrinth' }`
- In `dependencies`, add four lines, each with a one-line comment:
  - `runtimeOnly('mezz.jei:jei-1.21.1-forge:19.76.1.483') { transitive = false }`. Comment: its POM lists jei common/lib/gui, which are already inside this jar.
  - `runtimeOnly 'net.mezzdev.config:mezz_config-1.21.1-forge:0.7.1'`. Comment: JEI's required config library mod.
  - `runtimeOnly 'maven.modrinth:wthit:forge-12.10.3'`. Comment: a WAILA fork; Jade has no MinecraftForge 1.21.1 build.
  - `runtimeOnly 'maven.modrinth:badpackets:forge-0.8.2'`. Comment: WTHIT's required networking library mod.
- They are dev-run only. Do not add them to `implementation` or `mods.toml`. FML 52's `ClasspathLocator` loads any runtime-classpath jar that contains `META-INF/mods.toml`.
Done when: `nix develop -c ./gradlew test` and `sh -c 'nix develop -c ./gradlew -q dependencies --configuration runtimeClasspath > build/deps.txt; for a in mezz.jei:jei-1.21.1-forge:19.76.1.483 net.mezzdev.config:mezz_config-1.21.1-forge:0.7.1 maven.modrinth:wthit:forge-12.10.3 maven.modrinth:badpackets:forge-0.8.2; do grep -q "$a" build/deps.txt || { echo "missing $a"; exit 1; }; done; ! grep -E "FAILED|jei-1.21.1-(common|lib|gui)" build/deps.txt'`
Status: done

## Step 9: Smoke-run the dev client
Files: none expected (only files from Steps 2-8, if the smoke run reports a problem)
Do:
- Run the `Done when` command. It opens a Minecraft window on the desktop for up to 5 minutes; `timeout` then stops the Gradle client, which cancels the run. Don't interact with the window. It changes no project files: fresh logs are detected by comparing mtimes with `build/smoke-start`.
- What it checks:
  - The client finishes loading resources (the GUI atlas line).
  - Aerostone, JEI, MezzConfig, WTHIT and badpackets each construct their mod class. This proves JEI passed FML's version check.
  - The log has no ERROR or FATAL lines.
  - No WARN or ERROR line names an `aerostone:` resource or a `com.aerostone` class; model, blockstate and texture problems log as WARN.
  - The match is case-sensitive, because the project path (`.../Projects/Aerostone/`) appears in harmless Forge config warnings.
- If a check fails:
  1. Read `build/runclient.out`, `run/logs/latest.log` and `run/logs/debug.log`.
  2. Fix the cause in the files from Steps 2-8.
  3. Re-run.
- If a game window is still open after the run, close it.
- Finish by giving the user this in-world checklist, because recipes and loot tables load only with a world:
  - JEI lists the 4 recipes.
  - Each block drops itself when broken.
  - Sneak-right-click connectors onto a transmitter and a receiver. Link them with a coil: a wire appears and one coil is used.
  - Type 200 in the transmitter GUI, then right-click the receiver: the action bar shows "Signal: 200".
  - Breaking a connector drops its coil and removes the wire.
Done when: `sh -c 'touch build/smoke-start; nix develop -c timeout 300 ./gradlew runClient > build/runclient.out 2>&1; test run/logs/latest.log -nt build/smoke-start && test run/logs/debug.log -nt build/smoke-start || { echo "no fresh game logs"; exit 1; }; grep -q "textures/atlas/gui.png-atlas" run/logs/latest.log || { echo "client did not finish loading"; exit 1; }; for c in com.aerostone.Aerostone mezz.jei.forge.JustEnoughItems net.mezzdev.config.forge.ConfigForge mcp.mobius.waila.forge.ForgeWaila lol.bai.badpackets.impl.forge.ForgeBadPackets; do grep -qF "/$c with" run/logs/debug.log || { echo "mod class $c not loaded"; exit 1; }; done; ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"'`
Status: done
