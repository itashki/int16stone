## Workflow commands (planned)
- Format: none planned (Forge MDK ships no formatter; add one only if the first build step does)
- Lint: none planned
- Test: `nix develop -c ./gradlew test`
- Build: `nix develop -c ./gradlew build` (run once at the end of a /work run, not per step)

Notes: Stack is Minecraft 1.21.1 Forge mod (Java 21, Gradle via the ForgeGradle MDK wrapper). All tools (JDK, Gradle, etc.) come from `flake.nix`; always run commands through `nix develop -c`. The first build step must create `flake.nix` and the MDK project layout (`build.gradle`, `gradlew`) so these commands work. Blockbench (via MCP) and a pixel-art editor are for generating textures/models, not build steps.

## Asset tools
- The editors come from the dev shell: `nix develop -c blockbench` for models and `nix develop -c pixelorama` for textures.
- One-time setup per machine: in Blockbench, go to File > Plugins > Load Plugin from URL, paste `https://jasonjgardner.github.io/blockbench-mcp-plugin/mcp.js` and accept any permission prompt. While Blockbench runs, Claude Code reaches it through `.mcp.json` at `http://localhost:3000/bb-mcp` (the port and endpoint are under Blockbench Settings > General).
- Block and item models use Blockbench's "Java Block/Item" format. Exported `.json` models go in `src/main/resources/assets/aerostone/models/{block,item}/`, 16x16 PNG textures go in `src/main/resources/assets/aerostone/textures/{block,item}/`, and editable sources (`.bbmodel`, `.pxo`) go in `art/`.
- After changing the dev shell, check the game once with `nix develop -c ./gradlew runClient`.
