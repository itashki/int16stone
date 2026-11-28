## Workflow commands
- Format: none (Forge MDK ships no formatter)
- Lint: none
- Test: `nix develop -c ./gradlew test`
- Build: `nix develop -c ./gradlew build` (run once at the end of a /work run, not per step)

Notes: Minecraft 1.21.1 Forge mod (Gradle via the ForgeGradle MDK wrapper). All tools (JDKs, Gradle wrapper, Blockbench, Pixelorama) come from `flake.nix`; always run commands through `nix develop -c`. JDK 21 runs Gradle and the game; JDK 25 is only for ForgeGradle's Mavenizer; JDK 8 is only for ForgeGradle's SlimeLauncher (`runClient` task creation). Gradle never downloads JDKs (foojay resolver removed). `runClient` configures, but a real launch has not been verified yet.

## Asset tools
- The editors come from the dev shell: `nix develop -c blockbench` for models and `nix develop -c pixelorama` for textures.
- One-time setup per machine: in Blockbench, go to File > Plugins > Load Plugin from URL, paste `https://jasonjgardner.github.io/blockbench-mcp-plugin/mcp.js` and accept any permission prompt. While Blockbench runs, Claude Code reaches it through `.mcp.json` at `http://localhost:3000/bb-mcp` (the port and endpoint are under Blockbench Settings > General).
- Block and item models use Blockbench's "Java Block/Item" format. Exported `.json` models go in `src/main/resources/assets/aerostone/models/{block,item}/`, 16x16 PNG textures go in `src/main/resources/assets/aerostone/textures/{block,item}/`, and editable sources (`.bbmodel`, `.pxo`) go in `art/`.
- After changing the dev shell, check the game once with `nix develop -c ./gradlew runClient`.
