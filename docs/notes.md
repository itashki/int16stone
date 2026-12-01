# Notes

## Minecraft client rendering (1.21.1, NeoForge 21.1.268)
- NeoForge adds `BlockRenderDispatcher.renderSingleBlock(state, pose, buffers, light, overlay, ModelData, RenderType)`: a non-null `RenderType` replaces every chunk layer's entity type, so a block can be forced into e.g. `RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS)`. Vertex alpha is always 1 (`ModelBlockRenderer.renderQuadList` passes 1.0F to `putBulkData`), so fade it through the shader colour: `rendertype_entity_translucent.fsh` multiplies by `ColorModulator` (client-extra resources jar). `GuiGraphics.setColor(r, g, b, a)` calls `RenderSystem.setShaderColor` but flushes first only inside `drawManaged`, so call `g.flush()` yourself before setting it and before resetting it (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- Extra (non-blockstate) models: `ModelEvent.RegisterAdditional.register(ModelResourceLocation.standalone(id))` (mod bus, client); `register` rejects any variant but `standalone`. `ModelBakery` loads it with `getModel(rl.id())`, so `id` `ns:block/x` reads `models/block/x.json` (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`, `ModelEvent.java` and `ModelBakery.java`).
- `BlockEntityRenderer.getViewDistance()` defaults to 64, and `shouldRender(be, cameraPos)` culls a block entity whose centre is farther than that from the camera; `BlockEntityRenderDispatcher.render` calls it every frame (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).

## Server ticking (1.21.1)
- `BlockEntity.onLoad()` runs from `Level.tickBlockEntities` (the `freshBlockEntities` list) on the first block entity tick pass after the chunk adds it, i.e. when the chunk loads, not when it starts ticking (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `/execute if loaded <pos>` is true only for an ENTITY_TICKING chunk with entities loaded (`ExecuteCommand.isChunkLoaded`), so `unless loaded` can pass while the chunk is still in memory (same jar).
- `/tick freeze` stops block entity ticking: `Level.tickBlockEntities` reads `tickRateManager().runsNormally()` before ticking them (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`). Useful for writing both ends of a connector link by `data merge` in a test before `serverTick` sees a half-written link.
- `Level.getBlockEntity` and `getBlockState` on the server thread go through `ServerChunkCache.getChunk(x, z, FULL, true)`. On a miss of its 4-entry cache that adds a `TicketType.UNKNOWN` ticket (level 33, timeout 1 tick) to the chunk; `Level.isLoaded` / `hasChunk` add none. Touching a block entity every tick therefore keeps its chunk loaded (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`, `ServerChunkCache.java` and `TicketType.java`; measured in game: at render distance 12 an untouched chunk unloads past 14 chunks from the player, while a wire chain searched every tick stayed loaded at 15 to 18).
- `/clone` copies block entity NBT, so a cloned connector carries the original's `uuid` and `links` (observed in game).

## Vanilla blocks and models (1.21.1)
- `MultifaceBlock` keys its faces with `PipeBlock.PROPERTY_BY_DIRECTION`: property `d` true means a face on the cell's `d` side, attached to `pos.relative(d)`. Its `canBeReplaced` is `hasAnyVacantFace`, and `getStateForPlacement` takes the first valid face along `ctx.getNearestLookingDirections()`, adding it to the state already in the cell (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `Block.updateOrDestroy`: when `updateShape` returns air it calls `destroyBlock` with drops (loot of the state still in the world). Any other new state is just set, so a face removed in `updateShape` drops nothing by itself (same jar).
- Blockstate variant keys are partial: `BlockStateModelLoader.predicate` checks only the properties named in the key, so adding a property to a block keeps its old `"facing=up"`-style variants valid (same jar).
- `LevelRenderer.blockChanged` (what `sendBlockUpdated` reaches on the client) dirties every section within one block of the position, so neighbours redraw too (same jar).
- `SoundEvents.SHEEP_SHEAR` (`entity.sheep.shear`) exists, as do `SNOW_GOLEM_SHEAR`, `BOGGED_SHEAR`, `MOOSHROOM_SHEAR` and `BEEHIVE_SHEAR` (same jar).

## Blockpilot
- `help` lists an `interact` group (`use attack mine place`) and `select`/`equip` under inventory, so a script can hold an item and use it. Only the names were checked, not the exact `use` arguments: run `help use` before relying on it (docs/plans/redpower-wires.md steps 8 and 10).
- Flat test world: solid up to the grass at y=-61, so open air starts at y=-60 (setting a block at y=-62 or lower replaces dirt).
- Blockpilot `leave` saves and quits singleplayer to the title screen (a full integrated server stop); `join world <folder>` opens a world again. `save`/`restore` copy a world folder by name (strings in `Help.class` of blockpilot-neoforge-1.4.2.jar in ~/.gradle; arguments not run).
- Blockpilot `use <target> sneak` right-clicks while sneaking (`InteractCommands` strings in blockpilot-neoforge-1.4.2.jar; example `use ~1,0,0 sneak`); `sneak on`/`sneak off` holds it (`MovementCommands`). Not run.
- Blockpilot held items: `server give @p <item>[components]`, `select <item>`, then `use <x,y,z> at u,v,w` right-clicks a block with it. `place` refuses an occupied position, so use `use` to add a face to an existing wire cell. An action that errs stops the script unless it starts with `?`.
- `perf <duration> <name>` prints `server be <type> <n>ms/t`, `change <block> <n>/s` and `in|out <packet> <n>/s` lines and saves `run/blockpilot/perf/<name>.json`, which also has bytes per packet type (run on 2026-12-01).
- `server execute if block <pos> <block>` answers `That position is not loaded` for a chunk that is not fully loaded and does not load it, so it tells loaded from unloaded without side effects (run). Keep such tests away from x/z 0: spawn chunks stay loaded.
- One running client can run several in-world scripts in a row: start each with `?leave; ?delete world <name>` and leave out the launch and `quit` lines (run).

## Menu sync (1.21.1)
- `ClientboundContainerSetDataPacket` writes each `ContainerData` value with `writeShort`, so a data slot syncs exactly -32768..32767 (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `ServerboundContainerButtonClickPacket` sends `buttonId` as a VarInt, and `ServerGamePacketListenerImpl.handleContainerButtonClick` passes it to `clickMenuButton` unchecked, so negative button ids arrive intact; the menu must range-check it (same jar).
- `EditBox.setValue` always calls the responder, also when the text is unchanged, so a screen that sets a box every tick sends its responder's packet every tick (same jar, `EditBox.java`).

## Client input (1.21.1, NeoForge 21.1.268)
- `Minecraft.pickBlock()` returns before firing `ClientHooks.onClickInput` (`InputEvent.InteractionKeyMappingTriggered`) when `hitResult` is MISS, so a middle-click at something in open air never reaches that event (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `Minecraft.tick` fires `ClientTickEvent.Pre` (`ClientHooks.fireClientTickPre`) before `handleKeybinds`, which drains `options.keyPickItem.consumeClick()` into `pickBlock()`; while the player is using an item it drains and drops pick clicks instead (same jar).
- Vanilla pick tail: creative does `inventory.setPickedItem(stack)` then `gameMode.handleCreativeModeItemAdd(mainHandStack, 36 + inventory.selected)`; survival does `inventory.findSlotMatchingItem(stack)` (same item and components), selects it if a hotbar slot, else `gameMode.handlePickItem(slot)` (same jar).

## Block use (1.21.1, NeoForge 21.1.268)
- `ServerPlayerGameMode.useItemOn`: `Item.onItemUseFirst` runs first; then a sneaking player with anything in either hand skips `BlockState.useItemOn`/`useWithoutItem` (unless both hands' `doesSneakBypassUse` are true) and goes straight to `Item.useOn` (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- In the same method: when `BlockState.useItemOn` returns `PASS_TO_DEFAULT_BLOCK_INTERACTION` for the main hand, `useWithoutItem` runs next; any other non-consuming result skips it. `Item.useOn` then runs only for a non-empty stack that is not on cooldown. `useItemOn` is also called with an empty main-hand stack (same jar).
- `Level.markAndNotifyBlock` runs `updateNeighbourShapes` inside `setBlock` (unless flag 16), so a block that breaks for lack of support, and its drops, happen within the caller's `setBlock`/`destroyBlock` call (same jar).
- `Inventory.placeItemBackInInventory(stack)` fills partial stacks, then free slots, and calls `player.drop(rest, false)` for the overflow, which spawns an `ItemEntity` (same jar).
- `EntityJoinLevelEvent` implements `ICancellableEvent` (same jar).
- `BlockEntity.saveToItem(stack, registries)` writes `saveCustomOnly` (components removed) to `BLOCK_ENTITY_DATA` via `BlockItem.setBlockEntityData` and applies `collectComponents()` (same jar).
- `ItemUtils.createFilledResult(stack, player, filled)` (3-arg, `limitCreativeStackSize` true): for a player with infinite materials it returns the held stack unchanged and only adds `filled` to the inventory if absent; the 4-arg overload with `false` always consumes one and returns `filled` when the stack empties. `ArmorDyeRecipe` dyes any item in `#minecraft:dyeable` and keeps its other components (`DyedItemColor.applyDyes` uses `copyWithCount(1)`) (same jar).

## Registries (NeoForge 21.1.268)
- `DeferredRegister.addAlias(from, to)` must be called before `RegisterEvent`; lookups of `from` resolve to `to` when `from` is not registered, so a renamed item keeps old saved stacks (same jar, `DeferredRegister.java`).
- `from` may be in another namespace (`BaseMappedRegistry.addAlias` only rejects duplicates and loops; `resolve` follows chains). `MappedRegistry.get`/`getHolder` (by `ResourceLocation` or `ResourceKey`) and `asLookup().get(key)` resolve aliases, and `BlockStateParser` reads blocks through that lookup, so `/setblock` accepts an aliased id (same jar).
- A COMMON config registered with `registerConfig(type, spec)` gets a file named `<modid>-common.toml`, so changing the mod id leaves the old file unread (observed: `run/config/aerostone-common.toml`; NeoForge source not read).

## Create 6.0.10-280 kinetics (javap on the create-1.21.1-6.0.10-280 jar in ~/.gradle)
- `SplitShaftRenderer.renderSafe` (and `KineticBlockEntityRenderer.renderSafe`) return at once when `VisualizationManager.supportsVisualization(level)` is true, so with Flywheel active a split-shaft block entity draws no shafts unless it has a Flywheel visualizer (Create's is `SplitShaftVisual(VisualizationContext, SplitShaftBlockEntity, float)`).
- `RotationPropagator.getAxisModifier(be, dir)` returns 1 unless `be` has (or is) a source and is a `DirectionalShaftHalvesBlockEntity`; then a `SplitShaftBlockEntity` gives `getRotationSpeedModifier(dir)`. A shaft-to-shaft link conveys `from(dir) / to(opposite)`, and a 0 `to` modifier stays 0 (no division). `propagateNewSource` skips a neighbour when both conveyed speeds are 0.
- `DirectionalShaftHalvesBlockEntity.getSourceFacing()` dereferences `source` with no null check; guard with `hasSource()`.
- Flicker: `KineticBlockEntity.onSpeedChanged` adds 5 to `flickerTally` on any start, stop or reversal; `tick` takes 1 off per tick; `propagateNewSource` destroys the block when the score is over 128. Inferred, not measured: a detach plus re-attach of a running network costs each downstream block 10 (a stop and a start).
- `KineticBlockEntity.read` queues a Flywheel visual update (`VisualizationHelper.queueUpdate`), so data sent with `sendData()` refreshes the visual.
- Create textures in the jar (16x16 checked, `assets/create/textures/block/`): `gearbox` (andesite frame, dark centre), `brass_gearbox` (brass frame), `brass_casing`, `andesite_casing`, `axis_top`, `sequenced_gearshift`; `axis` also exists (size not checked).
- `KineticBlockEntity.getSpeed()` returns 0 while overstressed or while `/tick freeze` is on; `getTheoreticalSpeed()` returns the raw `speed` field, which is what `propagateNewSource` reads.
- `DirectionalKineticBlock.getStateForPlacement`: when `getPreferredFacing` finds a neighbour shaft pointing at the new block and the player is not sneaking, `FACING` is that side's opposite; otherwise `FACING` is `getNearestLookingDirection().getOpposite()`, or the looking direction itself while sneaking (javap -c; the neighbour loop was read only roughly).
- `IWrenchable.onWrenched(state, UseOnContext)`: `getRotatedBlockState(state, clickedFace)`, returns early if it cannot survive, then `updateAfterWrenched`, `KineticBlockEntity.switchToBlockState(level, pos, state)` and `playRotateSound` (javap -c).
- Models: `shaft_half` is 6..10 x 6..10, z 8..16, so its end cap lies on z=16. `gearbox/block.json` has full 2 px top and bottom bands and a core inset to 0.95..15.05; `gearshift/block.json` has a full cube plus 12x12 plates set 1 px in on the shaft faces.
- `CKinetics.maxRotationSpeed` defaults to 256; `CreativeMotorBlockEntity.DEFAULT_SPEED` is 16.

- Schematicannon NBT: `BlockHelper.prepareBlockEntityData` writes a block entity's data only when its type has a `SafeNbtWriterRegistry` entry, its block is in the block tag `create:safe_nbt` (full `saveWithFullMetadata`), or the entity implements `PartialSafeNBT`; the result then goes through catnip `NBTProcessors.process`. Otherwise the cannon places the block with no data.
- Schematic rotation: `SchematicInstances.loadWorld` calls `StructureTransform.apply(BlockEntity)` on every block entity of the placed schematic; that runs the `MovedBlockTransformerRegistries.BLOCK_ENTITY_TRANSFORMERS` entry for the entity's type, else `TransformableBlockEntity.transform` if implemented. Vanilla template rotation touches block states only, never block entity data. `StructureTransform` has `rotateFacing(Direction)` and `mirrorFacing(Direction)`.
- Schematic and Quill saves from the client: `SchematicAndQuillHandler.saveSchematic` passes `Minecraft.getInstance().level` to `SchematicExport.saveSchematic`, so a schematic holds what the client block entity has (javap on the create-1.21.1-6.0.10-280 jar). Vanilla creative pick-with-data (`Minecraft.addCustomNbtData`) also saves the client copy. An update tag must therefore keep everything a schematic or a picked item should carry.

## Flywheel 1.0.6
- `flywheel-neoforge-1.21.1-1.0.6.jar` holds both the API and lib classes (`dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer.builder(type).factory(...).apply()`), so it alone suffices as a `compileOnly` dependency.

## Tooling
- The system has no `unzip` and Python has no PIL; list or extract jar entries with `python3 -I -c 'import zipfile ...'`, and run `javap` through `nix develop -c`.
- `./gradlew test` can be served from the build cache (`:test FROM-CACHE`); `cleanTest test --no-build-cache` really runs the tests.
- `runServer` and `runGameTestServer` fail in this dev setup during mod construction of Simulated 1.3.2 (`SimBlocks.register` loads the client `Screen` class on the dedicated-server dist). With a Gradle init script that excludes the groups `dev.simulated_team.simulated` and `dev.eriksonn.aeronautics` from the runtime configurations (plus `--no-configuration-cache`), all mods construct and `runGameTestServer` stops at `No test functions were given!`, because the project registers no GameTests (run on 2026-12-01).

## Menus and config (NeoForge 21.1.268)
- `IPlayerExtension.openMenu(MenuProvider, BlockPos)` writes the pos as extra open data (`openMenu(provider, buf -> buf.writeBlockPos(pos))`); the client side reads it through a menu type made with `IMenuTypeExtension.create(IContainerFactory)` (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `ModConfigSpec.Builder.defineEnum(String path, V defaultValue)` exists for enum options (same jar).

## Create Aeronautics / Simulated 1.3.x (javap; formulas read on the 1.3.3 bundle, signatures re-checked on simulated 1.3.2)
- Modrinth `create-aeronautics` (project `oWaK0Q19`) ships only `create-aeronautics-bundled-1.21.1-<v>.jar`, which nests simulated, aeronautics and offroad as jar-in-jar, so it cannot serve `compileOnly`.
- `maven.ryanhcode.dev/releases` publishes `dev.simulated_team.simulated:simulated-neoforge-1.21.1`, `dev.eriksonn.aeronautics:aeronautics-neoforge-1.21.1` and `dev.ryanhcode.offroad:offroad-neoforge-1.21.1` (latest 1.3.2, with `-sources.jar`). The simulated POM lists curios, create, ponder, sable 2.0.4-37, flywheel, veil, compasses and cc-tweaked; its mods.toml needs sable `[2.0.0,3.0.0)` and create `[6.0.10,)`. Aeronautics requires simulated.
- The sensors live in simulated (`dev.simulated_team.simulated.content.blocks.*`); block ids `simulated:gimbal_sensor`, `velocity_sensor`, `altitude_sensor`, `optical_sensor`, `laser_sensor`, `navigation_table`.
- Gimbal sensor: public `getXAngle()`/`getZAngle()` in radians (from `atan2`). Redstone per output face: EAST=+Z, WEST=-Z, SOUTH=+X, NORTH=-X, power `clamp((int)(14.5*angle/toRadians(max)+0.5), 0, 15)`, `max` = primary dial if the face axis equals `HORIZONTAL_AXIS`, else secondary (both default 45, 0 gives 0). The dials are protected fields of the private `axisBehaviour`; its public `getValue()` depends on the side last looked at. `GimbalSensorBlock.getSignal(dir)` returns `getPower(dir.getOpposite())`, so the map is keyed by the output face. `MAX_ANGLE_X/Z` (90 deg) are set but never read.
- Velocity sensor: server tick sets `adjustedVelocity` = world velocity dot the facing normal (0 when under 0.05 or not on a sub-level), signed strength `clamp(v / getMaxSpeed().getValue() * 15, -15, 15)`; `getRedstoneStrength()` returns its absolute value. The server calls `sendData()` every tick, so the client copy of `AdjustedVelocity` stays current.
- Altitude sensor: `getValue()` = `clamp((normalHeight - lowSignal) / (highSignal - lowSignal), 0, 1)`, normal height mapping the build height to 0..1; signal `round(getValue()*15)`.
- Optical sensor: `getSignal` = `round((getRaycastLength() - getRayDistance()) * 15 / getRaycastLength())` while `POWERED`, else 0.
- Laser sensor: `getSignal` = `currentPower` clamped, the laser pointer's 0-15 power passed on. Navigation table: `getRedstoneStrength(dir)` delegates to the held `NavigationTarget` item.

## Custom payloads (NeoForge 21.1.268)
- `RegisterPayloadHandlersEvent.registrar(String version)` returns a `PayloadRegistrar` with `playToServer(CustomPacketPayload.Type<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>, IPayloadHandler<T>)`; the client sends with `PacketDistributor.sendToServer(payload)` (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`). Handler thread not checked.
- `PayloadRegistrar.playToClient(Type<T>, StreamCodec<? super RegistryFriendlyByteBuf, T>, IPayloadHandler<T>)` exists alongside `playToServer` (same jar).
- `ServerPlayer.tick` calls `containerMenu.broadcastChanges()` every tick, so an open menu can push per-tick data from `broadcastChanges` (same jar).
- The 32767-byte serverbound limit sits only in `DiscardedPayload.codec` (unregistered payloads). A registered payload is read by its own codec (`CustomPacketPayload.codec` asks `NetworkRegistry.getCodec`), so a `ByteBufCodecs.COMPOUND_TAG` field is bounded only by its 2 MB `NbtAccounter` quota, where an empty compound in a list costs 52 bytes (same jar).

## Sable Companion 1.6.0 (javap on sable-companion-common-1.21.1-1.6.0.jar and sable-neoforge-1.21.1-2.0.6.jar in ~/.gradle)
- Companion is its own MIT mod (`sablecompanion`, needs only neoforge and minecraft). `SableCompanion.INSTANCE` is the highest `LoadPriority` provider from `ServiceLoader`; the jar itself lists `impl.DefaultSableCompanion`, Sable lists `dev.ryanhcode.sable.ActiveSableCompanion`.
- Sable 2.0.6 nests Companion 1.6.0 as jar-in-jar with range `[1.6.0,)`.
- `DefaultSableCompanion` (no Sable): `getContaining` returns null, `isInPlotGrid` false, `projectOutOfSubLevel(Level, Vec3)` returns its input, `getClientLevel` is `Minecraft.getInstance().level`.
- Bug in `DefaultSableCompanion.distanceSquaredWithSubLevels(Level, Position, Position)`: it computes dy and dz as `b - b`, so only the x difference counts. The 6-double overload is correct. Sable's own version projects both points out of sub-levels and takes their plain squared distance.
- A dev run's `run/logs/latest.log` lists loaded mods as lines like `Sable 2.0.6 (sable)` and `Sable Companion 1.6.0 (sablecompanion)`.
- NeoForge `ItemStack.useOn` runs a server `Item.useOn` inside `CommonHooks.onPlaceItemIntoWorld`, which captures block snapshots, so the neighbour updates of a `setBlock` (a connector's `updateShape` breaking) run only after `useOn` returns. `Item.onItemUseFirst` is not captured; `WrenchItem` does its pickup there. Found in game: with the pickup in `useOn` the connector and coil dropped on the ground (run on 2026-12-01).
