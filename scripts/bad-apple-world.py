#!/usr/bin/env python3
"""Writes the datapack that builds the Bad Apple screen: a wall of Signal Lamps fed by Punch Tapes.

The screen is made of 16x16 chunks. Each chunk has one Punch Card Reader with a Punch Tape: a tape step is 16
signals, one per channel, and channel r holds row r of the chunk, bit c being column c (1 = white). Each row has a
Signal Bit Splitter that reads its row's channel and puts bit c on channel c (255 when set), and the row's lamps read
red, green and blue from their column's channel. A step lasts one redstone tick, so the video plays at 10 fps.

Wiring: every wire carries the one channel it needs (a wire of colour c carries channel c). The reader sends row r to
its splitter on a colour-r wire; each lamp has its own colour-c wire from its row's splitter (lamps are never chained),
and short colour-c wires join its red, green and blue pins. Only the long Start/Pause trunk from the panel to the
screen's readers and the one to the band's reader are big wires, since a plain wire reaches at most 12 blocks.

A control panel on the viewing platform drives every reader: Start (resume), Pause and Restart (from the first frame).

With a dev client running (nix develop -c ./gradlew runClient):
  B=run/blockpilot/blockpilot
  $B "create world int16stone-bad-apple flat rule:doDaylightCycle=false rule:doWeatherCycle=false rule:doMobSpawning=false"
  python3 scripts/bad-apple-world.py <video file>
  $B "server reload; server function badapple:prepare; wait 3s; server function badapple:build"
Build into a new world each time: setblock leaves a block that is already there unchanged.

Options: --tiles WxH (default 4x3), --calib (each chunk shows an F and its index instead of the video),
--world <save name> (default int16stone-bad-apple), --music <tape file> (a row of instrument blocks between the
platform and the screen, mouths toward the player, plays the tape along with the video; make the tape with
scripts/MidiToTape.java, whose header comments say which instrument each channel is for), --music-offset <seconds>
(default 1.5: how much later than the video the music starts; one more step makes up for the splitters' lag).

The script checks every wire: plain ones under 12 blocks, at most one between two ends (an end keeps one wire per far
end), and none passing through a block (sag included); it stops with an error otherwise.
"""
import argparse
import json
import pathlib
import random
import subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
MULTI, BIG = 16, 17
START_CH, PAUSE_CH, WHITE = 14, 13, 0  # red wires carry Start, green ones Pause; white ones join the panel's buttons to the latch
GROUND = -60  # first block above the flat world's grass
X0, Z = 100, 100  # the screen's west edge and its plane; lamps face north, so the picture is seen from the south
TOP = -2  # the screen's top row (its bottom row and every wire stay well above the ground)

ap = argparse.ArgumentParser()
ap.add_argument("video", nargs="?")
ap.add_argument("--tiles", default="4x3")
ap.add_argument("--calib", action="store_true")
ap.add_argument("--world", default="int16stone-bad-apple")
ap.add_argument("--music")
ap.add_argument("--music-offset", type=float, default=1.5)
args = ap.parse_args()
TW, TH = map(int, args.tiles.split("x"))
W, H = 16 * TW, 16 * TH

# --- frames: one list of H rows of W booleans per frame
if args.calib:
    frames = []
    for f in range(20):
        img = [[False] * W for _ in range(H)]
        for t in range(TW * TH):
            ox, oy = 16 * (t % TW), 16 * (t // TW)
            for r in range(16):
                for c in range(16):
                    # an F (top row, left column, a middle bar) and, on row 12, one dot per chunk index from the left,
                    # plus a dot at row 14 that walks right one column per frame (shows the frames advance)
                    lit = r == 0 or c == 0 or (r == 7 and c < 9) or (r == 12 and 2 <= c < 3 + t) or (r == 14 and c == f % 16)
                    img[oy + r][ox + c] = lit
        frames.append(img)
else:
    assert args.video, "a video file, or --calib"
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", args.video, "-vf", f"fps=10,scale={W}:{H}:flags=area,format=gray",
                          "-f", "rawvideo", "-"], check=True, capture_output=True).stdout
    n = len(raw) // (W * H)
    frames = [[[raw[f * W * H + y * W + x] >= 128 for x in range(W)] for y in range(H)] for f in range(n)]

blocks, late, signs_out = [], [], []
ends = {}  # key -> {"id": n, "links": [...]}
anchors = {}  # key -> the point its wires attach to, in world coordinates
solid = {}  # (x, y, z) -> "full" or "plate": what a wire must not pass through
wires = []  # (a, b, channel), checked against `solid` once everything is placed

RNG = random.Random(1)  # random UUIDs like a real world's (a pattern like [I;n,0,0,n] gives every UUID the same hash)

# post spots in pixels on a plate facing north (PostSpot), and the spots of each plate used here, by port
SPOT = {"front": (8, 2), "back": (8, 14), "left": (2, 14), "right": (14, 14), "centre": (8, 8)}
READER = ["left", "right", "back", "centre", "front"]  # start, stop, pause, period, out
GATE2 = ["left", "right", "front"]  # two inputs, then the output
TURNS = {"north": 0, "east": 1, "south": 2, "west": 3}
POST = 6 / 16  # a post's top above its block
LAMP_PINS = [(11, 11), (5, 11), (11, 5), (5, 5)]  # red, green, blue, intensity on a lamp facing north; tips 1 px in
RED, GREEN, BLUE = 0, 1, 2


def spot(name, facing):
    x, z = SPOT[name]
    for _ in range(TURNS.get(facing, 0)):
        x, z = 16 - z, x
    return x / 16, z / 16


def end(key, at):
    ends[key] = {"id": ",".join(str(RNG.randrange(-2**31, 2**31)) for _ in range(4)), "links": []}
    anchors[key] = at
    return key


def wire(a, b, channel):
    d = sum((p - q) ** 2 for p, q in zip(anchors[a], anchors[b])) ** 0.5
    assert d <= (400 if channel == BIG else 11.5), f"wire {a} - {b} is {d:.1f} blocks"  # a coil places up to 12 (big 400)
    reel = ",reel:1b" if channel == BIG else ""
    ia, ib = ends[a]["id"], ends[b]["id"]
    assert not any(f"[I;{ib}]" in l for l in ends[a]["links"]), f"{a} - {b}: an end keeps one wire per far end"
    ends[a]["links"].append(f"{{uuid:[I;{ib}],channel:{channel}{reel}}}")
    ends[b]["links"].append(f"{{uuid:[I;{ia}],channel:{channel}}}")
    wires.append((a, b, channel))


def nbt(key):
    return f"uuid:[I;{ends[key]['id']}],links:[{','.join(ends[key]['links'])}]"


def ports(keys):
    return "ports:[" + ",".join("{" + nbt(k) + "}" for k in keys) + "]"


placed = []  # (x, y, z, spec, nbt builder) written after every wire is known


def plate(x, y, z, spec, facing, spots, extra=""):
    """A plate device (reader, gate, encoder) facing `facing` (None for one without a facing), one end per post."""
    keys = []
    for i, s in enumerate(spots):
        px, pz = spot(s, facing)
        keys.append(end(("dev", x, y, z, i), (x + px, y + POST, z + pz)))
    solid[(x, y, z)] = "plate"
    props = ([f"facing={facing}"] if facing else []) + (["card=true"] if "reader" in spec else [])
    placed.append((x, y, z, f"{spec}[{','.join(props)}]",
                   lambda: (extra + "," if extra else "") + ports(keys)))
    return keys


def lamp(x, y, z, extra):
    """A Signal Lamp facing north (its pins on the north face)."""
    keys = [end(("dev", x, y, z, i), (x + px / 16, y + py / 16, z + 1 / 16)) for i, (px, py) in enumerate(LAMP_PINS)]
    solid[(x, y, z)] = "full"
    placed.append((x, y, z, "int16stone:signal_lamp[facing=north,light=15]", lambda: extra + "," + ports(keys)))
    return keys


def instrument(x, y, z, kind, extra):
    """An instrument facing south (mouth toward the player), its pin in the middle of its north face."""
    k = end(("dev", x, y, z, 0), (x + 0.5, y + 0.5, z + 1 / 16))
    solid[(x, y, z)] = "full"
    placed.append((x, y, z, f"int16stone:{kind}[facing=south]", lambda: extra + "," + ports([k])))
    return k


mounts = []  # (connector, the block it is mounted on), checked once everything is placed
FACE = {"up": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}


def connector(x, y, z, big=True, facing="up", support=None):
    """A connector mounted on the block behind `facing`; `support` places that block (stone) too."""
    k = end(("conn", x, y, z), (x + 0.5, y + 0.5, z + 0.5))
    dx, dy, dz = FACE[facing]
    if support:
        block(x - dx, y - dy, z - dz, support)
    mounts.append(((x, y, z), (x - dx, y - dy, z - dz)))
    kind = "big_wire_connector" if big else "connector"
    placed.append((x, y, z, f"int16stone:{kind}[facing={facing}]", lambda: nbt(k)))
    return k


def block(x, y, z, spec):
    blocks.append(f"setblock {x} {y} {z} {spec}")
    solid[(x, y, z)] = "full"


def fill(x1, y1, z1, x2, y2, z2, spec):
    blocks.append(f"fill {x1} {y1} {z1} {x2} {y2} {z2} {spec}")
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                solid[(x, y, z)] = "full"


def crossings(a, b, channel):
    """The blocks the wire a-b passes through (its sag included), other than the blocks of its two ends."""
    pa, pb = anchors[a], anchors[b]
    own = {tuple(int(v // 1) for v in pa), tuple(int(v // 1) for v in pb)}
    length = sum((p - q) ** 2 for p, q in zip(pa, pb)) ** 0.5
    hit = set()
    for i in range(1, 400):
        t = i / 400
        p = [p + (q - p) * t for p, q in zip(pa, pb)]
        if channel != BIG:
            p[1] -= 4 * t * (1 - t) * min(0.03 * length, 1)  # WireCoilItem.sag
        cell = tuple(int(v // 1) for v in p)
        if cell in own:
            continue
        kind = solid.get(cell, "full" if cell[1] < GROUND else None)
        if kind == "full" or kind == "plate" and p[1] - cell[1] < 2 / 16:
            hit.add(cell)
    return hit


def tape(t):
    """The tape of chunk t as an item NBT: per frame 16 big-endian int16, one per row, bit c = column c."""
    ox, oy = 16 * (t % TW), 16 * (t // TW)
    data = bytearray()
    for img in frames:
        for r in range(16):
            v = sum(1 << c for c in range(16) if img[oy + r][ox + c])
            data += v.to_bytes(2, "big")
    arr = ",".join(f"{b - 256 if b > 127 else b}b" for b in data)
    return f'{{id:"int16stone:punch_tape",count:1,components:{{"int16stone:card_signals":[B;{arr}]}}}}'


# --- the screen. Behind it, front to back: the splitters (z - 2), the readers (z - 6) and the big-wire hubs
# (z - 9), on blocks behind them, in a plane of their own, so the trunk's straight wires meet nothing on the way.
B = TOP - H + 1  # bottom row
fill(X0 - 1, TOP + 1, Z, X0 + W, TOP + 1, Z, "black_concrete")  # a black frame round the screen
fill(X0 - 1, B - 1, Z, X0 + W, B - 1, Z, "black_concrete")
fill(X0 - 1, B, Z, X0 - 1, TOP, Z, "black_concrete")
fill(X0 + W, B, Z, X0 + W, TOP, Z, "black_concrete")
fill(X0 - 1, GROUND, Z, X0 + W, B - 2, Z, "black_concrete")
backbone = connector(X0 + W // 2, TOP + 3, Z - 9, facing="south", support="stone")  # above the hubs; the panel's line arrives here
corner = connector(X0 + W, TOP + 2, Z)  # on the frame's top right corner, where the panel's line comes over the screen
wire(corner, backbone, BIG)
hubs = {}
for t in range(TW * TH):
    x0, ytop = X0 + 16 * (t % TW), TOP - 16 * (t // TW)
    # the reader, behind the chunk's middle, starts playing but held by the Pause pin (the latch below starts set)
    block(x0 + 8, ytop - 9, Z - 6, "stone")
    rd = plate(x0 + 8, ytop - 8, Z - 6, "int16stone:punch_card_reader", "south", READER,
               f"card:{tape(t)},state:{{mode:1,held:0b,loop:1b,pos:0,wait:2,period:1}}")
    hub = hubs[t] = connector(x0 + 8, ytop - 8, Z - 9, facing="south", support="stone")  # on a block behind it
    wire(hubs[t - TW] if t >= TW else backbone, hub, BIG)  # a column of hubs per chunk column, hanging from the backbone
    wire(hub, rd[0], START_CH)
    wire(hub, rd[2], PAUSE_CH)
    for r in range(16):
        y = ytop - r
        # the row's splitter behind the chunk's middle, its output post toward the lamps; rows alternate between two
        # columns three apart, so each splitter has a floor block of its own and no wire grazes a neighbour's
        xs = x0 + 6 + 3 * (r % 2)
        block(xs, y - 1, Z - 2, "stone")
        sp = plate(xs, y, Z - 2, "int16stone:signal_bit_split", "south", GATE2,
                   f"channels:[I;{r},-1,-1],settings:[I;-2147483648,255]")
        wire(rd[4], sp[0], r)  # the reader's channel r is this row
        for c in range(16):
            pins = lamp(x0 + c, y, Z, f"channels:[I;{c},{c},{c},-1],settings:[I;0,0,0,15],values:[I;0,0,0,15]")
            # bit c of the row, straight from the splitter, to the pin on the splitter's side (so the wire reaches
            # the socket without grazing the next lamp); short wires join the other colour pins to it
            first = GREEN if x0 + c < xs else RED
            wire(sp[2], pins[first], c)
            wire(pins[first], pins[RED + GREEN - first], c)
            wire(pins[RED], pins[BLUE], c)

# --- the viewing platform, south of the screen at eye level with its middle. The player stands at its north edge, so
# no block is between the eyes and the screen (the screen's bottom is far below eye level); the control panel stands on a
# wing to the east, outside the view of the screen.
XC = X0 + W // 2
F = (TOP + B) // 2 - 2  # the platform's floor block: eyes about level with the screen's middle
ZS = Z + max(30, int(W * 0.87))  # where the player stands: the screen and the band below it both fit a 70 degree view
WING = XC + 4
fill(XC - 2, F, ZS, WING - 1, F, ZS + 3, "polished_andesite")
fill(WING, F, ZS - 4, WING + 7, F, ZS + 3, "polished_andesite")
labels = {"start": ("*Start", "Plays on from", "where it is"), "pause": ("*Pause", "Holds the", "current frame"),
          "restart": ("*Restart", "Plays from the", "first frame")}
enc = {}
for dx, name in ((1, "start"), (3, "pause"), (5, "restart")):
    x = WING + dx
    block(x, F + 1, ZS - 1, "polished_blackstone")
    late.append(f"setblock {x} {F + 2} {ZS - 1} polished_blackstone_button[face=floor]")
    # reads the panel block the button powers
    enc[name] = plate(x, F + 1, ZS - 2, "int16stone:redstone_encoder", None, ["centre"])[0]
    msgs = []
    for line in list(labels[name]) + [""] * (4 - len(labels[name])):
        bold = line.startswith("*")
        j = json.dumps({"text": line.lstrip("*"), "bold": True} if bold else {"text": line})
        msgs.append("'" + j.replace("'", "\\'") + "'")
    signs_out.append(f"setblock {x} {F + 1} {ZS} oak_wall_sign[facing=south]{{is_waxed:1b,front_text:{{messages:[{','.join(msgs)}]}}}}")
# the pause latch: Pause sets it, Start and Restart clear it; it starts set, so the screen waits on the first frame
latch = plate(WING + 3, F + 1, ZS - 4, "int16stone:signal_sr_latch", "north", GATE2, "output:15,q:15")
top = connector(WING + 6, F + 1, ZS - 4)  # the panel's trunk: big wires to the screen and the band
wire(enc["pause"], latch[0], WHITE)
wire(enc["start"], latch[1], WHITE)
wire(enc["restart"], latch[1], WHITE)
wire(enc["restart"], top, START_CH)
wire(latch[2], top, PAUSE_CH)
wire(top, corner, BIG)  # in the open, up to the screen's corner and over it

# --- the band: a row of instrument blocks between the platform and the screen, mouths toward the player and low
# enough to stay under the line from the eyes to the screen's bottom edge. The music reader is below and behind the row;
# a big wire from the panel's trunk brings it Start and Pause.
if args.music:
    text = pathlib.Path(args.music).read_text()
    kinds = {}
    for line in text.splitlines():
        if line.startswith("# channel "):  # "# channel 3 (light_blue wire): hi_hat"
            kinds[int(line.split()[2])] = line.rsplit(":", 1)[1].strip()
    # the tape starts at its video time, plus one step: a reader changes its output on an odd game tick and a splitter
    # shows it two ticks later (it reads on the next even tick and changes its output on the odd one after), while an
    # instrument plays its note at once
    music = bytearray(32 * (round(args.music_offset * 10) + 1))
    for line in text.splitlines():
        line = line.split("#", 1)[0].split()
        if line:
            for v in (line + ["0"] * 16)[:16]:
                music += int(v).to_bytes(2, "big", signed=True)
    # both readers loop: a music tape exactly as long as the video keeps them together
    music = (music + bytes(32 * len(frames)))[:32 * len(frames)]
    zb = ZS - 16  # the band's row
    yb = F - 6
    fill(XC - 8, yb - 1, zb, XC + 7, yb - 1, zb, "polished_blackstone")  # the stage
    arr = ",".join(f"{b - 256 if b > 127 else b}b" for b in music)
    card = f'{{id:"int16stone:punch_tape",count:1,components:{{"int16stone:card_signals":[B;{arr}]}}}}'
    block(XC, yb - 4, zb - 3, "stone")
    mr = plate(XC, yb - 3, zb - 3, "int16stone:punch_card_reader", "south", READER,
               f"card:{card},state:{{mode:1,held:0b,loop:1b,pos:0,wait:2,period:1}}")
    mhub = connector(WING + 6, yb - 3, zb - 3, support="stone")  # east of the band, level with the reader
    wire(top, mhub, BIG)
    wire(mhub, mr[0], START_CH)
    wire(mhub, mr[2], PAUSE_CH)
    for c, kind in sorted(kinds.items()):
        pin = instrument(XC - 8 + c, yb, zb, kind, f"channel:{c}")
        wire(mr[4], pin, c)  # a wire of colour c carries channel c

loose = [c for c, base in mounts if solid.get(base) != "full"]
assert not loose, f"connectors on nothing: {loose}"
bad = [(a, b, sorted(h)) for a, b, ch in wires if (h := crossings(a, b, ch))]
for a, b, h in bad[:10]:
    print("wire", a, "-", b, "passes through", h)
assert not bad, f"{len(bad)} wires pass through blocks"

out = ["gamemode creative @a", "time set 18000", "weather clear"] + blocks
for x, y, z, spec, extra in placed:
    out.append(f"setblock {x} {y} {z} {spec}{{{extra()}}}")
out += late + signs_out
out += [f"setworldspawn {XC} {F + 1} {ZS}", f"tp @a {XC + 0.5} {F + 1} {ZS + 0.5} 180 3"]

pack = ROOT / "run/saves" / args.world / "datapacks/badapple"
(pack / "data/badapple/function").mkdir(parents=True, exist_ok=True)
(pack / "pack.mcmeta").write_text('{"pack":{"pack_format":48,"description":"int16stone Bad Apple screen"}}\n')
(pack / "data/badapple/function/prepare.mcfunction").write_text(
    f"forceload add {X0 - 16} {Z - 16} {X0 + W + 16} {ZS + 8}\n")
(pack / "data/badapple/function/build.mcfunction").write_text("\n".join(out) + "\n")
print(f"{len(out)} commands, {len(frames)} frames, {W}x{H} lamps, {TW * TH} readers, {len(ends)} wire ends, "
      f"{len(wires)} wires; panel at {WING} {F + 1} {ZS - 1}; tape {len(frames) * 32} bytes")
