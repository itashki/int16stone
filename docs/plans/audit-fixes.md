# Audit fixes: lag, wire integrity and editor sync
Goal: Fix the problems the 2026-12-01 audit measured (quadratic network search, a server freeze from crafted circuit data, wires broken by copies, frozen circuits, lost or free coils, needless packets, a wrong Portable Reader reading, small GUI flaws) without changing what any block or item does for the player. Every step leaves the tests green and adds a check that would have caught its bug.
Decisions:
- Scope rule: only fixes that keep current behaviour. Anything that needs a gameplay choice, or that cannot be checked here, is listed under "Left alone" and must not be touched by a step.
- Left alone:
  - Chunk loading (the user decides). The per-tick search calls `level.getBlockEntity` on every connector it reaches, and vanilla tickets that chunk for one tick (see `docs/notes.md`). So a network with one ticking receiver keeps the chunks it reaches loaded, and long wires work today because of this. Step 2 keeps exactly these calls, once per node per tick, so nothing changes. Do not replace them with ticket-free access.
  - The Signal Gearbox re-propagating Create's kinetic network on every RPM change, the emitter applying each keystroke with a default of 0 next to dividers that explode on 0, a broken circuit losing its design, and Simulated 1.3.2 failing on a dedicated server in this dev setup.
  - The Reader's draw cost (client only). Skipping hidden sides needs a check on a Sable sub-level, and a distance cut-off would be visible.
- Search (Step 2): one memo per level and game tick instead of one search per receiver and channel. Per channel a connected component has one best value. A receiver must not read its own source, so the memo keeps the best value, its node and the best from any other node. The memo is dropped when a source or a link changes inside the tick (`propagate`, link edits, emitter and encoder changes), not when a receiver's value changes, or a clocked network would rebuild it once per receiver. Ruled out: an event-driven search that skips ticks, because it would change the chunk behaviour above.
- Circuit input (Step 1): `sanitize` cuts both lists to the limits first. The mod never writes more than `MAX_NODES` and `MAX_WIRES`, and today's loop already drops nodes past index 63, so results are the same and only the cost changes (2.2 s for a 40 KB payload today).
- Copies (Step 3): the index keeps every loaded connector per UUID in load order, and the first live one owns the UUID. A later one is a shadow that acts as unlinked. A move (Sable assembly, contraption) creates the new connector while the old one may still exist; the old one goes within the same tick and the new one then becomes first. Only a real copy (`/clone`, structure block, WorldEdit, creative pick with data) is still a shadow a second later, so after 20 ticks it gets a fresh UUID and its links become open wires by offset. Copied pairs then re-link among themselves like a printed schematic, and the original is never touched. Known limit: a copy pasted while the original is unloaded owns the UUID until the original loads; the original then becomes the copy and re-links by offset.
- Coils (Step 4): a wire returns exactly one coil. A cut drops it on the spot whenever the far end is found, as today, and must make the far end's unlink reach the disk even when that chunk is only in memory (`setChanged` skips a chunk that is not fully loaded). When the far end is not found, the lower UUID drops: at the cut if that is the cutting end, otherwise later, when the far end loads and finds its link gone. Ruled out: treating an in-memory far end as absent, which would move the coil of a long big wire to the far end.
- Open wires (Step 4): a `pending` pair links only if a hand-made wire could exist there. The length limit is the snap length, not the placing length, so no wire a schematic can legitimately hold is refused.
- Screens never send on a programmatic fill (Step 5): `EditBox.setValue` always fires the responder, so a fill made before the data slots arrive would send 0 to the server. Fills go through a `loading` flag, as `SignalCircuitScreen.updateBoxes` does.
- Circuit sync (Steps 6 and 7): the client block entity must keep the full design, because Create's Schematic and Quill saves from the client level and creative pick-with-data saves the client copy (see `docs/notes.md`). So the update tag stays full, and only the per-change packet shrinks when just runtime state changed. The editor takes its design from a server payload instead of the client block entity, so a second editor, or a Punch Card load, refreshes an open editor instead of being overwritten by it.
- Tests: pure logic gets JUnit tests. The rest gets an in-world script, because tests here load only pure classes. In-world scripts start the client themselves and need no client running.
- Manual check, not scriptable: after Step 3, assemble a Sable sub-level that carries a wired connector and confirm the wire still works and no coil drops. The audit ran nothing on a sub-level.

## Step 1: Bound circuit input and ignore future timestamps
Files: src/main/java/com/int16stone/Circuit.java, src/test/java/com/int16stone/CircuitTest.java
Do:
- `Circuit.sanitize()` first cuts `nodes` to its first `MAX_NODES` entries and `wires` to its first `MAX_WIRES` entries, then continues as now.
- `Circuit.tick`: a node whose `last` is later than `time` counts as never changed, so it may change in this tick. This unfreezes a circuit copied into a world with an earlier game time (a Create schematic carries the full NBT).
- Tests: `sanitize` on 100,000 unknown-kind nodes and 100,000 wires ends inside `assertTimeoutPreemptively` of 2 s and leaves at most the limits. A design of 70 valid nodes with wires touching nodes 60 to 69 keeps nodes 0 to 63 and only the wires among them. An emitter feeding a NOT, both with `last` far in the future, gives the NOT's output on the first `tick`.
Done when: `nix develop -c ./gradlew test --tests com.int16stone.CircuitTest`
Status: done

## Step 2: One network search per tick
Files: src/main/java/com/int16stone/SignalNetwork.java, src/test/java/com/int16stone/SignalNetworkTest.java, src/main/java/com/int16stone/ConnectorBlockEntity.java, src/main/java/com/int16stone/SignalEmitterBlockEntity.java, src/main/java/com/int16stone/BlockEncoderBlockEntity.java, src/main/java/com/int16stone/client/ReaderHud.java, scripts/inworld-perf.sh
Do:
- Add the pure `SignalNetwork.Cache<T>`, built from the same `wires` and `source` functions as `signals(...)`. It memoises each node's wires, each node's 16 source values and, per channel, each component's result. `int[] signals(T start, boolean excludeStart)` gives per channel the component's best value, or with `excludeStart` the best over every node except `start`. Keep the static `signals`; the tests use it.
- Tests: on seeded random graphs with colour, MULTI and BIG wires and several sources, `signals(n, true)` equals the static `signals` with `n` excluded as a source, for every node, and `signals(n, false)` equals it with nothing excluded. Over all those queries `wires` runs at most once per node and `source` at most 16 times per node.
- `ConnectorBlockEntity`: one cache per `Level` on both sides, valid for one `level.getGameTime()` value and dropped by a new static `invalidate(Level)`. Its functions are today's `wires(level, p)` and `source(level, p, k)`, unchanged. `networkSignals()` uses it with exclusion; a new `wireSignals()` uses it without.
- Call `invalidate` at the start of `propagate`, from `link`, `unlink`, `cut`, `onLoad`, `setRemoved` and `loadAdditional`, and when an emitter's or a block encoder's value changes. Never because a receiver's `signals` changed.
- `ReaderHud` reads `wireSignals()`: it showed "none" whenever the picked end sat on the network's only source.
- Write `scripts/inworld-perf.sh` on the pattern of `scripts/inworld-signal.sh` (world `int16stone-perf`, player at 8 -60 8). It places 256 connectors facing up at y=-59 in a 16x16 snake over x and z 16 to 31, neighbours one block apart: connector 0 on a Signal Emitter with `{signal:5}`, the rest on Readers, each placed complete by `setblock` NBT (`uuid:[I;1,0,0,i]` and MULTI links to both neighbours), so no freeze is needed. It asserts that the last connector's `signals[0]` is 5, runs `perf 5s` and fails unless the `server be int16stone:connector <n>ms/t` value is under 10 (it is 194 before this step), then merges `{signal:9}` into the emitter and asserts the last connector reads 9 within 10 ticks. It ends with the usual clean-log check.
Done when: `nix develop -c ./gradlew test --tests com.int16stone.SignalNetworkTest` and `nix develop -c ./gradlew test` and `sh scripts/inworld-perf.sh`
Status: done

## Step 3: A connector index that survives copies
Files: src/main/java/com/int16stone/ConnectorIndex.java, src/test/java/com/int16stone/ConnectorIndexTest.java, src/main/java/com/int16stone/Int16stone.java, src/main/java/com/int16stone/ConnectorBlockEntity.java, scripts/inworld-copy.sh
Do:
- Add the pure generic `ConnectorIndex<T>`: per UUID a list in insertion order, with `add(UUID, T)`, `remove(UUID, T)`, `find(UUID, Predicate<T> alive)` (the first alive entry or null), `all()` and `shadows(Predicate<T> alive)` (every alive entry that is not the first alive one for its UUID). Tests: a second entry never replaces the first, removing the first promotes the second, removing the second leaves the first, and `shadows` lists only later entries.
- `Int16stone.LOADED_CONNECTORS` holds a `ConnectorIndex<ConnectorBlockEntity>`. `onLoad` adds, `setRemoved` removes, the UUID change in `loadAdditional` re-keys, and `find` and `pick` go through it.
- A connector that is not the first for its UUID is a shadow and acts as unlinked: `serverTick` returns at once, `refresh` does nothing, and `wires(level, pos)` gives it no wires.
- A server-side `LevelTickEvent.Post` listener counts ticks per shadow in a transient field and resets the count when it stops being one. After 20 ticks the shadow becomes a copy: each link with a known `farOffset` becomes a `pending` open wire with that offset and channel; `links`, `farOffset` and `reels` are cleared without touching the far ends and without dropping coils; it takes a fresh random UUID, re-keys and syncs.
- Write `scripts/inworld-copy.sh` (world `int16stone-copy`): an emitter with `{signal:7}` and connector A (`uuid:[I;50,0,0,1]`) at 4 -59 40, a Reader and connector B (`[I;50,0,0,2]`) at 7 -59 40, one red link. Then:
  - `clone 4 -60 40 4 -59 40 4 -60 70`, wait 60 ticks: B's `signals[14]` is still 7, A and B each still have one link, no item entity exists, and the clone has another UUID and no links.
  - Remove the clone: B still reads 7.
  - `clone 4 -60 40 7 -59 40 4 -60 80`, wait 80 ticks: the copied Reader connector at 7 -59 80 has one link and reads 7 on channel 14 through its own copied wire, the originals are unchanged and no item entity exists.
Done when: `nix develop -c ./gradlew test --tests com.int16stone.ConnectorIndexTest` and `nix develop -c ./gradlew test` and `sh scripts/inworld-copy.sh`
Status: done

## Step 4: Coil accounting and open-wire checks
Files: src/main/java/com/int16stone/ConnectorBlockEntity.java, scripts/inworld-wires.sh
Do:
- `cut` keeps its drop rule. When the far end is found, also mark that end's chunk unsaved after the unlink (`level.getChunkAt(pos).setUnsaved(true)`), so the unlink is saved even if the chunk is only in memory.
- `serverTick`, where a link is dropped because the far end no longer has it: also drop that wire's coil here when this connector's UUID is the lower one. This is the coil the far end could not drop when it cut while this end was absent.
- `resolvePending` links a matching pair only if the two are not linked yet, a BIG channel has a big connector at both ends, and the distance (measured as `serverTick` measures it) is within the snap length of that channel. A matching pair that fails is discarded at both ends with no coil.
- `wireCoils()` also charges one coil for each `pending` entry whose offset is greater than zero, the rule links already follow.
- Extend `scripts/inworld-wires.sh`, keeping its checks, with:
  - Matching `pending` entries 30 blocks apart on channel 0: after 20 ticks neither end has links or pending, and no item entity exists.
  - Matching `pending` on channel 17 between two plain connectors 5 blocks apart: no link. The same between two Big Wire Connectors: linked.
  - Found far end: two Big Wire Connectors 390 blocks apart with a BIG link, both chunks force-loaded, the near one with the higher UUID. Cut the near one with a Wire Cutter: exactly one `int16stone:big_wire_coil` item entity, at the near end, and the far end's links are empty.
  - Absent far end: the same pair again. Remove the far forceload, `leave`, `join world`, cut the near one: no item entity. Force-load the near chunk, `tp` beside the far one and wait 60 ticks: its links are empty and exactly one big coil item entity exists.
Done when: `nix develop -c ./gradlew test` and `sh scripts/inworld-wires.sh`
Status: done

## Step 5: Stop needless syncs
Files: src/main/java/com/int16stone/client/SignalGateScreen.java, src/main/java/com/int16stone/ConnectorBlockEntity.java, scripts/inworld-perf.sh
Do:
- `SignalGateScreen`: the per-tick fill of the timer boxes must never reach the responder (see Decisions). Only typed input sends. This ends the 80 button clicks a second while the GUI is open.
- `ConnectorBlockEntity.refresh`: when the signals change, sync to clients only if the base block is a Reader (`ReaderRenderer` is the only client reader of receiver signals); otherwise call `setChanged()` alone. The neighbour notify stays as it is.
- Extend `scripts/inworld-perf.sh`:
  - A timer gate opened with the wrench and left open for 3 s: `perf 3s` reports no `container_button_click` line, and the gate still has `length:10` and `period:20`.
  - A timer with `{length:2,period:4}` wired to a receiver on a Signal Decoder: over 20 samples the receiver's server-side `signals[0]` is seen as both 0 and 1 (sampled as `scripts/inworld-gates.sh` samples its timer), and `perf 3s` reports no `change int16stone:connector` line.
Done when: `nix develop -c ./gradlew test` and `sh scripts/inworld-perf.sh`
Status: done

## Step 6: Small circuit packets when only runtime state changed
Files: src/main/java/com/int16stone/Circuit.java, src/test/java/com/int16stone/CircuitTest.java, src/main/java/com/int16stone/SignalCircuitBlockEntity.java, src/main/java/com/int16stone/create/CreateIntegration.java
Do:
- `Circuit` (pure) can export and apply its runtime state alone: per node id the `output`, `last`, `q` and `prev`, plus the terminal outputs. Applying it touches no node, wire, sign or id, and skips ids the circuit does not have.
- Tests: after ticking a copy of a design, applying the copy's runtime to the original makes `outputs()` and every node's runtime fields equal while nodes and wires are unchanged; an unknown id is ignored.
- `SignalCircuitBlockEntity.getUpdatePacket()` sends the full tag when the design or the signs changed since the last packet (`applyDesign`, a load, the Create face remap) and otherwise a small tag holding a marker and the runtime state. `getUpdateTag()` stays the full tag. `loadAdditional` on a marked tag applies only the runtime state to the circuit it has.
- A full sync is about 40 KB for a full design; the small one must not carry kinds, positions, settings or wires.
Done when: `nix develop -c ./gradlew test --tests com.int16stone.CircuitTest` and `nix develop -c ./gradlew test` and `sh scripts/inworld-circuit.sh`
Status: todo

## Step 7: The circuit editor reads its design from the server
Files: src/main/java/com/int16stone/CircuitDesignPayload.java, src/main/java/com/int16stone/Int16stone.java, src/main/java/com/int16stone/SignalCircuitMenu.java, src/main/java/com/int16stone/SignalCircuitBlockEntity.java, src/main/java/com/int16stone/CircuitEditPayload.java, src/main/java/com/int16stone/client/SignalCircuitScreen.java, scripts/inworld-circuit.sh
Do:
- `SignalCircuitBlockEntity` gets a transient `designRevision()` that rises whenever the design or the signs change (the same moments as Step 6's full packet).
- Add the clientbound `CircuitDesignPayload(int containerId, CompoundTag design)` on the pattern of `CircuitLivePayload`. Its handler stores the tag on the open `SignalCircuitMenu`.
- The server side of `SignalCircuitMenu.broadcastChanges` sends it whenever the block entity's revision differs from the one this menu last sent: on the first tick after opening, and after another player's edit or a Punch Card load. `CircuitEditPayload.handle` marks the sender's menu as up to date after `applyDesign`, so the author gets no echo.
- `SignalCircuitScreen` takes its design only from that payload. Until the first one arrives it sends nothing and ignores edits. When one arrives it replaces the local design, drops a drag or wire in progress and keeps the selection only if a node with that id still exists.
- Extend the live editor part of `scripts/inworld-circuit.sh`: with the timer circuit's editor open, switch to the Circuit tab, drag the first palette icon into the field (take the positions from `screen`), then assert the block has both `nodes[{kind:TIMER}]` and `nodes[{kind:ADD}]`. That proves the editor started from the server's design.
Done when: `nix develop -c ./gradlew test` and `sh scripts/inworld-circuit.sh`
Status: todo

## Step 8: Small GUI and data fixes
Files: src/main/java/com/int16stone/client/SignalCircuitScreen.java, src/main/java/com/int16stone/client/PunchCardTableScreen.java, src/main/java/com/int16stone/PunchCardItem.java, src/main/resources/assets/int16stone/lang/en_us.json, src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json
Do:
- `SignalCircuitScreen`: override `renderLabels` to draw the title in white and no inventory label. The default draws both in dark grey on the dark panel, and the inventory label shows above the panel at low GUI scales.
- `PunchCardTableScreen`: wrap the empty-list text inside the 152 px list.
- `PunchCardItem`: a filled card used on a circuit without sneaking shows the action-bar message `message.int16stone.punch_card.sneak` ("Sneak to load the card") on the server and still returns PASS.
- Pickaxe tag: every int16stone block, with `signal_gearbox` and `sensor_pedestal` as `{"id": ..., "required": false}` because they exist only with Create or Simulated. Drops by hand stay as they are.
Done when: `nix develop -c ./gradlew test` and `python3 -I -c 'import json,sys; [json.load(open(f)) for f in sys.argv[1:]]' src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json src/main/resources/assets/int16stone/lang/en_us.json` and `grep -q punch_card.sneak src/main/resources/assets/int16stone/lang/en_us.json` and `grep -q renderLabels src/main/java/com/int16stone/client/SignalCircuitScreen.java`
Status: todo

## Step 9: Repair two stale checks and update the map
Files: scripts/inworld-gates.sh, scripts/inworld-schemes.sh, docs/architecture.md
Do:
- `inworld-gates.sh`: the DIVIDE 5 / 0 row expects output NONE, but the gate explodes. Expect `execute if block 10 -60 20 air` instead.
- `inworld-schemes.sh`: the wire from connector 231 (21 -60 10) to 401 (40 -60 4) is 19.9 blocks long and snaps at 15. Add a relay connector on stone at 31 -59 7 (id 999) and link 231 to 999 to 401.
- `docs/architecture.md`: add `ConnectorIndex`, `SignalNetwork.Cache`, `CircuitDesignPayload` and the two new scripts; state the coil rule and the copy rule; in Known gaps remove what this plan fixed and add that a network with a ticking receiver keeps the chunks it reaches loaded, with the decision open.
Done when: `sh scripts/inworld-gates.sh` and `sh scripts/inworld-schemes.sh`
Status: todo
