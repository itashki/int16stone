# NeoForge port and Sable sub-level support for signal wires
Goal: Move Aerostone from MinecraftForge 52 to NeoForge 21.1. Sable, the sub-level physics library behind Create Aeronautics, ships only for NeoForge and Fabric, and the mod is meant for NeoForge anyway. Add Sable to the dev run as a required dependency and make signal wires work on Sable sub-levels ("simulated contraptions"): wires link, render and carry signals between the world and any sub-level, and between different sub-levels. A wire snaps, dropping its coil, once its ends drift more than 20 blocks apart.
Decisions:
- The port:
  - NeoForge 21.1.268 with ModDevGradle (MDG) 2.0.149, both the latest versions (checked). Mojang names, no Parchment.
  - `META-INF/neoforge.mods.toml` is a static file, with no MDK template expansion. NeoForge 1.21.1 reads only this file name. `mandatory=true` becomes `type="required"`.
  - MDG needs only JDK 21. The ForgeGradle extras go: the JDK 25 Mavenizer toolchain, the JDK 8 SlimeLauncher toolchain, `merge-source-sets` and the FG repos. The CLAUDE.md Notes sentences about them change in the same step.
  - The Gradle 9.3.1 wrapper stays. The 21.1.267 MDK uses 9.2.1, which is the fallback.
  - NeoForge API changes (all checked in NeoForge 1.21.1):
    - `getRenderBoundingBox(T)` lives on the block entity renderer.
    - Menu screens register through `RegisterMenuScreensEvent`, because `MenuScreens.register` is private.
    - `@EventBusSubscriber` takes no `bus =`. It is deprecated in FML 4.0.45, which picks the bus from the event type.
    - `MenuType`'s constructor and `MenuType.MenuSupplier` are public through NeoForge ATs.
- Dev-run mods:
  - The NeoForge builds of JEI and MezzConfig replace the Forge ones. JEI declares minecraft `[1.21,1.21.1)`, but FML 4's VersionSupportMatrix accepts 1.21 mods on 1.21.1 (checked).
  - Jade replaces WTHIT and its badpackets library. WTHIT was only there because Jade had no MinecraftForge 1.21.1 build. Jade is one jar, and Sable carries Jade compat.
  - Modrinth artifacts are pinned by version ID, because version numbers repeat across loaders. Jade 15.10.6+neoforge is `eYz2YBGT`.
- Sable dependency:
  - Aerostone now requires Sable: `type="required"`, `[2.0.6,)` in the toml.
  - Code compiles only against Sable Companion 1.6.0 (MIT), Sable's small public API, as `compileOnly`. The Sable 2.0.6 jar bundles Companion 1.6.0, Veil 4.3.2 and the physics natives, and implements Companion (checked).
  - Companion is not bundled here: a second copy on the dev classpath risks a duplicate `sablecompanion` mod. Making Sable optional would need that bundling.
  - Sable comes from maven.ryanhcode.dev with `transitive = false`, because its POM pulls Create as a runtime dependency (checked).
  - Companion, Sable's wiki, its jar metadata and Sable's open-source sources may all be read for this project. Do not copy Sable's code into Aerostone, and do not modify or contribute to the Sable project itself.
- Create Aeronautics is not added (pushback on the "maybe"). It pulls Create, Ponder, Flywheel and Registrate into the dev run, and Sable's `/sable` command already assembles sub-levels; gravity moves them. Adding it later takes about two `runtimeOnly` lines.
- How sub-levels work (from Companion and the wiki):
  - A sub-level's blocks sit in the same `Level`, at far-away "plot" positions.
  - Raw `BlockPos` distances to plot blocks are meaningless, so every distance goes through `SableCompanion.INSTANCE.distanceSquaredWithSubLevels`.
  - Rendering maps between plot and world through `getContainingClient(pos).renderPose(partialTick)`.
  - Entities spawned in a plot are kicked out to world space, so coils dropped at a plot position are fine.
- Wire identity:
  - Assembling or disassembling a sub-level moves block entities to new positions, so a link stores the far connector's UUID instead of its `BlockPos`.
  - Each connector keeps a UUID under the NBT key "uuid". It can't be "id", because chunk saving writes the block entity type into "id" after `saveAdditional`.
  - A per-level index of loaded connectors resolves UUIDs on both sides. It is a NeoForge `Level` attachment, `UUID -> ConnectorBlockEntity`, with no serializer, so it lives and dies with its Level (Level is an AttachmentHolder in NeoForge 1.21.1; checked).
  - `onLoad()` adds an entry and overwrites any older copy. `setRemoved()` removes the entry only if it still points at this instance. Vanilla calls `setRemoved` on chunk unload too (checked).
  - `loadAdditional` re-keys an entry that already exists, because a client update packet can deliver the UUID after `onLoad`.
- Load-bearing assumption: wires made before assembly survive only if two things hold:
  - Sable carries the connector's block entity NBT into the plot copy.
  - Sable's removal of the old block does not count as a normal break: it skips `onRemove`, removes the block entity first, or passes `moved = true`.
  - Otherwise the wire breaks cleanly. One coil drops, and the copy's leftover link gets pruned because the far end no longer links back. Wires made after assembly never depend on this.
  - It is the first item of the in-world checklist and is not settled by reading Sable's code.
- Snapping:
  - Each server tick, every connector checks its wires with Companion's world-space distance.
  - A wire snaps past `SNAP_LENGTH = 20`: the 16-block reach plus slack, so a wire made at full length does not snap from physics jitter. Snapping unlinks both ends and drops one coil.
  - Both ends check, so a wire still snaps if one end never ticks. Whichever end sees it first unlinks both sides, so only one coil drops.
- Rendering:
  - A wire is drawn once, from its lower-UUID end, while both ends are loaded on the client.
  - The far end moves from world space into this end's frame through render poses, and the sag points world-down in that frame.
  - The render box is finite: `inflate(SNAP_LENGTH)`. An open-source (MIT) Sable cable mod renders its hoses on sub-levels with the default finite box. An infinite box is unproven under a sub-level transform.
  - Only world connectors use vanilla's off-screen list. Plot connectors stay on the normal path that Sable draws with the sub-level transform.
- The NBT format changes, so connectors in old dev worlds load unwired. The mod is unreleased; test in a fresh world.
- Verification:
  - JUnit still covers `SignalNetwork`, which stays generic.
  - Two client smoke runs check the INFO "Mod List" and fail on any ERROR or FATAL line. One runs after the port and one after Sable. FML 4 logs mod-class loading at TRACE now (checked), so the Mod List is the presence check.
  - The client stops at the title screen. Sable's physics natives, which load with a world, and every wire code path run only in the user's in-world checklist. New logic is Minecraft-bound, so it gets no new JUnit test.
- References for builders:
  - NeoForge 1.21.1 MDK: https://github.com/NeoForgeMDKs/MDK-1.21.1-ModDevGradle
  - Companion API: https://github.com/ryanhcode/sable-companion (MIT), or `javap` on the jar found with `find ~/.gradle/caches -name 'sable-companion-common-1.21.1-1.6.0.jar'`
  - Minecraft and NeoForge classes: the jars under `build/moddev/` (find them with `find build/moddev -name '*.jar'`)
  - `unzip` is not installed, so read jars with Python's `zipfile`.
- Not built:
  - Create Aeronautics
  - optional Sable
  - physical rope constraints (wires don't hold sub-levels together)
  - a snap sound, particle or message
  - configurable lengths
  - drawing wires to ends not loaded on the client
  - drawing a world-to-sub-level wire from its world end when the sub-level end is culled
  - de-duplicating UUIDs copied by creative ctrl-pick-block
  - a dedicated-server smoke run (it needs `eula=true` written for the user)
  - GameTests (Companion has no assembly API)

## Step 1: Port the mod to NeoForge 21.1
Files: build.gradle, gradle.properties, gradle/wrapper/gradle-wrapper.properties (only for the 9.2.1 fallback), flake.nix, CLAUDE.md, src/main/resources/META-INF/mods.toml (delete), src/main/resources/META-INF/neoforge.mods.toml, src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/client/AerostoneClient.java, src/main/java/com/aerostone/client/ConnectorRenderer.java
Do:
- `build.gradle`:
  - Replace the FG plugin line with `id 'net.neoforged.moddev' version '2.0.149'`. Keep `java`, `idea` and `eclipse`. Delete the three Forge-MDK header comment lines.
  - Replace the `minecraft { ... }` block with this:
    ```
    neoForge {
        version = '21.1.268'
        runs {
            configureEach { systemProperty 'neoforge.enabledGameTestNamespaces', 'aerostone' }
            client { client() }
            server { server(); programArgument '--nogui' }
            gameTestServer { type = 'gameTestServer' }
            data {
                data()
                gameDirectory = project.file('run-data')
                programArguments.addAll '--mod', 'aerostone', '--all', '--output', file('src/generated/resources/').absolutePath, '--existing', file('src/main/resources/').absolutePath
            }
        }
        mods { aerostone { sourceSet(sourceSets.main) } }
    }
    ```
    MDG's default game directory is `run/`, and the `client` run creates the `runClient` task.
  - In `repositories`, delete `minecraft.mavenizer(it)`, `maven fg.forgeMaven` and `maven fg.minecraftLibsMaven`, because MDG adds the NeoForged and Mojang repositories itself. Keep `mavenCentral()` and both `exclusiveContent` blocks.
  - In `dependencies`, delete the `minecraft.dependency(...)` line and replace the four dev-run lines with these three, keeping a one-line comment on each:
    - `runtimeOnly('mezz.jei:jei-1.21.1-neoforge:19.76.1.483') { transitive = false }`. Comment: its POM lists jei common/lib/gui, which are already inside this jar (checked).
    - `runtimeOnly 'net.mezzdev.config:mezz_config-1.21.1-neoforge:0.7.1'`. Comment: JEI's required config library mod.
    - `runtimeOnly 'maven.modrinth:jade:eYz2YBGT'`. Comment: Jade 15.10.6+neoforge, pinned by Modrinth version ID because version numbers repeat across loaders.
  - Keep everything else as it is: version, group, toolchain 21, the generated-resources srcDir, the JUnit lines, `useJUnitPlatform()` and the UTF-8 compile option.
- `gradle.properties`: delete `net.minecraftforge.gradle.merge-source-sets=true`, the JDK 25/8 comment and the `org.gradle.java.installations.fromEnv=...` line.
- `flake.nix`:
  - Set `packages = [ pkgs.jdk21 pkgs.blockbench pkgs.pixelorama ];`.
  - Delete `JAVA25_HOME`, `JAVA8_HOME` and their comments. Keep `LD_LIBRARY_PATH`.
- `CLAUDE.md`: change only the `Notes:` paragraph under `## Workflow commands`:
  - "Minecraft 1.21.1 Forge mod (Gradle via the ForgeGradle MDK wrapper)" becomes "Minecraft 1.21.1 NeoForge mod (Gradle via NeoForge's ModDevGradle plugin)".
  - "All tools (JDKs, ..." becomes "All tools (JDK 21, ...".
  - Replace the three JDK sentences with "JDK 21 runs Gradle and the game."
  - Delete "`runClient` configures, but a real launch has not been verified yet." Step 2 launches it.
  - Leave the command bullets and `## Asset tools` untouched.
- Delete `META-INF/mods.toml`. Write `META-INF/neoforge.mods.toml`:
  - Use literal values with no `${}` placeholders: `modLoader="javafml"`, `loaderVersion="[1,)"`, `license="All Rights Reserved"`.
  - One `[[mods]]` entry: modId `aerostone`, version `1.0.0`, displayName `Aerostone`, `description='''Aerostone mod.'''`.
  - Two `[[dependencies.aerostone]]` tables, each with `type="required"`, `ordering="NONE"` and `side="BOTH"`:
    - `neoforge` with `versionRange="[21.1.268,)"`
    - `minecraft` with `versionRange="[1.21.1]"`
- `Aerostone.java`:
  - Imports change to `net.neoforged.bus.api.IEventBus`, `net.neoforged.fml.common.Mod`, `net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent`, `net.neoforged.neoforge.registries.DeferredHolder` and `net.neoforged.neoforge.registries.DeferredRegister`.
  - Keep each `DeferredRegister.create(Registries.X, MODID)`. Each `RegistryObject<T>` becomes `DeferredHolder<R, T>`, where R is the registry type. Examples:
    - `DeferredHolder<Block, ConnectorBlock>`
    - `DeferredHolder<Item, Item>`
    - `DeferredHolder<BlockEntityType<?>, BlockEntityType<ConnectorBlockEntity>>`
    - `DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>>`
    - `DeferredHolder<MenuType<?>, MenuType<SignalMenu>>`
  - The constructor becomes `public Aerostone(IEventBus bus)`; FML injects the mod bus.
  - The creative listener calls `event.accept(X.get())` for its four items, because the NeoForge event takes an ItemLike.
  - `.get()` callers in other classes stay unchanged.
- `ConnectorBlockEntity.java`: delete the `getRenderBoundingBox()` override and its AABB import.
- `ConnectorRenderer.java`: add `@Override public AABB getRenderBoundingBox(ConnectorBlockEntity be) { return AABB.INFINITE; }`. Keep the old reason as its comment: the default box is the connector's own block, so wires would be culled whenever it leaves view. Step 6 replaces this box.
- `AerostoneClient.java`:
  - Annotate with `@EventBusSubscriber(modid = Aerostone.MODID, value = Dist.CLIENT)` from `net.neoforged.fml.common`, with no `bus =`.
  - Imports: `net.neoforged.api.distmarker.Dist`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.neoforge.client.event.EntityRenderersEvent` and `net.neoforged.neoforge.client.event.RegisterMenuScreensEvent`.
  - Keep `registerRenderers`. Replace the `FMLClientSetupEvent` handler with `@SubscribeEvent public static void registerScreens(RegisterMenuScreensEvent event) { event.register(Aerostone.SIGNAL_MENU.get(), SignalScreen::new); }`.
- The other classes use only vanilla APIs. Change them only if the compiler asks.
- The first build downloads NeoForge and sets up Minecraft, so use a long timeout. If MDG rejects Gradle 9.3.1, set `distributionUrl` in `gradle/wrapper/gradle-wrapper.properties` to gradle-9.2.1-bin.zip.
Done when: `nix develop -c ./gradlew test` and `test -f src/main/resources/META-INF/neoforge.mods.toml` and `! test -e src/main/resources/META-INF/mods.toml` and `! grep -rqiE 'minecraftforge|forgegradle|mavenizer|JAVA25_HOME|JAVA8_HOME|jdk8' build.gradle gradle.properties flake.nix src CLAUDE.md` and `grep -q ModDevGradle CLAUDE.md` and `sh -c 'nix develop -c ./gradlew -q dependencies --configuration runtimeClasspath > build/deps.txt; for a in mezz.jei:jei-1.21.1-neoforge:19.76.1.483 net.mezzdev.config:mezz_config-1.21.1-neoforge:0.7.1 maven.modrinth:jade:eYz2YBGT; do grep -q "$a" build/deps.txt || { echo "missing $a"; exit 1; }; done; ! grep -E "FAILED|wthit|badpackets|jei-1.21.1-(common|lib|gui|forge)" build/deps.txt'`
Status: done

## Step 2: Smoke-run the NeoForge dev client
Files: none expected (only files from Step 1, if the run reports a problem)
Do:
- Run the `Done when` commands.
  - `prepareClientRun` comes first, with no timeout. It is MDG's run-preparation task, `nameOfRun(run, "prepare", "run")`, and it downloads the game assets into MDG's new cache. That download then can't eat the client's 5-minute window.
  - The client then opens a window for up to 5 minutes, and `timeout` stops the Gradle client, which cancels the run. Don't interact with the window. Nothing in the project changes.
- What it checks:
  - The client finishes loading (the GUI atlas line).
  - The INFO "Mod List" in `latest.log` lists aerostone, jei, mezz_config and jade, in the format `Name Version (Mod Id)` (checked).
  - The log has no ERROR or FATAL lines.
  - No WARN or ERROR line names an `aerostone:` resource or a `com.aerostone` class.
- If a check fails:
  1. Read `build/runclient.out`, `run/logs/latest.log` and `run/logs/debug.log`.
  2. Fix the cause in the Step 1 files.
  3. Re-run.
- `run/` still holds Forge-era configs and the user's test worlds. If a failure traces to a file there, move that file aside instead of deleting it, and never touch `run/saves`.
- If the only failure is an ERROR from another mod that has nothing to do with Aerostone, stop and report it with the log lines. Do not loosen the command.
- Close any game window left open.
Done when: `nix develop -c ./gradlew prepareClientRun` and `sh -c 'touch build/smoke-start; nix develop -c timeout 300 ./gradlew runClient > build/runclient.out 2>&1; test run/logs/latest.log -nt build/smoke-start || { echo "no fresh game log"; exit 1; }; grep -q "textures/atlas/gui.png-atlas" run/logs/latest.log || { echo "client did not finish loading"; exit 1; }; for m in aerostone jei mezz_config jade; do grep -qF "($m)" run/logs/latest.log || { echo "mod $m not in the mod list"; exit 1; }; done; ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"'`
Status: done

## Step 3: Sable in the dev run; link wires by world distance
Files: build.gradle, src/main/resources/META-INF/neoforge.mods.toml, src/main/java/com/aerostone/WireCoilItem.java
Do:
- `build.gradle`:
  - Add a repository: `exclusiveContent { forRepository { maven { url = 'https://maven.ryanhcode.dev/releases' } }; filter { includeGroup 'dev.ryanhcode.sable'; includeGroup 'dev.ryanhcode.sable-companion' } }`.
  - Add two dependencies, each with a one-line comment:
    - `compileOnly 'dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:1.6.0'`. Comment: Sable's public API; Sable bundles and implements it, so it is not bundled here.
    - `runtimeOnly('dev.ryanhcode.sable:sable-neoforge-1.21.1:2.0.6') { transitive = false }`. Comment: its POM pulls Create; the jar already bundles Veil, the physics natives and Companion.
- `neoforge.mods.toml`: add `[[dependencies.aerostone]]` with modId `sable`, `type="required"`, `versionRange="[2.0.6,)"`, `ordering="NONE"` and `side="BOTH"`.
- `WireCoilItem`:
  - Replace `!start.pos().closerThan(pos, MAX_LENGTH)` with `SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(start.pos()), Vec3.atCenterOf(pos)) >= MAX_LENGTH * MAX_LENGTH`.
  - Imports: `dev.ryanhcode.sable.companion.SableCompanion` and `net.minecraft.world.phys.Vec3`.
  - Comment: either end may sit on a Sable sub-level, whose blocks live far away in its plot; Companion measures in world space.
  - Keep the check order, so the distance check still runs before the start chunk is touched.
- Use Companion's API (`dev.ryanhcode.sable.companion.*`). Reading Sable's sources to understand its behavior is allowed; do not copy its code into Aerostone and do not modify or contribute to the Sable project.
Done when: `nix develop -c ./gradlew test` and `grep -q 'modId="sable"' src/main/resources/META-INF/neoforge.mods.toml` and `grep -q distanceSquaredWithSubLevels src/main/java/com/aerostone/WireCoilItem.java` and `sh -c 'nix develop -c ./gradlew -q dependencies --configuration runtimeClasspath > build/deps.txt; nix develop -c ./gradlew -q dependencies --configuration compileClasspath > build/deps-compile.txt; grep -q "dev.ryanhcode.sable:sable-neoforge-1.21.1:2.0.6" build/deps.txt && grep -q "dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:1.6.0" build/deps-compile.txt || { echo "sable deps missing"; exit 1; }; ! grep -E "FAILED|sable-companion|com.simibubi.create|foundry.veil" build/deps.txt'`
Status: done

## Step 4: Wires find their ends by connector UUID
Files: src/main/java/com/aerostone/Aerostone.java, src/main/java/com/aerostone/ConnectorBlockEntity.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/SignalReceiverBlock.java, src/main/java/com/aerostone/client/ConnectorRenderer.java
Do:
- `Aerostone.java`:
  - Add `DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID)` and register it on `bus`.
  - Add `LOADED_CONNECTORS = ATTACHMENTS.register("loaded_connectors", () -> AttachmentType.<Map<UUID, ConnectorBlockEntity>>builder(() -> new ConcurrentHashMap<>()).build())`, typed `DeferredHolder<AttachmentType<?>, AttachmentType<Map<UUID, ConnectorBlockEntity>>>`.
  - Comment: a runtime index of loaded connectors per Level, on both sides; no serializer, so it lives and dies with its Level.
- `ConnectorBlockEntity`:
  - Fields and methods:
    - `private UUID uuid = UUID.randomUUID()` with a `uuid()` getter
    - `Set<UUID> links` with `links()`
    - `link(UUID)` and `unlink(UUID)`, which keep the existing `changed()`
  - Save:
    - `tag.putUUID("uuid", uuid)`, with a comment: chunk saving writes the block entity type into "id".
    - "links" as a `ListTag` of `NbtUtils.createUUID`, always written.
  - Load:
    - Clear the links, then read `tag.getList("links", Tag.TAG_INT_ARRAY)` through `NbtUtils.loadUUID`. Old long-array links read as empty.
    - If `tag.hasUUID("uuid")` and the value differs from `uuid`:
      1. `boolean indexed = level != null && level.getData(Aerostone.LOADED_CONNECTORS).remove(uuid, this)`
      2. `uuid = loaded`
      3. if `indexed`, put the entry back under the new UUID.
    - Comment: the UUID can arrive after onLoad, from a client update packet or a mod that places the block and then loads its NBT.
  - `public static ConnectorBlockEntity find(Level level, UUID id)`: look the id up in `level.getData(Aerostone.LOADED_CONNECTORS)` and return the entry only if it is non-null and `!isRemoved()`; otherwise return null.
  - `onLoad()`: call `super.onLoad()`, then `level.getData(Aerostone.LOADED_CONNECTORS).put(uuid, this)`. Comment: NeoForge calls this on both sides once the block entity is in the level; a moved copy overwrites the entry.
  - `setRemoved()`: call `super.setRemoved()`, then, if `level != null`, `...remove(uuid, this)`. Comment: only its own entry, so an old copy going away can't evict its moved replacement.
- `ConnectorBlock.onRemove`:
  - Add `!moved` to the condition. Comment: a mod moving this block, e.g. Sable assembling a sub-level, carries the block entity and its wires along.
  - For each `UUID other : be.links()`, find it with `ConnectorBlockEntity.find` and, if found, call `unlink(be.uuid())`.
  - The coil drop is unchanged. Add a comment: `shortcut: a far end that is not loaded keeps a dead link and drops one extra coil if broken later; rare with 16-block wires`.
- `WireCoilItem`: check for an existing wire with `a.links().contains(b.uuid())`, and link with `a.link(b.uuid()); b.link(a.uuid());`.
- `SignalReceiverBlock`: the search now runs over `ConnectorBlockEntity` nodes, with no change to `SignalNetwork`.
  - Start from each mounted connector (FACING == d) whose `level.getBlockEntity(c)` is a `ConnectorBlockEntity`.
  - `links(level, be)` maps `be.links()` through `ConnectorBlockEntity.find`, drops nulls, and keeps the unloaded-parts shortcut comment.
  - `source(level, be)` reads the `SignalTransmitterBlockEntity` at `be.getBlockPos().relative(FACING.getOpposite())`, still guarded by `level.isLoaded`.
- `ConnectorRenderer`:
  - Draw a link only if `be.uuid().compareTo(id) < 0` and `ConnectorBlockEntity.find(be.getLevel(), id)` is non-null. dx/dy/dz come from that block entity's `getBlockPos()`.
  - The shortcut comment becomes: `shortcut: a wire is drawn only while both ends are loaded on the client; fine for 16-block wires`.
Done when: `nix develop -c ./gradlew test` and `grep -q 'putUUID("uuid"' src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q 'remove(uuid, this)' src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q 'void onLoad()' src/main/java/com/aerostone/ConnectorBlockEntity.java` and `! grep -q 'Set<BlockPos>' src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q LOADED_CONNECTORS src/main/java/com/aerostone/Aerostone.java` and `grep -q '!moved' src/main/java/com/aerostone/ConnectorBlock.java` and `grep -q 'ConnectorBlockEntity.find' src/main/java/com/aerostone/SignalReceiverBlock.java` and `grep -q 'ConnectorBlockEntity.find' src/main/java/com/aerostone/client/ConnectorRenderer.java`
Status: done

## Step 5: Snap wires whose ends drift too far apart
Files: src/main/java/com/aerostone/WireCoilItem.java, src/main/java/com/aerostone/ConnectorBlock.java, src/main/java/com/aerostone/ConnectorBlockEntity.java
Do:
- `WireCoilItem`: add `public static final int SNAP_LENGTH = 20;`. Comment: a wire snaps beyond this; the slack over MAX_LENGTH keeps a full-length wire from snapping on physics jitter.
- `ConnectorBlock`: override `public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type)`. Return null on the client. On the server return `(l, p, s, be) -> { if (be instanceof ConnectorBlockEntity c) c.serverTick(); }`.
- `ConnectorBlockEntity.serverTick()`: loop over `List.copyOf(links)`. For each `other`:
  1. `o = find(level, other)`. If it is null, continue: the far end isn't loaded, so there is nothing to measure.
  2. If `!o.links().contains(uuid)`, call `unlink(other)` and continue. No coil drops. Comment: the far end already dropped this wire, e.g. it broke while this end was being moved.
  3. If `SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, Vec3.atCenterOf(worldPosition), Vec3.atCenterOf(o.getBlockPos())) > SNAP_LENGTH * SNAP_LENGTH`:
     - call `unlink(other)` and `o.unlink(uuid)`
     - call `Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), new ItemStack(Aerostone.WIRE_COIL.get()))`
- Add a comment on the method: both ends run this, and whichever ticks first snaps the wire for both, so exactly one coil drops. A drop at a plot position is fine because Sable moves entities spawned in a plot out to the world.
Done when: `nix develop -c ./gradlew test` and `grep -q 'SNAP_LENGTH = 20' src/main/java/com/aerostone/WireCoilItem.java` and `grep -q getTicker src/main/java/com/aerostone/ConnectorBlock.java` and `grep -q serverTick src/main/java/com/aerostone/ConnectorBlockEntity.java` and `grep -q distanceSquaredWithSubLevels src/main/java/com/aerostone/ConnectorBlockEntity.java`
Status: done

## Step 6: Draw wires on moving sub-levels
Files: src/main/java/com/aerostone/client/ConnectorRenderer.java
Do:
- `shouldRenderOffScreen(be)` returns `!SableCompanion.INSTANCE.isInPlotGrid(be)`. Comment: Sable draws sub-level block entities with the sub-level transform; only world connectors go on vanilla's off-screen list.
- `getRenderBoundingBox(be)` returns `new AABB(be.getBlockPos()).inflate(WireCoilItem.SNAP_LENGTH)`. Comment: it covers every wire end within reach, and it is finite because an infinite box is not proven under Sable's sub-level transform.
- In `render`, with `pt = partialTick`:
  - Once per call, get `ClientSubLevelAccess here = SableCompanion.INSTANCE.getContainingClient(pos)`. It is null in the world.
  - For each drawn wire, put the far end in this connector's frame, which is the frame of the PoseStack the renderer gets:
    1. `Vec3 end = Vec3.atCenterOf(other.getBlockPos())`
    2. If `far = getContainingClient(other.getBlockPos())` is non-null, `end = far.renderPose(pt).transformPosition(end)`.
    3. If `here` is non-null, `end = here.renderPose(pt).transformPositionInverse(end)`.
    4. `Vec3 d = end.subtract(Vec3.atCenterOf(pos))`. Use d for dx/dy/dz.
  - The sag direction is `down = here == null ? new Vec3(0, -1, 0) : here.renderPose(pt).transformNormalInverse(new Vec3(0, -1, 0))`.
    - Pass it to `ribbon`, as three floats or a Vec3.
    - Replace `y -= sag` with `p += down * sag`, where `sag = 4 * t * (1 - t) * 0.05f * len`: `x = 0.5f + dx * t + sx * sag`, and the same for y and z.
  - Keep both ribbons, the colours, the light, `SEGMENTS`, and the perpendicular computed from d.
- Without sub-levels, Companion's default implementation returns null and false everywhere, so a world wire is drawn exactly as before.
Done when: `nix develop -c ./gradlew test` and `grep -q renderPose src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q transformPositionInverse src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q transformNormalInverse src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q isInPlotGrid src/main/java/com/aerostone/client/ConnectorRenderer.java` and `grep -q 'inflate(WireCoilItem.SNAP_LENGTH)' src/main/java/com/aerostone/client/ConnectorRenderer.java` and `! grep -q 'AABB.INFINITE' src/main/java/com/aerostone/client/ConnectorRenderer.java`
Status: done

## Step 7: Smoke-run with Sable, full build, in-world checklist
Files: none expected (only files from Steps 1-6, if a run fails)
Do:
- Run the `Done when` commands. The smoke run works as in Step 2, and the Mod List must now also show sable, sablecompanion and veil. Seeing them proves that Sable's bundled jars unpack in an MDG dev run.
- Failures are handled as in Step 2. One fallback: if Sable's bundled mods are missing but Sable itself loads, move Sable from `runtimeOnly` to a `devMods` configuration. A `Copy` task copies it into `run/mods/`, and `runClient` depends on that task; FML's mods-folder locator always unpacks bundled jars.
- The client stops at the title screen, so Sable's physics natives and all wire code run only in the user's check.
- Finish by giving the user this checklist. Use a fresh creative world, because connectors in older dev worlds load unwired. For sub-levels, run `/sable` and use tab-completion to find its assemble and disassemble subcommands.
  1. Wires survive a move (the plan's load-bearing assumption):
     - Wire a ground connector to a connector on a block, then assemble that block into a sub-level. If `/sable` offers it, disassemble it again.
     - The wire should survive both and no coil should drop.
     - If it breaks with one coil instead, report it: then only wires made after assembly survive.
  2. On one moving sub-level, wire a transmitter to a receiver and type 200. The receiver shows "Signal: 200".
  3. Make wires from a sub-level to the world and between two sub-levels. Each wire follows both ends as they move, sags downward, and carries the signal.
  4. Snapping:
     - Wire a connector high on a tall pillar to one on a block 3 blocks away at the same height.
     - Assemble that block, so it falls.
     - Once the ends are more than 20 blocks apart, the wire snaps and exactly one coil drops.
  5. The transmitter GUI opens on a sub-level and stays open while you type. Vanilla's container range check has to account for the sub-level.
  6. Breaking a connector on a sub-level drops one coil per wire and removes its wires.
  7. Regression check in the plain world:
     - JEI lists the 4 recipes, and each block drops itself.
     - Wiring a transmitter to a receiver and typing 200 still shows "Signal: 200".
Done when: `sh -c 'touch build/smoke-start; nix develop -c timeout 300 ./gradlew runClient > build/runclient.out 2>&1; test run/logs/latest.log -nt build/smoke-start || { echo "no fresh game log"; exit 1; }; grep -q "textures/atlas/gui.png-atlas" run/logs/latest.log || { echo "client did not finish loading"; exit 1; }; for m in aerostone jei mezz_config jade sable sablecompanion veil; do grep -qF "($m)" run/logs/latest.log || { echo "mod $m not in the mod list"; exit 1; }; done; ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"'` and `nix develop -c ./gradlew build`
Status: done
