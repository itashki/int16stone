# int16stone

**Redstone, but with numbers.** int16stone adds a signal network that carries 16-bit signed integers (`-32768` to `32767`) over hanging wires, on sixteen colour-coded channels, with the gates to compute on them.

Everything is built the way redstone is: gates and devices are thin plates that lie on the floor, like repeaters and comparators, with their connectors built in. Join them with wire coils.

[IMAGE: 02_adder.png — Two Signal Emitters feed an Adder; a Reader shows the sum]

## What you can do with it

- Send exact numbers across your base instead of 0–15 redstone levels.
- Add, compare, shift and store values with **30 gates**: arithmetic, logic, bitwise, comparison, flip-flops, a timer, a delay and a random generator.
- Run sixteen independent signals through one cable.
- Turn redstone power, the contents of a chest or a comparator reading into a number, and a number back into redstone.
- Pack a whole gate network into one programmable block, the **Signal Circuit**, and copy its design with punch cards.
- With Create installed, drive a shaft at an exact RPM from a signal.

## Signals, channels and wires

A signal is a whole number from `-32768` to `32767`, or *no signal*. There are sixteen channels, one per dye colour. Where several sources meet on a channel, **the largest value wins**.

A **Wire Coil** links two posts. Its colour picks the channel the wire carries:

| Coil | Carries | Reach |
|---|---|---|
| 16 coloured coils | the channel of its colour | 12 blocks |
| Multi Wire Coil | all 16 channels | 12 blocks |
| Big Wire Coil | all 16 channels, between Big Wire Connectors | 400 blocks |

Wires hang between their ends, and multi and big wires are drawn as twisted bundles. Dye a wire by clicking it with a dye. Cut it with the Wire Cutter.

[IMAGE: 03_channels.png — Red and blue wires meet in a relay; a multi wire carries both channels on to a Reader]

## The plates

Every gate and device is a plate with **posts**. Right-click a post with a wire coil, then a second post, and the wire is in. A gate's output post is at the front, its inputs A and B are in the back corners.

- **Signal Emitter**: holds a number you type into its GUI and sends it on every channel.
- **Reader**: shows all sixteen channels on its plate.
- **Signal Decoder**: turns the strongest signal into redstone power (0–15) and lights up while it does.
- **Redstone Encoder**: turns the redstone power around it into a signal.
- **Block Encoder**: reads the block in front of it like a comparator. For inventories it counts items, with a full stack always worth 64.
- **Gates**: cut any of the 30 from an Empty Gate in a stonecutter. Right-click a gate to choose the channel of each port.

[IMAGE: 12_all_gates.png — Some of the 30 gates]

[IMAGE: 06_redstone.png — A lever drives a Redstone Encoder; a Signal Decoder lights the lamp]

## Gates

- **Arithmetic**: add, subtract, multiply, divide, modulo. Results saturate at the int16 limits, or wrap if you set `overflow = WRAP` in the config. Dividing by a zero signal makes the gate explode.
- **Logic**: AND, OR, XOR, NOT, NOR, NAND, implies. Zero is false, everything else is true.
- **Comparison**: equal, not equal, greater, less, and the "or equal" pair.
- **Bitwise**: AND, OR, XOR, NOT, shift left, shift right.
- **Memory and timing**: SR latch, D flip-flop, T flip-flop, a timer with settable length, period and signal strength, a delay, and a random signal generator with a settable range. Each of these settings is also an input, so a signal can drive it.

Gates react within the tick, and change their output at most once every two game ticks.

[IMAGE: 16_timer_gui.png — The Timer's settings]

## Signal Circuit and punch cards

The **Signal Circuit** is a programmable block. Mount Connectors on its faces, then open it to name the faces and wire up gates in its editor, with live values while you work.

A **Punch Card** saves a circuit's design and loads it into another circuit. The **Punch Card Table** exports cards to files and imports them, so designs can be shared.

[IMAGE: 15_circuit_editor.png — The circuit editor: two inputs, an adder, one output]

[IMAGE: 09_circuit.png — A Signal Circuit with connectors on its faces, and the Punch Card Table]

## Tools

- **Wrench**: turns a plate (its wires stay on) and picks blocks up together with their wire coils. A Signal Circuit picked up with the wrench keeps its design.
- **Wire Cutter**: cuts every wire of a post, or the single wire you aim at.
- **Portable Signal Reader**: hold it and look at a wire to see every channel on it.
- **Connector** and **Big Wire Connector**: posts for block faces, used as relays, on the Signal Circuit, and for long big-wire runs.

[IMAGE: 19_portable_reader.png — The Portable Signal Reader shows what a wire carries]

## Works with

All optional. Without them, only the block they add is missing.

- **Create**: the **Signal Gearbox** turns its output shaft at the signal's value in RPM, from -256 to 256.
- **Sable**: wires keep working, and keep drawing, between moving sub-levels and the world.
- **Create Aeronautics (Simulated)**: the **Sensor Pedestal** reports a gimbal, velocity, altitude or optical sensor as a full-range signal.

[IMAGE: 11_gearbox.png — A Signal Gearbox driven at 64 RPM]

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.268 or newer

## Updating from 1.0.x

Version 1.1.0 changed gates and devices from full blocks with separate connectors into plates with built-in posts. Builds from 1.0.x load without their wires and need rewiring.

## Source and issues

int16stone is free software under the GNU GPL v3.0. Source code, a showcase world and the issue tracker are on [GitHub](https://github.com/itashki/int16stone).
