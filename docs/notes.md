# Notes

## Minecraft client rendering (1.21.1, NeoForge 21.1.268)
- `BlockEntityRenderer.getViewDistance()` defaults to 64, and `shouldRender(be, cameraPos)` culls a block entity whose centre is farther than that from the camera; `BlockEntityRenderDispatcher.render` calls it every frame (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).

## Server ticking (1.21.1)
- `/tick freeze` stops block entity ticking: `Level.tickBlockEntities` reads `tickRateManager().runsNormally()` before ticking them (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`). Useful for writing both ends of a connector link by `data merge` in a test before `serverTick` sees a half-written link.

## Vanilla blocks and models (1.21.1)
- `MultifaceBlock` keys its faces with `PipeBlock.PROPERTY_BY_DIRECTION`: property `d` true means a face on the cell's `d` side, attached to `pos.relative(d)`. Its `canBeReplaced` is `hasAnyVacantFace`, and `getStateForPlacement` takes the first valid face along `ctx.getNearestLookingDirections()`, adding it to the state already in the cell (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `Block.updateOrDestroy`: when `updateShape` returns air it calls `destroyBlock` with drops (loot of the state still in the world). Any other new state is just set, so a face removed in `updateShape` drops nothing by itself (same jar).
- Blockstate variant keys are partial: `BlockStateModelLoader.predicate` checks only the properties named in the key, so adding a property to a block keeps its old `"facing=up"`-style variants valid (same jar).
- `LevelRenderer.blockChanged` (what `sendBlockUpdated` reaches on the client) dirties every section within one block of the position, so neighbours redraw too (same jar).
- `SoundEvents.SHEEP_SHEAR` (`entity.sheep.shear`) exists, as do `SNOW_GOLEM_SHEAR`, `BOGGED_SHEAR`, `MOOSHROOM_SHEAR` and `BEEHIVE_SHEAR` (same jar).

## Blockpilot
- `help` lists an `interact` group (`use attack mine place`) and `select`/`equip` under inventory, so a script can hold an item and use it. Only the names were checked, not the exact `use` arguments: run `help use` before relying on it (docs/plans/redpower-wires.md steps 8 and 10).
- Flat test world: solid up to the grass at y=-61, so open air starts at y=-60 (setting a block at y=-62 or lower replaces dirt).
- Blockpilot held items: `server give @p <item>[components]`, `select <item>`, then `use <x,y,z> at u,v,w` right-clicks a block with it. `place` refuses an occupied position, so use `use` to add a face to an existing wire cell. An action that errs stops the script unless it starts with `?`.

## Menu sync (1.21.1)
- `ClientboundContainerSetDataPacket` writes each `ContainerData` value with `writeShort`, so a data slot syncs exactly -32768..32767 (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `ServerboundContainerButtonClickPacket` sends `buttonId` as a VarInt, and `ServerGamePacketListenerImpl.handleContainerButtonClick` passes it to `clickMenuButton` unchecked, so negative button ids arrive intact; the menu must range-check it (same jar).

## Client input (1.21.1, NeoForge 21.1.268)
- `Minecraft.pickBlock()` returns before firing `ClientHooks.onClickInput` (`InputEvent.InteractionKeyMappingTriggered`) when `hitResult` is MISS, so a middle-click at something in open air never reaches that event (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).
- `Minecraft.tick` fires `ClientTickEvent.Pre` (`ClientHooks.fireClientTickPre`) before `handleKeybinds`, which drains `options.keyPickItem.consumeClick()` into `pickBlock()`; while the player is using an item it drains and drops pick clicks instead (same jar).
- Vanilla pick tail: creative does `inventory.setPickedItem(stack)` then `gameMode.handleCreativeModeItemAdd(mainHandStack, 36 + inventory.selected)`; survival does `inventory.findSlotMatchingItem(stack)` (same item and components), selects it if a hotbar slot, else `gameMode.handlePickItem(slot)` (same jar).

## Registries (NeoForge 21.1.268)
- `DeferredRegister.addAlias(from, to)` must be called before `RegisterEvent`; lookups of `from` resolve to `to` when `from` is not registered, so a renamed item keeps old saved stacks (same jar, `DeferredRegister.java`).
