# Rename the mod id and namespace to int16stone
Goal: The mod id, the asset and data namespace and every registered id become `int16stone` (all lowercase), so blocks read `int16stone:connector` and so on. Worlds, items and schematics saved under the old `aerostone:*` ids still load.
Decisions:
- Only ids change: the mod id (`Aerostone.MODID`, `neoforge.mods.toml`, the `mods {}` block and game-test namespace in `build.gradle`), the namespaces `assets/aerostone` and `data/aerostone`, every `aerostone:` reference in JSON, and translation keys (`block.aerostone.*`, `gui.aerostone.*`, `itemGroup.aerostone`, ...). The display name is already `int16stone`, and "keep lowercase" means no capital in any id or name.
- The package `com.aerostone`, the class names (`Aerostone`, `AerostoneClient`, `AerostoneConfig`) and the maven `group = 'com.aerostone'` stay. They are not ids, nobody asked to change them, and renaming them would touch every Java file for no player-visible gain. So the replace rule is: change every lowercase `aerostone` that is not right after `com.` or `com/`.
- Old saves keep working through registry aliases. A new `Aerostone.aliasOldIds(DeferredRegister<?>)` maps `aerostone:<path>` to `int16stone:<path>` for every entry of a register, using a constant `Aerostone.OLD_MODID = "aerostone"` (the only old-namespace literal left in `src/`). A cross-namespace alias is legal and resolves in `get`, `getHolder` and command lookups (`docs/notes.md`, Registries). Only persisted registries get aliases: blocks, items, block entity types and data components. Menus, creative tabs, payloads and the `loaded_connectors` attachment (no serializer) are never saved.
- The aliases ship in the same step as the rename. A rename-only commit would wipe every `aerostone:*` block and item from any world opened on it.
- The COMMON config file name follows the mod id, so the old `aerostone-common.toml` (only the `overflow` choice) goes unread and the setting falls back to its default. This plan accepts that reset and does not pin the old file name, which would keep `aerostone` in a user-facing file name forever.
- Out of scope: the repo directory and the absolute paths that contain it, `run/` (worlds and JEI config), old plans (history), and `CLAUDE.md`. Its asset-path line goes stale, and the user updates it.
- In `scripts/`, only `aerostone:` ids change. Test world names (`aerostone-wires`, ...), their JEI paths and the `com\.aerostone` log pattern stay.

## Step 1: Rename the mod id and namespace, aliasing the old ids
Files: src/main/resources/assets/aerostone -> assets/int16stone, src/main/resources/data/aerostone -> data/int16stone, src/main/resources/**/*.json, src/main/resources/META-INF/neoforge.mods.toml, src/main/java/com/aerostone/**/*.java (Aerostone.java, create/CreateIntegration.java, aeronautics/AeronauticsIntegration.java by hand), build.gradle, .vscode/launch.json
Do: This step is mechanical and stays atomic, even though it touches about 330 files: two `git mv`s of the namespace directories, then one scripted replace of lowercase `aerostone` not preceded by `com.`/`com/` across `src/`, `build.gradle` and `.vscode/launch.json`. That covers `MODID`, `modId` and `[[dependencies.*]]` in the mods.toml, the `mods { aerostone {...} }` block, the game-test and datagen arguments, `fml.modFolders`, JSON model, texture, loot, recipe and tag references (including `data/create/tags/block/safe_nbt.json` and `data/minecraft/tags/item/dyeable.json`), lang keys, the hard-coded translation keys and the `"aerostone"` texture namespace in `client/SignalCircuitScreen.java`, and the tab id.
Then by hand, add `public static final String OLD_MODID = "aerostone"` and `static void aliasOldIds(DeferredRegister<?> register)` to `Aerostone`. Call it after the register's entries exist and before `register(bus)` (aliases after `RegisterEvent` throw) for:
- `Aerostone`: BLOCKS, ITEMS, BLOCK_ENTITIES, COMPONENTS.
- `CreateIntegration`: BLOCKS, ITEMS, BLOCK_ENTITIES.
- `AeronauticsIntegration`: BLOCKS, ITEMS.
The existing `wire_coil` alias stays, and old saves also hold `aerostone:wire_coil`, which is not an entry. Alias it explicitly to `int16stone:black_wire_coil`, without duplicating any alias the loop adds (a duplicate throws).
Done when: nix develop -c ./gradlew test && grep -q 'modId="int16stone"' src/main/resources/META-INF/neoforge.mods.toml && test -d src/main/resources/assets/int16stone && test -d src/main/resources/data/int16stone && test -z "$(find src -path '*aerostone*' ! -path '*com/aerostone*')" && test -z "$(grep -rIP '(?<!com[./])aerostone' src build.gradle .vscode | grep -v 'OLD_MODID = "aerostone"')" && grep -q aliasOldIds src/main/java/com/aerostone/create/CreateIntegration.java
Status: done

## Step 2: Move the in-world scripts to the new ids and check the aliases
Files: scripts/*.sh
Do: In every script, change the `aerostone:` ids in commands to `int16stone:`. Leave world names, JEI paths and `com\.aerostone` alone. In each script's final log check, match both `aerostone:` and `int16stone:` on WARN/ERROR lines, because a leftover old-namespace reference is the typical failure here.
In `scripts/inworld-wires.sh`, add an alias check that fails the script through the script's existing failure pattern:
- `setblock` with the old id `aerostone:reader` at a free spot, then assert that `int16stone:reader` is there.
- `give` an `aerostone:punch_card` carrying an `aerostone:circuit` component, then assert that the player holds an `int16stone:punch_card` with `int16stone:circuit`. This proves that component aliases decode.
The block entity type alias cannot be reached by command and stays unchecked.
Done when: nix develop -c ./gradlew test && grep -q 'aerostone:reader' scripts/inworld-wires.sh && grep -q 'int16stone:connector' scripts/inworld-circuit.sh && scripts/inworld-wires.sh (Bash tool 10-minute timeout, no dev client already running)
Status: done

## Step 3: Art sources and architecture map
Files: art/*.java, art/*.bbmodel, docs/architecture.md
Do: Point the `OUT` paths and comments in `art/*.java` at `assets/int16stone`, and change the lowercase `aerostone` namespace in `art/*.bbmodel`. The capitalised `Aerostone` in absolute paths stays. In `docs/architecture.md`, rewrite the Stack line: the display name, jar, mod id and namespace are `int16stone`; the package and class names stay `com.aerostone`/`Aerostone*`; and `Aerostone.aliasOldIds` keeps old `aerostone:*` saves loading. Update the namespace paths and the id mentions (`aerostone:circuit`, `aerostone:wire_coils`, the `aerostone` tab, "other `aerostone` blocks") to `int16stone`, but keep the `com/aerostone` source paths.
Done when: nix develop -c ./gradlew test && test -z "$(grep -rIP '(?<!com[./])aerostone' art)" && grep -q 'aliasOldIds' docs/architecture.md && grep -q 'assets/int16stone' docs/architecture.md
Status: todo
