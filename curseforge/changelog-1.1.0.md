## int16stone 1.1.0

**Breaking release.** Gates and signal devices are no longer full blocks with connectors on their faces, so builds from 1.0.x load without their wires and have to be rewired.

### Plates with built-in connectors
- Every gate (all 29, including the Timer and the Random Signal Generator), the Signal Emitter, Reader, Signal Decoder, Redstone Encoder and Block Encoder are now thin plates that lie on the floor like redstone repeaters.
- Their connectors are built in as posts. Click a post with a wire coil to wire it; no separate Connector is needed for these blocks any more.
- A gate's output post is at the front. Inputs A and B are the posts in the back corners, and a single input is the post at the back.
- The Reader shows its 16 channels on the plate. The Signal Decoder lights up while it gives out redstone power.
- The Wrench turns a plate without cutting its wires and picks it up together with its coils. The Wire Cutter cuts the wires of the post you click.
- Connectors are still used on the Signal Circuit, the Signal Gearbox and the Sensor Pedestal, and as relays on any other block.

### Wires
- Wires look like wires: shaded cables in muted colours, lit by the place they hang in.
- Multi and big wires are drawn as twisted bundles of coloured strands.
- A wire is only blocked by a block it really passes through, so it can run over plates and past posts.

### Looks
- New textures for every block, the wire coils, the Wire Cutter and the Portable Signal Reader.
- New Connector model. Its item now shows properly in the hand and in item frames.
- The Punch Card Table is a real desk with a keypunch on it, and it faces whoever places it.

### Removed
- The full-block versions of the gates and signal devices. Their ids, names and recipes now belong to the plates: gates are still cut from the Empty Gate in a stonecutter.
