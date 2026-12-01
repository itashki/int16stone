# Signal Circuit: modulo explodes, movable nodes, live values, node memory, unload safety
Goal: MODULO by a real 0 blows up the block as DIVIDE does, and in the Circuit tab nodes can be dragged and show live values, with a progress bar on timers. A node keeps its memory (output, flip-flop state, hold timer) through every edit until that node is deleted. Circuits keep their design and memory across a save, unload and reload, and an in-world check proves it.
Decisions:
- Modulo applies everywhere DIVIDE explodes: standalone `signal_modulo` gates too, not only circuit nodes. The circuit copies the gate rules, so splitting them would surprise players. One pure predicate on `GateOp`, `boolean explodes(int[] in)` (DIVIDE or MODULO with a real 0, not NONE, on port B), replaces the two DIVIDE checks in `SignalGateBlockEntity.evaluate` and `Circuit.tick`. `GateOp.eval` keeps returning NONE for x/0 and x%0. The divide and modulo `.desc` lang lines say "no signal on zero", which is now wrong for both; they change to say the gate explodes on a zero signal.
- Node identity: each `Circuit.Node` gets a persistent `int id`, and the `Circuit` gets a `nextId` counter that never goes back, so a deleted node's id is never reused. `addNode` takes `nextId++`. Runtime state carries over by id plus kind and no longer by index. This is why an edit no longer resets everything; the old reset existed because `removeNode` shifts indices. Wires stay index-based, so existing NBT keys and `data merge` scripts keep working. New NBT keys: `id` per node and a top-level `nextId`. `sanitize` gives a node a fresh id when its id is missing (read as -1) or repeats an earlier node's id, and raises `nextId` above every id. Old worlds and scripts that write nodes without ids load this way.
- Trust: the client sends ids in the design. A forged id can only take over the state of a live node of the same kind, and a reused deleted id finds nothing, because the server matches against its current nodes only. Matching on kind as well means a DIVIDE can never inherit another kind's stale 0.
- Moving a node is a design edit: `moveNode(i, x, y)`, clamped like `addNode`. The screen sends it once, on mouse release, and never while dragging, because every `send()` makes the server propagate on all six faces.
- Live values travel in a new clientbound payload, `CircuitLivePayload(int containerId, int[] ids, int[] outputs, int[] inputs)`, sent only to players who have the menu open. `ids`/`outputs` hold each node's id and runtime output; `inputs` is the 96 values the input terminals read on the last evaluation (sign*16+channel). `SignalCircuitMenu` overrides `broadcastChanges()`, which `ServerPlayer.tick` calls every tick (see notes). It sends when the data differs from the last send, so the first tick after opening always sends. The client handler stores the arrays on the open menu when its `containerId` matches, and the screen reads them from there.
  - Ruled out: `sendBlockUpdated` on every node change. A running timer would push the whole design NBT to every tracking client every 2 ticks.
  - Ruled out: `ContainerData` slots. They are shorts, so NONE does not fit.
  - The block entity keeps the last inputs in a transient field and exposes them; they are not saved.
- What the editor shows. Each node shows its live output (a dash for NONE), looked up by id; a node with no live entry yet shows nothing. Pin tooltips add the live value: an input port the value it receives, an input or output terminal the value on each of its wires. All of this is computed on the client from the live arrays through pure `Circuit` helpers that `tick` also uses: `int wireValue(Wire w, int[][] inputs)` (today's private `value`) and `int[] nodeInputs(int i, int[][] inputs)`. `nodeInputs` gives the port values with a timer's NONE inputs already replaced by its settings.
- Timer bar: a timer node draws a bar for one period. The "on" part (the first `length` ticks) is shaded, and a marker sits at `gameTime % period` (client level time). It uses the timer's effective inputs from `nodeInputs`, so wired overrides show. It also uses the clamped length and period from one pure helper, for example `GateOp.timerWindow(length, period)`. TIMER `eval` calls that same helper, so the clamps live in one place. The always-off case (length or period <= 0) and the always-on case (length >= period) draw an empty and a full bar.
- Serializable: this is already done. `SignalCircuitBlockEntity.write(Circuit)` / `read(CompoundTag)` are static, depend on no block entity, and `read` sanitizes, so a later "save circuit" feature can store that tag on an item or in a file. A design loaded through `applyDesign` already ignores runtime fields. No codec and no design-only format are added; only the two new keys join the tag.
- Lost on break: this is already true. The loot table drops a plain `signal_circuit` and copies no NBT. Nothing changes.
- Unload and restart: all design and runtime state is already in `saveAdditional`, and `last` is game time, which persists, so persistence needs a check rather than new code. Chunk unload and server stop take the same save and load path (`saveAdditional`, then a fresh block entity through `loadAdditional`). The in-world check therefore uses blockpilot `leave` + `join world`, a real disk round trip. A teleport-away check is ruled out: `execute unless loaded` passes for any chunk that is not entity-ticking, even one still in memory (notes).
- Load grace (mitigation, not a fix). On a restart or join, the circuit's chunk can tick before the chunks holding the far hops of its networks load, so it reads NONE for a moment. That can make a comparator emit a real 0 into a divisor (an explosion on restart) or clock a flip-flop. The circuit therefore skips `evaluate` (tick and `neighborChanged`) for 20 game ticks after `onLoad`, and its saved outputs stay in effect. `onLoad` fires when the chunk loads, not when it starts ticking (notes). So this covers restart and join, where everything loads within about a second, but not a player walking up to or away from a circuit whose network reaches 2+ chunks beyond it. Mark it `shortcut: only covers the load burst; partial networks while walking can still explode a DIVIDE/MODULO fed by a comparator or clock a flip-flop`.
  - Still open, the user's choice: a full fix needs links to know where their far ends are, a change to the connector format. Ruled out here: freezing while a network is only partly loaded. Links store only UUIDs, so an unloaded far end cannot be told apart from a dangling link (left when one end breaks while the other is unloaded), which would freeze the circuit forever.
- Skipped (not asked): undo, snapping to a grid while moving, drawing values on every wire, live values for standalone gates.

## Step 1: Modulo by zero explodes
Files: src/main/java/com/aerostone/GateOp.java, src/main/java/com/aerostone/SignalGateBlockEntity.java, src/main/java/com/aerostone/Circuit.java, src/main/resources/assets/aerostone/lang/en_us.json, src/test/java/com/aerostone/GateOpTest.java, src/test/java/com/aerostone/CircuitTest.java
Do: Add `GateOp.explodes(int[] in)` from Decisions. Use it in place of both DIVIDE checks, keeping the gate's existing explosion call and the circuit's explode return. Update the divide and modulo `.desc` lines. Tests: `explodes` is true for DIVIDE and MODULO with B = 0, and false for NONE on B and for other ops with B = 0. Flip `CircuitTest.modulo0StaysNone` so that a MODULO fed a real 0 makes `tick` return true.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.GateOpTest --tests com.aerostone.CircuitTest` and `grep -q "explodes(" src/main/java/com/aerostone/SignalGateBlockEntity.java`
Status: done

## Step 2: Stable node ids, memory kept across edits, moveNode
Files: src/main/java/com/aerostone/Circuit.java, src/main/java/com/aerostone/SignalCircuitBlockEntity.java, src/test/java/com/aerostone/CircuitTest.java
Do: Add `Node.id`, `Circuit.nextId`, the id assignment in `addNode` and `sanitize`, and `moveNode(int i, int x, int y)`, all as in Decisions. Add `void keepRuntime(Circuit old)`. It copies `output`, `last` and `st` from the old node with the same id and kind, leaves every other node reset, and copies the old terminal outputs. In `write`/`read`, add the `id` and `nextId` keys; `read` with no `id` key gives -1. `applyDesign` drops its index-based carry-over and calls `keepRuntime(circuit)` after `c.reset()`. The item check and the propagate-all stay as they are. Tests:
- Deleting one node keeps a later SR latch's memory and output, even though its index shifted.
- A node added after a delete never takes the deleted id.
- Matching ids with a different kind do not carry state.
- `sanitize` repairs missing and duplicate ids and raises `nextId`.
- `moveNode` clamps.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.CircuitTest` and `grep -q nextId src/main/java/com/aerostone/SignalCircuitBlockEntity.java`
Status: done

## Step 3: Live data to the open editor
Files: src/main/java/com/aerostone/Circuit.java, src/main/java/com/aerostone/GateOp.java, src/main/java/com/aerostone/SignalCircuitBlockEntity.java, src/main/java/com/aerostone/SignalCircuitMenu.java, src/main/java/com/aerostone/CircuitLivePayload.java, src/main/java/com/aerostone/Aerostone.java, src/test/java/com/aerostone/CircuitTest.java, src/test/java/com/aerostone/GateOpTest.java
Do:
- Make `wireValue` public, and add `nodeInputs` and `GateOp.timerWindow` (Decisions). `tick` and TIMER `eval` use them, so their behaviour does not change.
- The block entity stores the sign-indexed inputs of its last `evaluate` (all NONE before the first one) and exposes them.
- Add `CircuitLivePayload`, registered with `playToClient` next to the edit payload. Its handler must load no client-only classes, because it is registered from common code; it reaches the menu through the context's player. Check which thread the handler runs on, as the edit payload's handler did.
- `SignalCircuitMenu` gets the opening player (server side, from `createMenu`; client side, from the factory's inventory) and keeps the last arrays it sent. In `broadcastChanges` it sends to that player when the data changed, and does nothing on the client or when the block entity is gone.
- Expose the received arrays to the screen, for example as public fields on the menu, null until the first payload.
- Tests: `nodeInputs` with a wired timer override and an unwired port; `timerWindow` for the clamps and both edge cases.
Done when: `nix develop -c ./gradlew test --tests com.aerostone.CircuitTest --tests com.aerostone.GateOpTest` and `test -f src/main/java/com/aerostone/CircuitLivePayload.java` and `grep -q playToClient src/main/java/com/aerostone/CircuitLivePayload.java`
Status: done

## Step 4: Editor shows live values and timer bars, nodes move by drag
Files: src/main/java/com/aerostone/client/SignalCircuitScreen.java, src/main/resources/assets/aerostone/lang/en_us.json
Do:
- Left-dragging a node body (not a pin) moves it. While dragging, the local copy moves under the cursor. On release, `moveNode` and one `send()` apply it. A left click with no drag still selects the node for its settings panel, as now. Wiring from pins and middle-drag panning are unchanged.
- Draw each node's live output and the timer bar, and add live values to pin tooltips (Decisions). Build the live input grid from the menu's arrays and match nodes by id, so a local copy that is one edit ahead never shows another node's value.
- If the lang file needs a new key for "no signal" or the tooltip wording, add it.
Done when: `nix develop -c ./gradlew test` and `grep -q moveNode src/main/java/com/aerostone/client/SignalCircuitScreen.java` and `grep -q nodeInputs src/main/java/com/aerostone/client/SignalCircuitScreen.java`
Status: done

## Step 5: Load grace and the unload and restart check
Files: src/main/java/com/aerostone/SignalCircuitBlockEntity.java, scripts/inworld-circuit.sh
Do: Add the 20-tick load grace from Decisions: record the game time in `onLoad` (server side), and make `evaluate` return early while inside the window. Extend `scripts/inworld-circuit.sh`, keeping its harness and existing cases, with the following.
- A MODULO case that mirrors the DIVIDE one: 5 % 0 removes the block.
- A latch circuit (SR latch node) whose S input comes from an emitter, and whose output goes to a face with a reader. Set it with S = 1, then drop the emitter to 0; the reader keeps 1 (memory).
- Restart: make sure ticks are unfrozen, then blockpilot `leave` and `join world aerostone-circuit` (notes). Wait past the grace. Check that the reader still shows 1, the node's `q` is still 1 (`data get`), and the earlier ADD circuit's reader still shows its sum.
- Live editor smoke: put a circuit with a running TIMER node (a `data merge` is fine), hold a wrench (`server give`, `select`, `use` on the block, see notes), wait a second, and take a `screenshot`. The script's existing log grep then catches payload or codec errors; the builder looks at the screenshot once to confirm the values and the bar.
Done when: `sh scripts/inworld-circuit.sh` and `grep -q "join world" scripts/inworld-circuit.sh` and `grep -q onLoad src/main/java/com/aerostone/SignalCircuitBlockEntity.java`
Status: todo

## Step 6: Architecture map
Files: docs/architecture.md
Do: In the Circuit entry, mention the node ids (`id`, `nextId`: memory kept by id and kind), `CircuitLivePayload` (the menu pushes live values to its viewer), and `GateOp.explodes`. Under Known gaps, add the 20-tick load grace and the hazard it leaves open (Decisions: walking near a circuit whose network spans 2+ chunks can still explode a DIVIDE/MODULO fed by a comparator, or clock a flip-flop). Also note there that the circuit is still lost on break, but `write`/`read` are the serialization a later save feature should use. Point the Signal Circuit feature line at this plan as well.
Done when: `grep -q CircuitLivePayload docs/architecture.md` and `grep -q circuit-memory-live-editor docs/architecture.md`
Status: todo
