# Notes

## Minecraft client rendering (1.21.1, NeoForge 21.1.268)
- `BlockEntityRenderer.getViewDistance()` defaults to 64, and `shouldRender(be, cameraPos)` culls a block entity whose centre is farther than that from the camera; `BlockEntityRenderDispatcher.render` calls it every frame (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`).

## Server ticking (1.21.1)
- `/tick freeze` stops block entity ticking: `Level.tickBlockEntities` reads `tickRateManager().runsNormally()` before ticking them (verified in `build/moddev/artifacts/neoforge-21.1.268-sources.jar`). Useful for writing both ends of a connector link by `data merge` in a test before `serverTick` sees a half-written link.
