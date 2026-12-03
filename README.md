<p align="center">
  <img src="logo.png" alt="int16stone logo" width="128">
</p>

<h1 align="center">int16stone</h1>

<p align="center">
  A Minecraft mod for NeoForge 1.21.1 that adds a wireless-style signal network:
  sixteen colour-coded channels carrying 16-bit signed values, with the parts to
  generate, route, compute and read them.
</p>

---

## Overview

int16stone adds a **signal network** to the game. Signals are integers from
`-32768` to `32767` (int16). Devices are thin plates that lie on the floor like
redstone repeaters, with their connectors built in as posts. **Wire coils**
join the posts with hanging wires that carry one of sixteen colour channels (or
all of them), and any device on the network can read the strongest value on
each channel.

Use it for:

- Sending numeric values across a base, including across long distances.
- Driving redstone-like logic with arithmetic, logic, bitwise and timing gates.
- Building small programmable circuits with the Signal Circuit.
- Turning world state (redstone power, inventory contents, a sensor reading)
  into a signal.
- Driving a Create Signal Gearbox from a signal value.

## Requirements

| Dependency | Version | Required |
|---|---|---|
| Minecraft | 1.21.1 | Yes |
| NeoForge | 21.1.268 or newer | Yes |
| Create | 6.0.10 or newer | No; enables the Signal Gearbox |
| Sable | 2.0.6 or newer | No; enables wires on moving sub-levels |
| Simulated (Create Aeronautics) | 1.3.2 or newer | No; enables the Sensor Pedestal |

Without the optional mods, every core feature still works. Only the optional
blocks listed above are left out.

## Installation

Build the jar from source (see [Building](#building)) and place
`build/libs/int16stone-<version>.jar` in your `mods` folder.

## Core concepts

### Signals

- A signal is an `int16` value, or *no signal*.
- Each of the 16 channels is independent. A value on channel *n* does not affect
  channel *m*.
- Where several sources reach the same channel, the **largest value wins**.
- No signal loses to every value.

### Channels and wires

A **Wire Coil** links two wire ends: the posts of plates, or connectors. The
coil's colour sets the channel it carries:

| Coil | Carries |
|---|---|
| 16 colour coils (`<colour>_wire_coil`) | One channel, matching the colour |
| Multi wire coil | All 16 channels |
| Big wire coil | All 16 channels, longer reach |

Wires can be recoloured by crafting them with dye or by right-clicking them
with dye. The Wire Cutter cuts all the wires of a post or connector, or only
the wire you aim at. While you hold it, the wires a click would cut are
highlighted.

Wire limits:

- A standard wire reaches **12 blocks**. A big wire reaches further.
- Wires cannot pass through blocks. A wire may run over a plate or past a
  post: only a block whose shape the wire's line meets is in the way.
- Both ends of a wire must be in loaded chunks.

### Plates and posts

Every gate and signal device is a **plate**: a thin block that lies on a floor
like a repeater. Its **posts** are its connectors. Right-click a post with a
wire coil to start a wire, and a second post or connector to finish it. A
click on a plate takes the nearest post.

- A plate needs a solid floor under it and drops when the floor goes.
- A gate's output post is at the front, away from whoever placed it. Inputs A
  and B are the posts in the left and right back corners, and a single input
  is the post at the back.
- The wrench turns a plate (its wires stay on their posts) and picks it up.

### Connectors

The **Connector** is a post you mount on a block face, for everything that is
not a plate. Its role comes from the block it is attached to:

| Attached to | Role |
|---|---|
| Signal Circuit face | Receiver and source: the face's input and output |
| Signal Gearbox | Receiver: reads the network |
| Sensor Pedestal | Source: emits a sensor reading (optional) |
| Any other block | Relay: joins its wires |

## Blocks and items

### Sources

- **Signal Emitter** (`signal_emitter`): holds a value you set in its GUI
  (default `0`) and emits it on all 16 channels.
- **Redstone Encoder** (`redstone_encoder`): converts the strongest redstone
  power around it (0–15) into a signal.
- **Block Encoder** (`block_encoder`): reads the block in front of it, like a
  comparator. If that block holds items, the encoder reports the contents as
  item units (each item is worth `64 / max stack size`, so a full stack is
  always 64 units). Otherwise it reports the comparator output (0–15).
- **Sensor Pedestal** (`sensor_pedestal`, optional, needs Simulated): reports a
  gimbal, velocity, altitude or optical sensor reading as a full int16 value,
  per face. It is a full block: mount connectors on it.

### Receivers and outputs

- **Reader** (`reader`): shows all 16 channels on its plate, upright for
  whoever placed it. It does not pass signals on.
- **Signal Decoder** (`signal_decoder`): outputs the strongest value across all
  channels as redstone power, clamped to 0–15, and lights up while it does.
- **Signal Gearbox** (`signal_gearbox`, optional, needs Create): turns a Create
  kinetic network at a speed set by the signal. The value is clamped to
  −256…256 RPM, and a negative value reverses direction. It is a full block:
  mount a connector on it.

### Connectors and wires

- **Connector** (`connector`): a post for block faces. Its role is decided by
  the block it sits on (see the table above).
- **Big Wire Connector** (`big_wire_connector`): the only end a big wire can
  join. It is a relay, and it can hold a reel wound with the wire.
- **Wire Coils**: 16 colours, plus multi and big coils.
- **Wire Cutter**: cuts wires, all the wires of a post or connector, or the one you aim at.

### Gates

Signal Gates read their input posts and drive their output post. They come
in 30 operations in four groups:

- **Arithmetic**: add, subtract, multiply, divide, modulo and similar.
- **Logic and bitwise**: and, or, not, implies, bitwise operations and similar.
- **Compare**: equal, less than, greater than and similar.
- **Memory and timing**: flip-flops, a timer, a delay, and a random signal generator.

Gates react within the tick, but their output changes at most once every two
game ticks. Their settings (port channels, and the values the timer, delay and random
generator use for an input with no wire) are edited in a
GUI opened by right-clicking the gate. Overflow behaviour is set in the
config: `overflow` is `SATURATE` (clamp, the default) or `WRAP`.

An **Empty Gate** (`signal_gate`) is the blank plate. You can cut any gate
from it in a stonecutter.

### Signal Circuit

The **Signal Circuit** (`signal_circuit`) is a programmable block with six
faces. Mount a connector on a face to use it: each face is both an input and
an output, and signs on a face are shared by all faces carrying them. Its editor has two tabs:

- **Sides**: a 3D view for assigning signs to faces.
- **Circuit**: a node-and-wire gate editor. Drag gates in from the palette and
  drag from pin to pin to wire them. Wires route themselves around the gates;
  a wire that carries every channel is drawn as a striped ribbon. Hover a
  gate, a pin or a wire to light up its wires, and right-click a wire to cut it.

Live values are shown while the editor is open. Circuits keep their memory
(flip-flops, timers) across edits.

### Circuit Blueprints

- **Circuit Blueprint** (`circuit_blueprint`): stores a circuit design. It can be
  dyed. Right-click an empty blueprint on a circuit to save the design.
  Sneak-right-click a filled blueprint to load it. (Formerly the Punch Card; old
  cards load as blueprints.)
- **Drafting Table** (`drafting_table`): imports and exports blueprints as `.nbt`
  files in `<game directory>/blueprints/`.
- **Punch Card Table** (`punch_card_table`): disabled for now and kept for a later
  use. It has no recipe and does nothing.

Schematicannon support is included. Circuits and connectors print with their
wires as open ends, which link up once both ends are placed. Printing
charges the connector's item and one wire coil per wire.

### Tools

- **Wrench** (`wrench`): right-click a gate, the Reader or the Block Encoder to
  rotate it 90 degrees clockwise; its wires stay on their posts. Sneak-right-click
  an int16stone block to pick it up. The pickup gives back the coils of its wires
  (and any connectors on it), and a Signal Circuit keeps its design when you pick
  it up with the wrench.
- **Portable Signal Reader** (`portable_signal_reader`): hold it and look at a
  hanging wire. The wire is highlighted, and a table of its network's signals
  is shown.

## Crafting, creative and dyeing

- All int16stone items are in the **int16stone** creative tab.
- Wire coils use the tag `int16stone:wire_coils` in recipes.
- Instruments are cut from an **Instrument Casing** (`instrument_casing`) in a stonecutter. The casing is a plain grey instrument whose pin takes a wire but plays nothing.
- Dye recipes for each colour live in `src/main/resources/data/int16stone/recipe/dye/`.
- Each block and item has a recipe in `src/main/resources/data/int16stone/recipe/`.

## Compatibility

- **1.1.0 breaks older worlds.** Gates and signal devices used to be full
  blocks with connectors on their faces. They are plates with built-in posts
  now, so builds from 1.0.x load without their wires and have to be rewired.
- Old `aerostone:*` block and item ids are still aliased to their
  `int16stone:*` replacements.
- The mod runs without the optional mods. Sable adds wires on moving
  sub-levels. Without it, a wire only connects blocks that are not on one.
- JEI and Jade are used only in the development client. The mod has no code
  that depends on them.

## Known limitations

- **Chunk loading is not decided.** Searches keep the chunks they reach loaded
  while a receiver ticks. Long wires depend on this, so changing it needs a
  decision first.
- **Breaking a Signal Circuit with a plain tool loses its design.** Use the
  wrench to keep it, or save it to a Circuit Blueprint first.
- **Gate glitch.** When two inputs of one gate change in the same tick from
  different gates, the first change applies alone and the correct value follows
  one redstone tick later.
- **Circuit startup.** Circuits skip evaluation for 20 ticks after loading.
  That covers the restart burst, but a circuit whose network spans two or more
  chunks can still misfire a divide or modulo, or clock a flip-flop, when you
  walk near it.

## Building

The project uses NeoForge's ModDevGradle plugin. The dev shell in `flake.nix`
provides JDK 21 and the other tools.

```sh
nix develop -c ./gradlew build      # builds build/libs/int16stone-<version>.jar
nix develop -c ./gradlew test       # runs the unit tests
nix develop -c ./gradlew runClient  # starts a dev client with the mod loaded
```

Without Nix, install JDK 21 and run `./gradlew build` directly.

## Development

- [`docs/architecture.md`](docs/architecture.md) is the map of the codebase: where
  each part lives and how to add a block or item.
- Unit tests live in `src/test/java/com/int16stone/`. New non-trivial logic needs
  a test.
- Textures are drawn by `java art/Textures.java`. The models built from boxes
  (plates, connector, reel stand, Punch Card Table), with the plates'
  blockstates, are written by `java art/Models.java`; the Circuit Blueprint item
  by `java art/BlueprintTextures.java`.
  Other editable Blockbench models are in `art/` (`.bbmodel`). The outputs are
  under `src/main/resources/`.

## License

int16stone is free software, licensed under the
[GNU General Public License v3.0 only](LICENSE). See [LICENSE](LICENSE) for the
full text.
