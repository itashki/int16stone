## Workflow commands
- Format: none (Forge MDK ships no formatter)
- Lint: none
- Test: `nix develop -c ./gradlew test`
- Build: `nix develop -c ./gradlew build` (run once at the end of a /work run, not per step)

Notes: Minecraft 1.21.1 NeoForge mod (Gradle via NeoForge's ModDevGradle plugin). All tools (JDK 21, Gradle wrapper, Blockbench, Pixelorama) come from `flake.nix`; always run commands through `nix develop -c`. JDK 21 runs Gradle and the game. Gradle never downloads JDKs (foojay resolver removed).

## Asset tools
- The editors come from the dev shell: `nix develop -c blockbench` for models and `nix develop -c pixelorama` for textures.
- One-time setup per machine: in Blockbench, go to File > Plugins > Load Plugin from URL, paste `https://jasonjgardner.github.io/blockbench-mcp-plugin/mcp.js` and accept any permission prompt. While Blockbench runs, Claude Code reaches it through `.mcp.json` at `http://localhost:3000/bb-mcp` (the port and endpoint are under Blockbench Settings > General).
- Block and item models use Blockbench's "Java Block/Item" format. Exported `.json` models go in `src/main/resources/assets/int16stone/models/{block,item}/`, 16x16 PNG textures go in `src/main/resources/assets/int16stone/textures/{block,item}/`, and editable sources (`.bbmodel`, `.pxo`) go in `art/`.
- After changing the dev shell, check the game once with `nix develop -c ./gradlew runClient`.

## Project map
- Read `docs/architecture.md` before exploring the codebase. It lists where each part lives and how to add a block or item.
