#!/usr/bin/env python3
"""Writes the datapack that builds the showcase world: one station per mod mechanic, each with signs.

With a dev client running (nix develop -c ./gradlew runClient):
  B=run/blockpilot/blockpilot
  $B "create world int16stone-showcase flat rule:doDaylightCycle=false rule:doWeatherCycle=false rule:doMobSpawning=false"
  python3 scripts/showcase-world.py
  $B "server reload; server forceload add -16 -48 159 15; wait 40t; server function showcase:build; server forceload remove all"

The walkway runs east along z=0..1; stations are north of it, signs face south. Station k starts at x = 8k.
"""
import json
import pathlib
import textwrap

ROOT = pathlib.Path(__file__).resolve().parent.parent
PACK = ROOT / "run/saves/int16stone-showcase/datapacks/showcase"
Y = -60  # first block above the flat world's grass
RED, BLUE, MULTI, BIG = 14, 11, 16, 17

blocks, signs_out = [], []
ends = {}    # key -> {"id": n, "links": [...]}: one wire end, a connector or a plate's post
conns = {}   # (x, y, z) -> {"facing", "big", "end"}
plates = {}  # (x, y, z) -> {"spec", "extra", "posts": [end keys in post order]}


def block(x, y, z, spec):
    blocks.append(f"setblock {x} {y} {z} {spec}")


def end(key):
    ends[key] = {"id": len(ends) + 1, "links": []}
    return key


def conn(x, y, z, facing="up", big=False):
    """A connector mounted on the block behind it; returns its wire end."""
    conns[(x, y, z)] = {"facing": facing, "big": big, "end": end(("conn", x, y, z))}
    return conns[(x, y, z)]["end"]


def plate(x, z, spec, posts, extra=""):
    """A plate (gate or signal device) on the floor; returns the wire ends of its posts, in post order."""
    keys = [end(("post", x, z, i)) for i in range(posts)]
    plates[(x, Y, z)] = {"spec": spec, "extra": extra, "posts": keys}
    return keys


def wire(a, b, channel=RED):
    """A wire between two ends; a big wire's reel sits on a."""
    reel = ",reel:1b" if channel == BIG else ""
    ia, ib = ends[a]["id"], ends[b]["id"]
    ends[a]["links"].append(f"{{uuid:[I;{ib},0,0,{ib}],channel:{channel}{reel}}}")
    ends[b]["links"].append(f"{{uuid:[I;{ia},0,0,{ia}],channel:{channel}}}")


def nbt(key):
    return f"uuid:[I;{ends[key]['id']},0,0,{ends[key]['id']}],links:[{','.join(ends[key]['links'])}]"


def sign(x, z, lines, y=Y):
    """A standing sign facing south. The first line is the bold title when it starts with '*'."""
    assert len(lines) <= 4, lines
    msgs = []
    for line in lines + [""] * (4 - len(lines)):
        bold = line.startswith("*")
        line = line.lstrip("*")
        assert len(line) <= (13 if bold else 15), line
        j = json.dumps({"text": line, "bold": True} if bold else {"text": line})
        msgs.append("'" + j.replace("\\", "\\\\").replace("'", "\\'") + "'")
    signs_out.append(f"setblock {x} {y} {z} oak_sign[rotation=0]{{is_waxed:1b,front_text:{{messages:[{','.join(msgs)}]}}}}")


def signs(x0, *texts):
    for i, t in enumerate(texts):
        sign(x0 + i, -2, t)


def fill(x, z, stacks):
    """A chest holding the (item, count) stacks. Item NBT in setblock did not stick here, so the slots are set one by one."""
    block(x, Y, z, "chest[facing=south]")
    for i, (item, count) in enumerate(stacks):
        blocks.append(f"item replace block {x} {Y} {z} container.{i} with {item} {count}")


def emitter(x, z, value):
    return plate(x, z, "int16stone:signal_emitter", 1, f"signal:{value}")[0]


def reader(x, z):
    """A Reader whose table reads upright from the walkway to its south; returns its post."""
    return plate(x, z, "int16stone:reader[facing=north]", 1)[0]


def gate(x0, op):
    """A gate at x0+3 with its output east. Returns the posts A (north-west corner), B (south-west corner) and the output."""
    return plate(x0 + 3, -6, f"int16stone:signal_{op}[facing=east]", 3)


def lamp(x, z, source):
    """A Signal Decoder at x,z wired to source, with a redstone lamp south of it."""
    block(x, Y, z + 1, "redstone_lamp")
    wire(source, plate(x, z, "int16stone:signal_decoder", 1)[0])


# --- 0: welcome and the tool chest
kit = ["int16stone:wrench", "int16stone:wire_cutter", "int16stone:portable_signal_reader", "int16stone:circuit_blueprint",
       "int16stone:connector", "int16stone:big_wire_connector", "int16stone:red_wire_coil", "int16stone:blue_wire_coil",
       "int16stone:multi_wire_coil", "int16stone:big_wire_coil", "int16stone:signal_emitter", "int16stone:reader",
       "int16stone:signal_gate", "minecraft:stonecutter", "minecraft:red_dye", "minecraft:lime_dye"]
single = {"int16stone:wrench", "int16stone:wire_cutter", "int16stone:portable_signal_reader"}
fill(3, -4, [(k, 1 if k in single else 16) for k in kit])
signs(0,
      ["*int16stone", "Signals are", "int16 numbers", "on 16 channels"],
      ["Walk east.", "Each stop shows", "one mechanic.", "Tools: chest >"],
      ["*Wire Coil", "Click two posts", "or connectors.", "Max 12 blocks"],
      ["*Wire Cutter", "Cuts a wire, or", "every wire of", "a post"],
      ["*Wrench", "Click: rotate.", "Sneak-click:", "pick block up"],
      ["*Portable", "Signal Reader:", "hold and look", "at a wire"],
      ["*Dyes", "Click a wire", "with a dye to", "set its channel"])

# --- 1: emitter and reader
x = 8
wire(emitter(x + 1, -6, -1234), reader(x + 5, -6))
signs(x,
      ["*Emitter", "Sends its value", "on all 16", "channels"],
      ["Right-click it", "to set a value", "from -32768", "to 32767"],
      ["*Posts", "A plate's posts", "are its built-", "in connectors"],
      ["*Reader", "Shows all 16", "channels on", "its plate"],
      ["The red wire", "carries the red", "channel: the", "reader: -1234"])

# --- 2: channels
x = 16
block(x + 2, Y, -6, "stone")
relay = conn(x + 2, Y + 1, -6)
wire(emitter(x, -9, 100), relay, RED)
wire(emitter(x + 2, -9, 250), relay, RED)
wire(emitter(x + 4, -9, 7), relay, BLUE)
wire(relay, reader(x + 5, -6), MULTI)
signs(x,
      ["*Channels", "A wire carries", "the channel of", "its colour"],
      ["Two emitters", "share red:", "the biggest", "wins (250)"],
      ["Blue carries 7", "next to it,", "without mixing", "with red"],
      ["*Multi wire", "The twisted", "bundle carries", "all 16 channels"],
      ["*Connector", "On a plain", "block: a relay,", "joins its wires"])

# --- 3: big wire
x = 24
block(x + 1, Y, -6, "stone")
block(x + 1, Y, -30, "stone")
a, b = conn(x + 1, Y + 1, -6, big=True), conn(x + 1, Y + 1, -30, big=True)
wire(emitter(x + 3, -6, 4242), a)
wire(a, b, BIG)
wire(b, reader(x + 3, -30))
signs(x,
      ["*Big wire", "Joins two Big", "Wire Connectors", "max 400 blocks"],
      ["It carries all", "16 channels and", "runs straight,", "with no sag"],
      ["The end where", "the wire began", "holds the reel.", "Follow it north"],
      ["Plain wires", "join it too:", "4242 arrives at", "the far reader"])
sign(x + 2, -28, ["*Far end", "4242 came down", "the big wire", "from 24 blocks"])

# --- 4: redstone in and out
x = 32
block(x, Y, -6, "lever[face=floor,facing=north,powered=true]")
enc = plate(x + 1, -6, "int16stone:redstone_encoder", 1)[0]
wire(enc, reader(x + 3, -8))
lamp(x + 5, -6, enc)
signs(x,
      ["*Redstone", "*Encoder", "Redstone power", "becomes 0..15"],
      ["Flip the lever:", "the reader", "shows 15 or 0", ""],
      ["*Decoder", "Biggest channel", "to redstone", "power 0..15"],
      ["The lamp is lit", "by the decoder", "behind it", ""])

# --- 5: block encoder
x = 40
fill(x, -5, [("minecraft:stone", 32), ("minecraft:ender_pearl", 16)])
wire(plate(x + 1, -5, "int16stone:block_encoder[facing=west]", 1)[0], reader(x + 4, -5))
block(x, Y, -8, "composter[level=5]")
wire(plate(x + 1, -8, "int16stone:block_encoder[facing=west]", 1)[0], reader(x + 4, -8))
signs(x,
      ["*Block Encoder", "Reads the block", "it faces, like", "a comparator"],
      ["Inventory: item", "units. A full", "stack is always", "64 units"],
      ["Chest: 32 stone", "+ 16 pearls", "= 32 + 64", "= 96"],
      ["Other blocks:", "comparator", "output. The", "composter is 5"])

# --- 6: arithmetic gate
x = 48
ga, gb, out = gate(x, "add")
wire(emitter(x, -9, 30000), ga)
wire(emitter(x, -3, 30000), gb)
wire(out, reader(x + 6, -6))
signs(x,
      ["*Gates", "Inputs A and B:", "the back posts.", "Output: front"],
      ["*Adder", "30000 + 30000", "stops at 32767", "(saturates)"],
      ["Config option", "overflow=WRAP", "wraps around", "instead"],
      ["Right-click a", "gate: pick a", "channel for", "each port"],
      ["Change the", "emitters and", "watch the", "reader"])

# --- 7: compare gate
x = 56
ga, gb, out = gate(x, "greater")
wire(emitter(x, -9, 7), ga)
wire(emitter(x, -3, 5), gb)
wire(out, reader(x + 6, -6))
signs(x,
      ["*Compare", "Greater gate:", "1 if A is above", "B, else 0"],
      ["Here 7 > 5,", "so the reader", "shows 1", ""],
      ["Logic gates", "treat 0 as", "false, the rest", "as true"])

# --- 8: SR latch with buttons: a button on a stone powers the Redstone Encoder beside it
x = 64
ga, gb, out = gate(x, "sr_latch")
for z, port in ((-9, ga), (-3, gb)):
    block(x, Y, z, "stone")
    block(x, Y + 1, z, "stone_button[face=floor,facing=north]")
    wire(plate(x + 1, z, "int16stone:redstone_encoder", 1)[0], port)
lamp(x + 6, -6, out)
sign(x - 1, -9, ["*Set (S)", "Press the", "button", ""])
sign(x - 1, -3, ["*Reset (R)", "Press the", "button", ""])
signs(x + 2,
      ["*SR Latch", "Memory: S turns", "it on, R turns", "it off"],
      ["The lamp stays", "lit after the", "button pops", "back out"],
      ["Also: D and T", "flip-flops,", "clocked by a", "rising edge"])

# --- 9: timer
x = 72
out = plate(x + 1, -6, "int16stone:signal_timer[facing=east]", 3)[2]
lamp(x + 4, -6, out)
wire(out, reader(x + 6, -8))
signs(x,
      ["*Timer", "Pulses 1 for", "Length ticks", "every Period"],
      ["Defaults: 10", "of every 20", "ticks. Set them", "by right-click"],
      ["Or wire Length", "(left) and", "Period (right)", "as inputs"],
      ["A gate changes", "its output once", "per 2 ticks", "at most"])

# --- 10: signal circuit: a full block, so its faces take connectors
x = 80
block(x + 3, Y, -6, "int16stone:signal_circuit{nodes:[{kind:ADD,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},"
                    "{from:-4,to:0,port:1,channel:-1},{from:0,to:-6,port:0,channel:3}]}")
wire(emitter(x, -9, 12), conn(x + 3, Y, -7, "north"))
wire(emitter(x, -3, 30), conn(x + 3, Y, -5, "south"))
wire(conn(x + 4, Y, -6, "east"), reader(x + 6, -6), MULTI)
block(x + 6, Y, -9, "int16stone:drafting_table[facing=south]")
signs(x,
      ["*Circuit", "A whole gate", "network in one", "block"],
      ["Its 6 faces", "take connectors", "(named in the", "Sides tab)"],
      ["The Circuit tab", "wires gates.", "Here 12 + 30", "= 42 goes east"],
      ["*Blueprint", "Click a circuit", "to save it,", "sneak to load"],
      ["*Drafting Table", "Exports and", "imports blue-", "prints as files"],
      ["Only the wrench", "(sneak-click)", "picks a circuit", "up with design"],
      ["Divide by a", "zero signal", "and the gate", "explodes!"])

# --- 11: signal gearbox (Create): a full block with a connector on its side
x = 88
block(x, Y, -6, "create:creative_motor[facing=east]")
block(x + 1, Y, -6, "create:shaft[axis=x]")
block(x + 2, Y, -6, "int16stone:signal_gearbox[facing=east]")
for i in (3, 4, 5):
    block(x + i, Y, -6, "create:shaft[axis=x]")
wire(emitter(x + 2, -9, 64), conn(x + 2, Y, -7, "north"))
signs(x,
      ["*Gearbox", "(needs Create)", "The signal sets", "the output RPM"],
      ["Range -256..256", "A negative", "signal turns it", "backwards"],
      ["The emitter", "behind it says", "64: try -64", "or 256"])

# --- 12: sensor pedestal (Create Aeronautics): a full block with a connector on its side
x = 96
block(x, Y, -6, "int16stone:sensor_pedestal")
block(x, Y + 1, -6, "simulated:optical_sensor[facing=east]")
block(x + 4, Y + 1, -6, "stone")
block(x + 4, Y, -6, "stone")
wire(conn(x, Y, -5, "south"), reader(x + 2, -4))
signs(x,
      ["*Pedestal", "(Aeronautics)", "Reads the", "sensor on top"],
      ["Gimbal, speed,", "altitude or", "optical, at", "full int16"],
      ["Here: optical", "sensor facing", "the stone.", "Move the stone"],
      ["A gimbal gives", "a different", "angle on each", "side face"])

# --- 13: gate gallery
x = 104
lang = json.load(open(ROOT / "src/main/resources/assets/int16stone/lang/en_us.json"))
ops = ("add subtract multiply divide modulo and or xor not nor nand implies equal not_equal greater greater_equal less less_equal "
       "bit_and bit_or bit_xor bit_not shift_left shift_right sr_latch d_flip_flop t_flip_flop timer random").split()
short = {"random": "Random", "timer": "Timer", "divide": "Divider", "modulo": "Modulo"}
note = {"divide": "A / B. Explodes on a zero signal", "modulo": "Remainder of A / B. Explodes on a zero",
        "timer": "1 for Length of every Period ticks", "random": "A new random value every redstone tick",
        "d_flip_flop": "Stores D on the rising edge of Clock", "t_flip_flop": "Toggles on the rising edge of T",
        "shift_left": "A shifted left by B bits", "shift_right": "A shifted right by B bits",
        "greater_equal": "1 if A is at least B, else 0"}
for i, op in enumerate(ops):
    name = short.get(op) or lang[f"block.int16stone.signal_{op}"].removeprefix("Signal ").removesuffix(" Gate")
    desc = note.get(op) or lang[f"block.int16stone.signal_{op}.desc"].replace(", output at the front", "").replace("Left (A)", "A").replace(
        "left (A)", "A").replace("right (B)", "B").replace("the back input (A)", "the back input")
    body = textwrap.wrap(desc, 15)
    assert len(name) <= 13 and len(body) <= 3, (op, name, body)
    block(x + 3 + i, Y, -4, f"int16stone:signal_{op}[facing=south]")  # unwired: setblock gives it fresh posts
    sign(x + 3 + i, -5, ["*" + name] + body, y=Y + 1)
block(x + 3 + len(ops), Y, -4, "int16stone:signal_gate")
sign(x + 3 + len(ops), -5, ["*Empty Gate", "Cut it into any", "gate in a", "stonecutter"], y=Y + 1)
blocks.append(f"fill {x + 3} {Y} -5 {x + 3 + len(ops)} {Y} -5 smooth_stone")  # the signs stand on it, above the gates
signs(x,
      ["*All gates", "29 gates: math,", "logic, bits,", "compare, memory"],
      ["Outputs face", "you here. Each", "sign names the", "gate in front"])

END = x + 3 + len(ops) + 2
out = ["gamemode creative @a", "time set 6000", "weather clear",
       f"fill -3 {Y - 1} -11 {END} {Y - 1} -1 smooth_stone", f"fill -3 {Y - 1} 0 {END} {Y - 1} 1 polished_andesite",
       f"fill 23 {Y - 1} -32 29 {Y - 1} -12 smooth_stone"]
out += blocks
for (cx, cy, cz), c in conns.items():
    kind = "big_wire_connector" if c["big"] else "connector"
    out.append(f"setblock {cx} {cy} {cz} int16stone:{kind}[facing={c['facing']}]{{{nbt(c['end'])}}}")
for (px, py, pz), pl in plates.items():
    extra = pl["extra"] + "," if pl["extra"] else ""
    ports = ",".join("{" + nbt(k) + "}" for k in pl["posts"])
    out.append(f"setblock {px} {py} {pz} {pl['spec']}{{{extra}ports:[{ports}]}}")
out += signs_out
out += [f"setworldspawn 1 {Y} 0", f"tp @a 1 {Y} 0.5 180 0"]

(PACK / "data/showcase/function").mkdir(parents=True, exist_ok=True)
(PACK / "pack.mcmeta").write_text('{"pack":{"pack_format":48,"description":"int16stone showcase build"}}\n')
(PACK / "data/showcase/function/build.mcfunction").write_text("\n".join(out) + "\n")
print(f"{len(out)} commands, {len(conns)} connectors, {len(plates)} plates, x up to {END}")
