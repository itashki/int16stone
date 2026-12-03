#!/usr/bin/env python3
"""Writes the datapack that builds the Bad Apple screen: a wall of Signal Lamps fed by Punch Tapes.

The screen is made of 16x16 chunks. Each chunk has one Punch Card Reader with a Punch Tape: a tape step is 16
signals, one per channel, and channel r holds row r of the chunk, bit c being column c (1 = white). Each row has a
Signal Bit Splitter that reads its row's channel and puts bit c on channel c (255 when set), and the row's lamps read
red, green and blue from their column's channel. A step lasts one redstone tick, so the video plays at 10 fps.

A control panel on the viewing platform drives every reader: Start (resume), Pause and Restart (from the first frame).

With a dev client running (nix develop -c ./gradlew runClient):
  B=run/blockpilot/blockpilot
  $B "create world int16stone-bad-apple flat rule:doDaylightCycle=false rule:doWeatherCycle=false rule:doMobSpawning=false"
  python3 scripts/bad-apple-world.py <video file>
  $B "server reload; server function badapple:build"

Options: --tiles WxH (default 4x3), --calib (each chunk shows an F and its index instead of the video),
--world <save name> (default int16stone-bad-apple), --music <tape file> (a band of instrument blocks behind the
platform plays the tape along with the video; make the tape with scripts/MidiToTape.java, whose header comments say
which instrument each channel is for).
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
TOP = -10  # the screen's top row

ap = argparse.ArgumentParser()
ap.add_argument("video", nargs="?")
ap.add_argument("--tiles", default="4x3")
ap.add_argument("--calib", action="store_true")
ap.add_argument("--world", default="int16stone-bad-apple")
ap.add_argument("--music")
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


RNG = random.Random(1)  # random UUIDs like a real world's (a pattern like [I;n,0,0,n] gives every UUID the same hash)


def end(key):
    ends[key] = {"id": ",".join(str(RNG.randrange(-2**31, 2**31)) for _ in range(4)), "links": []}
    return key


def wire(a, b, channel):
    reel = ",reel:1b" if channel == BIG else ""
    ia, ib = ends[a]["id"], ends[b]["id"]
    ends[a]["links"].append(f"{{uuid:[I;{ib}],channel:{channel}{reel}}}")
    ends[b]["links"].append(f"{{uuid:[I;{ia}],channel:{channel}}}")


def nbt(key):
    return f"uuid:[I;{ends[key]['id']}],links:[{','.join(ends[key]['links'])}]"


def ports(keys):
    return "ports:[" + ",".join("{" + nbt(k) + "}" for k in keys) + "]"


placed = []  # (x, y, z, spec, nbt builder) written after every wire is known


def device(x, y, z, spec, n, extra=""):
    keys = [end(("dev", x, y, z, i)) for i in range(n)]
    placed.append((x, y, z, spec, lambda: (extra + "," if extra else "") + ports(keys)))
    return keys


def connector(x, y, z, big=True):
    k = end(("conn", x, y, z))
    kind = "big_wire_connector" if big else "connector"
    placed.append((x, y, z, f"int16stone:{kind}[facing=up]", lambda: nbt(k)))
    return k


def block(x, y, z, spec):
    blocks.append(f"setblock {x} {y} {z} {spec}")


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


# --- the screen
backbone = connector(X0 + W // 2, -62, Z - 6)  # underground, behind the screen; the panel's line arrives here
for t in range(TW * TH):
    x0, ytop = X0 + 16 * (t % TW), TOP - 16 * (t // TW)
    # the reader, behind the chunk's middle, starts playing but held by the Pause pin (the latch below starts set)
    block(x0 + 8, ytop - 9, Z - 4, "stone")
    rd = device(x0 + 8, ytop - 8, Z - 4, "int16stone:punch_card_reader[facing=north,card=true]", 5,
                f"card:{tape(t)},state:{{mode:1,held:0b,loop:1b,pos:0,wait:2,period:1}}")
    block(x0 + 11, ytop - 9, Z - 4, "stone")
    hub = connector(x0 + 11, ytop - 8, Z - 4)
    wire(backbone, hub, BIG)
    wire(hub, rd[0], START_CH)
    wire(hub, rd[2], PAUSE_CH)
    for r in range(16):
        y = ytop - r
        # the row's splitter, on a staircase so no two need the same floor block
        block(x0 + r, y - 1, Z - 2, "stone")
        sp = device(x0 + r, y, Z - 2, "int16stone:signal_bit_split[facing=north]", 3,
                    f"channels:[I;{r},-1,-1],settings:[I;-2147483648,255]")
        wire(rd[4], sp[0], MULTI)
        lamps = {}
        for c in sorted(range(16), key=lambda c: abs(c - r)):  # nearest the splitter first
            lamp = device(x0 + c, y, Z, "int16stone:signal_lamp[facing=north,light=15]", 4,
                          f"channels:[I;{c},{c},{c},-1],settings:[I;0,0,0,15],values:[I;0,0,0,15]")
            lamps[c] = lamp
            wire(lamp[0], lamp[1], MULTI)  # red, green and blue pins read the same channel
            wire(lamp[1], lamp[2], MULTI)
            inner = sp[2] if c == r else lamps[c - 1 if c > r else c + 1][0]  # the row is a line out from its splitter
            wire(inner, lamp[0], MULTI)

# a black frame round the screen
B = TOP - H + 1  # bottom row
for f in (f"fill {X0 - 1} {TOP + 1} {Z} {X0 + W} {TOP + 1} {Z} black_concrete", f"fill {X0 - 1} {B - 1} {Z} {X0 + W} {B - 1} {Z} black_concrete",
          f"fill {X0 - 1} {B} {Z} {X0 - 1} {TOP} {Z} black_concrete", f"fill {X0 + W} {B} {Z} {X0 + W} {TOP} {Z} black_concrete",
          f"fill {X0 - 1} {GROUND} {Z} {X0 + W} {B - 2} {Z} black_concrete"):
    blocks.insert(0, f)

# --- the viewing platform, south of the screen at eye level with its middle. The player stands at its north edge, so
# no block is between the eyes and the screen (the screen's bottom is far below eye level); the control panel stands on a
# wing to the east, outside the view of the screen.
XC = X0 + W // 2
F = (TOP + B) // 2 - 2  # the platform's floor block: eyes about level with the screen's middle
ZS = Z + max(30, int(W * 0.7))  # where the player stands
WING = XC + 4
blocks.insert(0, f"fill {XC - 2} {F} {ZS} {WING - 1} {F} {ZS + 3} polished_andesite")
blocks.insert(1, f"fill {WING} {F} {ZS - 4} {WING + 7} {F} {ZS + 3} polished_andesite")
blocks.insert(2, f"fill {WING + 6} {GROUND - 1} {ZS - 4} {WING + 6} {F - 1} {ZS - 4} stone")  # the pillar; the panel's line runs down inside it
labels = {"start": ("*Start", "Plays on from", "where it is"), "pause": ("*Pause", "Holds the", "current frame"),
          "restart": ("*Restart", "Plays from the", "first frame")}
enc = {}
for dx, name in ((1, "start"), (3, "pause"), (5, "restart")):
    x = WING + dx
    block(x, F + 1, ZS - 1, "polished_blackstone")
    late.append(f"setblock {x} {F + 2} {ZS - 1} polished_blackstone_button[face=floor]")
    enc[name] = device(x, F + 1, ZS - 2, "int16stone:redstone_encoder", 1)[0]  # reads the panel block the button powers
    msgs = []
    for line in list(labels[name]) + [""] * (4 - len(labels[name])):
        bold = line.startswith("*")
        j = json.dumps({"text": line.lstrip("*"), "bold": True} if bold else {"text": line})
        msgs.append("'" + j.replace("'", "\\'") + "'")
    signs_out.append(f"setblock {x} {F + 1} {ZS} oak_wall_sign[facing=south]{{is_waxed:1b,front_text:{{messages:[{','.join(msgs)}]}}}}")
# the pause latch: Pause sets it, Start and Restart clear it; it starts set, so the screen waits on the first frame
latch = device(WING + 3, F + 1, ZS - 4, "int16stone:signal_sr_latch[facing=north]", 3, "output:15,q:15")
top = connector(WING + 6, F + 1, ZS - 4)
foot = connector(WING + 6, -62, ZS - 4)
wire(enc["pause"], latch[0], WHITE)
wire(enc["start"], latch[1], WHITE)
wire(enc["restart"], latch[1], WHITE)
wire(enc["restart"], top, START_CH)
wire(latch[2], top, PAUSE_CH)
wire(top, foot, BIG)
wire(foot, backbone, BIG)

# --- the band: a row of instrument blocks behind the platform, facing it, and a reader playing the music tape
if args.music:
    text = pathlib.Path(args.music).read_text()
    kinds = {}
    for line in text.splitlines():
        if line.startswith("# channel "):  # "# channel 3 (light_blue wire): hi_hat"
            kinds[int(line.split()[2])] = line.rsplit(":", 1)[1].strip()
    music = bytearray()
    for line in text.splitlines():
        line = line.split("#", 1)[0].split()
        if line:
            for v in (line + ["0"] * 16)[:16]:
                music += int(v).to_bytes(2, "big", signed=True)
    if len(music) < 32 * len(frames):  # both readers loop: a music tape as long as the video keeps them together
        music += bytes(32 * len(frames) - len(music))
    zb = ZS + 6
    blocks.insert(0, f"fill {XC - 9} {F} {zb - 1} {XC + 8} {F} {zb + 3} polished_andesite")
    arr = ",".join(f"{b - 256 if b > 127 else b}b" for b in music)
    card = f'{{id:"int16stone:punch_tape",count:1,components:{{"int16stone:card_signals":[B;{arr}]}}}}'
    mr = device(XC, F + 1, zb + 2, "int16stone:punch_card_reader[facing=south,card=true]", 5,
                f"card:{card},state:{{mode:1,held:0b,loop:1b,pos:0,wait:2,period:1}}")
    hub = connector(XC + 2, F + 1, zb + 2)
    wire(top, hub, BIG)
    wire(hub, mr[0], START_CH)
    wire(hub, mr[2], PAUSE_CH)
    for c, kind in sorted(kinds.items()):
        pin = device(XC - 8 + c, F + 1, zb, f"int16stone:{kind}[facing=north]", 1, "channel:-1")[0]
        wire(mr[4], pin, c)  # a wire of colour c carries channel c

out = ["gamemode creative @a", "time set 18000", "weather clear"] + blocks
for x, y, z, spec, extra in placed:
    out.append(f"setblock {x} {y} {z} {spec}{{{extra()}}}")
out += late + signs_out
out += [f"setworldspawn {XC} {F + 1} {ZS}", f"tp @a {XC + 0.5} {F + 1} {ZS + 0.5} 180 0"]

pack = ROOT / "run/saves" / args.world / "datapacks/badapple"
(pack / "data/badapple/function").mkdir(parents=True, exist_ok=True)
(pack / "pack.mcmeta").write_text('{"pack":{"pack_format":48,"description":"int16stone Bad Apple screen"}}\n')
(pack / "data/badapple/function/prepare.mcfunction").write_text(
    f"forceload add {X0 - 16} {Z - 16} {X0 + W + 16} {ZS + 8}\n")
(pack / "data/badapple/function/build.mcfunction").write_text("\n".join(out) + "\n")
print(f"{len(out)} commands, {len(frames)} frames, {W}x{H} lamps, {TW * TH} readers, {len(ends)} wire ends; "
      f"panel at {WING} {F + 1} {ZS - 1}; tape {len(frames) * 32} bytes")
