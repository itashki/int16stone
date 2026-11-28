# Signal gearbox (optional Create integration)

## Goal
With Create installed, add a digitally controlled gearbox. It reads the signal from the receiver connectors on it and sets the speed of the shaft it sits on: output RPM = signal + 1, so signal 0 gives 1 RPM and signal 255 gives 256 RPM. Without Create the block does not exist.

## Decisions
- Signal is 0-255 (`SignalNetwork.MAX_SIGNAL = 255`), so the RPM never exceeds Create's 256 cap.
- It is a split-shaft block entity (Create's `SplitShaftBlockEntity`), not a speed controller. Create's `RotationPropagator` only re-speeds a shaft through `instanceof SplitShaftBlockEntity` (the speed controller is matched by exact block), so this is the route that works.
- The input side passes through (modifier 1); the other side gets `rpm(signal) / |input speed|`. With no input the output is 0.
- Signal changes come from neighbour updates (a receiver connector updates its neighbours), not from polling. A change re-attaches the kinetic network.
- Create stays optional: all Create-importing classes are in `com.aerostone.create` and are registered only when `ModList.get().isLoaded("create")`. Create is `compileOnly` for building and listed as an optional dependency in `neoforge.mods.toml`.
- Shaft texture is our own (`art/signal_gearbox.bbmodel`), not Create's, because Create's assets are All Rights Reserved.
- Recipe needs Create's items and is gated by `neoforge:mod_loaded` for `create`.

## Files
- `com/aerostone/create/GearboxSpeed.java`: `rpm(signal)`, no Create imports, unit-tested in `GearboxSpeedTest`.
- `com/aerostone/create/SignalGearboxBlock.java`, `SignalGearboxBlockEntity.java`: the block and entity.
- `com/aerostone/create/CreateIntegration.java`: registers the block, item, entity type and creative tab entry.
- `com/aerostone/create/client/CreateClient.java`: the split-shaft renderer.

## Verification
- `nix develop -c ./gradlew test` (GearboxSpeedTest passes).
- `nix develop -c ./gradlew build` passes.
- Verified in game (`runClient`, creative test world, Create installed): creative motor at 16 RPM into the gearbox; the output shaft reads 1 RPM at signal 0, 101 at signal 100 and 256 at signal 255. The input stays at 16 and the change applies live.
- Not verified: the Create-absent path (the block should not exist without Create). `runClient` always includes Create.
