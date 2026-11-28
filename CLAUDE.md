## Workflow commands (planned)
- Format: none planned (Forge MDK ships no formatter; add one only if the first build step does)
- Lint: none planned
- Test: `nix develop -c ./gradlew test`
- Build: `nix develop -c ./gradlew build` (run once at the end of a /work run, not per step)

Notes: Stack is Minecraft 1.21.1 Forge mod (Java 21, Gradle via the ForgeGradle MDK wrapper). All tools (JDK, Gradle, etc.) come from `flake.nix`; always run commands through `nix develop -c`. The first build step must create `flake.nix` and the MDK project layout (`build.gradle`, `gradlew`) so these commands work. Blockbench (via MCP) and a pixel-art editor are for generating textures/models, not build steps.
