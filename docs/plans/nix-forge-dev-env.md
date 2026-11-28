# Nix dev environment for the Aerostone Forge 1.21.1 mod
Goal: One `nix develop` shell supplies everything needed to build and run a Minecraft 1.21.1 Forge mod on this NixOS machine (JDKs, game runtime libraries), plus Blockbench wired to Claude Code through its MCP plugin and Pixelorama for future models and textures. The project is the Forge 1.21.1 MDK renamed to mod id `aerostone`, and `nix develop -c ./gradlew build` builds it.
Decisions:
- Nix scope: a flake devShell (x86_64-linux only, nixpkgs `nixos-26.11` = the host's release; JDKs and editors are binary-cached, checked) supplies JDKs, native libraries and editors. The MDK's Gradle wrapper (9.3.1) and ForgeGradle keep fetching Gradle, Minecraft and Forge: FG downloads and remaps Minecraft at build time (unfree, not packageable in Nix), and nixpkgs' `gradle_9` is 9.9.2, not the version the MDK pins.
- Two JDKs, both from Nix. `jdk21` sits in `packages`; its setup hook makes `JAVA_HOME` = JDK 21 inside `nix develop`, overriding the host's exported JDK 25 (checked, so no explicit `JAVA_HOME`). It runs Gradle, compiles (MDK toolchain 21) and runs the game. JDK 25 is needed only because ForgeGradle 7.0.41 runs its Mavenizer tool on a strict Java 25 toolchain (`Tools.MAVENIZER` + `launcherForStrictly`, read from the FG jar). The shell exports `JAVA25_HOME`, and `gradle.properties` points Gradle at it via `org.gradle.java.installations.fromEnv`. The MDK's foojay resolver is deleted so Gradle can never download a non-Nix JDK; a missing JDK fails loudly instead.
- `git init` in Step 1: outside git, every `nix develop` copies the whole tree (including `build/`, `run/`, `.gradle/`) into /nix/store. Inside git only tracked files are copied, and flake files must be `git add`ed to be visible, even to `nix flake lock` (checked). This works before the first commit (checked with Nix 2.35).
- Forge 1.21.1-52.1.20 (current recommended). Mod id `aerostone`, group/package `com.aerostone`. The MDK demo code (example block/item/tab/config, no assets) is not copied. A bare `@Mod` class is enough: FML 52 falls back to a no-arg constructor (read from `FMLModContainer` bytecode).
- runClient on NixOS: `LD_LIBRARY_PATH` = `/run/opengl-driver/lib` (GPU drivers) plus the library list nixpkgs' `prismlauncher` wrapper uses (it already runs Minecraft on this machine), minus its Wayland, Vulkan, controller and system-GLFW/OpenAL extras. LWJGL's bundled GLFW/OpenAL then use X11 (XWayland) and libpulse (PipeWire pulse is enabled). `flite` stays for the narrator (accessibility).
- Editors: nixpkgs `blockbench` 5.2.2 (the MCP plugin needs >= 5.0.0) and `pixelorama` (MIT). Aseprite is unfree; LibreSprite is stale.
- MCP: `jasonjgardner/blockbench-mcp-plugin` (the most-used Blockbench MCP, v1.10.1), using its desktop plugin over HTTP at `http://localhost:3000/bb-mcp`. Claude Code speaks HTTP natively, so this is one `.mcp.json` entry with no Node in the flake. Its headless stdio mode is skipped (npx/Bun runtime downloads, not asked for). Loading the plugin inside Blockbench is a one-time manual GUI step (Blockbench keeps plugins in its own profile, which Nix does not manage); CLAUDE.md documents it.

## Step 1: Nix dev shell and Forge build files
Files: flake.nix, flake.lock, .gitignore, gradlew, gradle/wrapper/gradle-wrapper.jar, gradle/wrapper/gradle-wrapper.properties, build.gradle, settings.gradle, gradle.properties
Do:
- Run `git init` in the project root.
- Download https://maven.minecraftforge.net/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-mdk.zip into a temp dir and extract it (e.g. `nix run nixpkgs#unzip -- ...`). Copy only these files verbatim into the project root: `gradlew`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`, `build.gradle`, `settings.gradle`, `gradle.properties`, `.gitignore`. Leave out `src/` (Step 2 writes it), `gradlew.bat`, `.gitattributes`, `LICENSE.txt` and `changelog.txt`. Make sure `gradlew` is executable.
- `flake.nix`: input `nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.11"`, `pkgs = nixpkgs.legacyPackages.x86_64-linux`, output `devShells.x86_64-linux.default = pkgs.mkShell { packages = [ pkgs.jdk21 ]; JAVA25_HOME = pkgs.jdk25.home; }`. Add a one-line comment on `JAVA25_HOME`: ForgeGradle 7 runs its Mavenizer tool on a strict Java 25 toolchain. No flake-utils, no other systems, and no explicit `JAVA_HOME` (the jdk21 setup hook sets it).
- `settings.gradle`: delete the `plugins { id 'org.gradle.toolchains.foojay-resolver-convention' ... }` block (Gradle must not download JDKs outside Nix) and set `rootProject.name = 'aerostone'`.
- `gradle.properties`: append `org.gradle.java.installations.fromEnv=JAVA25_HOME` with a one-line comment saying the JDK 25 comes from flake.nix.
- `build.gradle`: replace every `examplemod`. Set `group = 'com.aerostone'`, and set the gameTest namespace and the data run `--mod` value to `aerostone`. Change nothing else.
- Stage before locking: inside git, Nix only sees tracked files, and `nix flake lock` fails on an untracked `flake.nix`. Run `git add flake.nix`, then `nix flake lock`, then `git add -A`. Do not commit.
- The first Gradle run downloads Gradle, Minecraft and Forge and runs Mavenizer. It can take over 10 minutes, so use a long timeout or run it in the background.
Done when: `nix develop -c sh -c '$JAVA_HOME/bin/java -version' 2>&1 | grep -q 'version "21'` and `! grep -q foojay settings.gradle` and `git ls-files --error-unmatch flake.nix flake.lock gradlew` and `nix develop -c ./gradlew build`
Status: done

## Step 2: Minimal aerostone mod sources
Files: src/main/java/com/aerostone/Aerostone.java, src/main/resources/META-INF/mods.toml, src/main/resources/pack.mcmeta
Do:
- `Aerostone.java`: `package com.aerostone;`, import `net.minecraftforge.fml.common.Mod`, then `@Mod(Aerostone.MODID) public final class Aerostone { public static final String MODID = "aerostone"; }`. No constructor, registries, config or logger.
- Copy `mods.toml` and `pack.mcmeta` from the same MDK zip (`src/main/resources/...`).
- In `mods.toml`, replace every `examplemod` with `aerostone`, including both `[[dependencies.examplemod]]` tables and the commented `logoFile` line. Set `displayName="Aerostone"` and a one-line description, and delete the placeholder `authors=` line.
- In `pack.mcmeta`, set the description to `"aerostone resources"` (the MDK's `${mod_id}` is never expanded).
Done when: `nix develop -c ./gradlew build` and `nix develop -c jar tf build/libs/aerostone-1.0.0.jar | grep -q 'com/aerostone/Aerostone.class'` and `grep -q 'modId="aerostone"' src/main/resources/META-INF/mods.toml` and `! grep -rqi examplemod build.gradle settings.gradle src`
Status: done

## Step 3: Game runtime libraries for runClient
Files: flake.nix
Do:
- Add this to the devShell: `LD_LIBRARY_PATH = "/run/opengl-driver/lib:" + pkgs.lib.makeLibraryPath (with pkgs; [ (lib.getLib stdenv.cc.cc) libGL libx11 libxcursor libxext libxrandr libxxf86vm libpulseaudio alsa-lib udev flite ]);`
- Add a one-line comment: LWJGL dlopens these when `./gradlew runClient` starts the game; it is the same set as nixpkgs' prismlauncher wrapper, and `/run/opengl-driver/lib` holds the NixOS GPU drivers.
- Use exactly these attribute names (nixpkgs 26.11 moved the X11 libs out of `xorg`). Do not add wayland, libxkbcommon, libdecor, vulkan-loader, openal or glfw.
Done when: `nix develop -c sh -c 'for l in libGL.so.1 libX11.so.6 libXcursor.so.1 libXext.so.6 libXrandr.so.2 libXxf86vm.so.1 libpulse.so.0 libasound.so.2 libudev.so.1 libflite.so.1 libstdc++.so.6; do ls $(echo "$LD_LIBRARY_PATH" | tr ":" " ") 2>/dev/null | grep -qx "$l" || { echo "missing $l"; exit 1; }; done'` and `nix develop -c sh -c 'echo "$LD_LIBRARY_PATH"' | grep -q '^/run/opengl-driver/lib:'`
Status: done

## Step 4: Blockbench and Pixelorama in the dev shell
Files: flake.nix
Do: Add `pkgs.blockbench` and `pkgs.pixelorama` to the devShell `packages`, with a one-line comment: model and texture editors, launched with `nix develop -c blockbench` / `nix develop -c pixelorama`. Change nothing else.
Done when: `nix develop -c sh -c 'command -v blockbench && command -v pixelorama'`
Status: done

## Step 5: Blockbench MCP for Claude Code and asset notes
Files: .mcp.json, CLAUDE.md
Do:
- Write `.mcp.json` (project-scoped Claude Code MCP config) with exactly this content, pretty-printed: `{"mcpServers": {"blockbench": {"type": "http", "url": "http://localhost:3000/bb-mcp"}}}`.
- Append a `## Asset tools` section to the end of CLAUDE.md, leaving `## Workflow commands` untouched. Use these 4 bullets, in plain words:
  - The editors come from the dev shell: `nix develop -c blockbench` for models and `nix develop -c pixelorama` for textures.
  - One-time setup per machine: in Blockbench, go to File > Plugins > Load Plugin from URL, paste `https://jasonjgardner.github.io/blockbench-mcp-plugin/mcp.js` and accept any permission prompt. While Blockbench runs, Claude Code reaches it through `.mcp.json` at `http://localhost:3000/bb-mcp` (the port and endpoint are under Blockbench Settings > General).
  - Block and item models use Blockbench's "Java Block/Item" format. Exported `.json` models go in `src/main/resources/assets/aerostone/models/{block,item}/`, 16x16 PNG textures go in `src/main/resources/assets/aerostone/textures/{block,item}/`, and editable sources (`.bbmodel`, `.pxo`) go in `art/`.
  - After changing the dev shell, check the game once with `nix develop -c ./gradlew runClient`.
Done when: `python3 -c 'import json; assert json.load(open(".mcp.json"))["mcpServers"] == {"blockbench": {"type": "http", "url": "http://localhost:3000/bb-mcp"}}'` and `grep -q 'jasonjgardner.github.io/blockbench-mcp-plugin/mcp.js' CLAUDE.md` and `grep -q 'assets/aerostone/textures' CLAUDE.md`
Status: todo
