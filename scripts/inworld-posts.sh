#!/bin/sh
# In-world check for the plates' built-in posts (PlateBlock, WireEnd): wiring by hand, cutter, wrench, redstone, copies. Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-posts # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient "$@" > build/runclient-posts.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-posts" > /dev/null 2>&1

# Script helpers. The backslash in "I\;" keeps the final tr from splitting the NBT int array.
u() { printf '[I\;%s,0,0,%s]' "$1" "$1"; }
lk() { printf '{uuid:%s,channel:%s}' "$(u "$1")" "${2:-14}"; }
# port ID LINKS: one entry of a plate's "ports" list
port() { printf '{uuid:%s,links:[%s]}' "$(u "$1")" "$2"; }
# is X Z V: the output of the gate at X, Z must read V
is() { printf 'server execute store result score a n run data get block %s -60 %s output\nserver execute if score a n matches %s\n' "$1" "$2" "$3"; }

SCRIPT=$(
printf '%s\n' 'create world int16stone-posts flat' 'server tp @p 12.5 -60 16.5 180 30' 'server scoreboard objectives add n dummy'
# A: two emitters (7 on red, 5 on yellow) into an adder facing east, its output on a multi wire to a reader
printf '%s\n' 'server setblock 10 -60 10 int16stone:signal_emitter' 'server setblock 10 -60 14 int16stone:signal_emitter' \
  'server setblock 13 -60 12 int16stone:signal_add[facing=east]' 'server setblock 16 -60 12 int16stone:reader[facing=east]' 'wait 5t' 'server tick freeze'
printf 'server data merge block 10 -60 10 {signal:7,ports:[%s]}\n' "$(port 1 "$(lk 3)")"
printf 'server data merge block 10 -60 14 {signal:5,ports:[%s]}\n' "$(port 2 "$(lk 4 4)")"
printf 'server data merge block 13 -60 12 {ports:[%s,%s,%s]}\n' "$(port 3 "$(lk 1)")" "$(port 4 "$(lk 2 4)")" "$(port 5 "$(lk 6 16)")"
printf 'server data merge block 16 -60 12 {ports:[%s]}\n' "$(port 6 "$(lk 5 16)")"
printf '%s\n' 'server tick unfreeze' 'wait 20t'
is 13 12 12
printf '%s\n' 'server execute store result score b n run data get block 16 -60 12 ports[0].signals[9]' 'server execute if score b n matches 12'
# both emitters to 30000: the sum saturates, and reaches the reader
printf '%s\n' 'server data merge block 10 -60 10 {signal:30000}' 'server data merge block 10 -60 14 {signal:30000}' 'wait 10t'
is 13 12 32767
printf '%s\n' 'server execute store result score b n run data get block 16 -60 12 ports[0].signals[0]' 'server execute if score b n matches 32767'

# K: a /clone of A is a copy: after a second it has its own identity, and its wires join the copies, not the originals
printf '%s\n' 'server clone 10 -60 10 16 -60 14 10 -60 40' 'wait 40t'
is 13 42 32767
printf '%s\n' 'server data merge block 10 -60 40 {signal:1}' 'server data merge block 10 -60 44 {signal:2}' 'wait 10t'
is 13 42 3
is 13 12 32767
printf '%s\n' 'server execute unless data block 13 -60 42 ports[{uuid:[I\;3,0,0,3]}]' 'server execute if data block 13 -60 12 ports[{uuid:[I\;3,0,0,3]}]' \
  'server execute unless entity @e[type=item]'

# B: wiring by hand. The player stands over a post and looks straight down, so the click lands on it: first the emitter,
# then the gate's post B (right: the south-west corner of an east-facing gate), then the emitter again and post A (north-west)
printf '%s\n' 'server setblock 10 -60 20 int16stone:signal_emitter' 'server data merge block 10 -60 20 {signal:9}' \
  'server setblock 12 -60 20 int16stone:signal_subtract[facing=east]' 'server give @p int16stone:red_wire_coil 4' \
  'select int16stone:red_wire_coil' 'server tp @p 10.5 -58 20.5 0 90' 'wait 5t' 'use' 'wait 5t' \
  'server tp @p 12.125 -58 20.875 0 90' 'wait 5t' 'use' 'wait 10t' \
  'server execute if data block 12 -60 20 ports[1].links[0]' 'server execute unless data block 12 -60 20 ports[0].links[0]'
is 12 20 -9
printf '%s\n' 'server tp @p 10.5 -58 20.5 0 90' 'wait 5t' 'use' 'wait 5t' 'server tp @p 12.125 -58 20.125 0 90' 'wait 5t' 'use' 'wait 10t' \
  'server execute if data block 12 -60 20 ports[0].links[0]'
is 12 20 0
# C: the cutter on a post cuts that post's wires only and gives the coil back
# (the coil drops at the plate with no pickup delay and the player lands on it, so it is counted in the inventory)
printf '%s\n' 'server clear @p int16stone:red_wire_coil' 'server give @p int16stone:wire_cutter' 'select int16stone:wire_cutter' \
  'server tp @p 12.125 -58 20.875 0 90' 'wait 5t' 'use' 'wait 20t' \
  'server execute unless data block 12 -60 20 ports[1].links[0]' 'server execute if data block 12 -60 20 ports[0].links[0]' \
  'server execute if data entity @p Inventory[{id:"int16stone:red_wire_coil",count:1}]' 'server execute unless entity @e[type=item]'
is 12 20 9
# D: the wrench turns the plate; the wire stays on its post
printf '%s\n' 'server give @p int16stone:wrench' 'select int16stone:wrench' 'server tp @p 12.5 -58 20.5 0 90' 'wait 5t' 'use' 'wait 10t' \
  'server execute if block 12 -60 20 int16stone:signal_subtract[facing=south]' 'server execute if data block 12 -60 20 ports[0].links[0]'
is 12 20 9
# E: a sneaking wrench picks the plate up with the coil of its wire
printf '%s\n' 'use sneak' 'wait 10t' 'server execute if block 12 -60 20 minecraft:air' \
  'server execute if data entity @p Inventory[{id:"int16stone:signal_subtract"}]' 'server execute if data entity @p Inventory[{id:"int16stone:red_wire_coil"}]' \
  'server execute unless data block 10 -60 20 ports[0].links[0]' 'server execute unless entity @e[type=item]'

# F: a plate needs a floor: it drops when the block under it goes
printf '%s\n' 'server setblock 20 -60 20 minecraft:stone' 'server setblock 20 -59 20 int16stone:signal_not' 'wait 5t' \
  'server setblock 20 -60 20 minecraft:air' 'wait 10t' 'server execute if block 20 -59 20 minecraft:air' \
  "server execute if entity @e[type=item,nbt={Item:{id:'int16stone:signal_not'}}]" 'server kill @e[type=item]'

# G: redstone in through the Redstone Encoder, over a wire, out through the Signal Decoder
printf '%s\n' 'server setblock 24 -60 20 int16stone:redstone_encoder' 'server setblock 24 -60 23 int16stone:signal_decoder' \
  'server setblock 25 -60 23 minecraft:redstone_lamp' 'wait 5t' 'server tick freeze'
printf 'server data merge block 24 -60 20 {ports:[%s]}\n' "$(port 31 "$(lk 32)")"
printf 'server data merge block 24 -60 23 {ports:[%s]}\n' "$(port 32 "$(lk 31)")"
printf '%s\n' 'server tick unfreeze' 'server setblock 25 -60 20 minecraft:redstone_block' 'wait 20t' \
  'server execute if block 24 -60 20 int16stone:redstone_encoder[power=15]' 'server execute if block 24 -60 23 int16stone:signal_decoder[power=15]' \
  'server execute if block 25 -60 23 minecraft:redstone_lamp[lit=true]' 'server setblock 25 -60 20 minecraft:air' 'wait 20t' \
  'server execute if block 24 -60 23 int16stone:signal_decoder[power=0]' 'server execute if block 25 -60 23 minecraft:redstone_lamp[lit=false]'

# G2: a Redstone Encoder laid next to redstone that is already on reads it at once, and so does the decoder wired to it
printf '%s\n' 'server setblock 25 -60 30 minecraft:redstone_block' \
  "server setblock 24 -60 30 int16stone:redstone_encoder{ports:[$(port 33 "$(lk 34)")]}" \
  "server setblock 24 -60 33 int16stone:signal_decoder{ports:[$(port 34 "$(lk 33)")]}" 'wait 20t' \
  'server execute if block 24 -60 30 int16stone:redstone_encoder[power=15]' 'server execute if block 24 -60 33 int16stone:signal_decoder[power=15]'

# H: the Block Encoder reads the chest in front of it: one full stack is 64 units
printf '%s\n' 'server setblock 28 -60 19 minecraft:chest{Items:[{Slot:0b,id:"minecraft:stone",count:64}]}' \
  'server setblock 28 -60 20 int16stone:block_encoder[facing=north]' 'wait 10t' \
  'server execute store result score e n run data get block 28 -60 20 signal' 'server execute if score e n matches 64'

# J: a wire between two posts of one plate: a NOT gate fed by its own output keeps toggling
printf '%s\n' 'server setblock 32 -60 20 int16stone:signal_not[facing=east]' 'server setblock 32 -60 23 int16stone:signal_emitter' 'wait 5t' 'server tick freeze'
printf 'server data merge block 32 -60 20 {ports:[%s,%s]}\n' "$(port 41 "$(lk 42),$(lk 43)")" "$(port 42 "$(lk 41)")"
printf 'server data merge block 32 -60 23 {ports:[%s]}\n' "$(port 43 "$(lk 41)")"
printf '%s\n' 'server tick unfreeze' 'server scoreboard players set hi n 0' 'server scoreboard players set lo n 1'
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
  printf '%s\n' 'server execute store result score t n run data get block 32 -60 20 output' 'server scoreboard players operation hi n > t n' \
    'server scoreboard players operation lo n < t n' 'wait 3t'
done
printf '%s\n' 'server execute if score hi n matches 1' 'server execute if score lo n matches 0'

# L: open wires name the far post: a printed pair links the emitter to input B (post 1) of the gate three blocks east
printf '%s\n' 'server setblock 36 -60 20 int16stone:signal_emitter' 'server setblock 39 -60 20 int16stone:signal_add[facing=east]' 'wait 5t' \
  'server data merge block 36 -60 20 {signal:4,ports:[{pending:[{x:3,y:0,z:0,channel:0,port:1}]}]}' \
  'server data merge block 39 -60 20 {ports:[{},{pending:[{x:-3,y:0,z:0,channel:0}]},{}]}' 'wait 20t' \
  'server execute if data block 39 -60 20 ports[1].links[0]' 'server execute unless data block 39 -60 20 ports[0].links[0]' \
  'server execute unless data block 36 -60 20 ports[0].pending[0]'
is 39 20 4

# I: an empty hand opens the gate's GUI, and it stays open
printf '%s\n' 'server setblock 12 -60 26 int16stone:signal_timer[facing=east]' 'server tp @p 12.5 -58 26.5 0 90' \
  'server item replace entity @p weapon.mainhand with minecraft:air' 'wait 5t' 'use' 'wait 20t'
)
$B --timeout 400 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-posts.out 2>&1
R=$?
# the timer's screen is the gate screen with three ports and three number boxes
$B --timeout 60 "screen" > build/inworld-posts-screen.out 2>&1
grep -q "Signal Timer" build/inworld-posts-screen.out || R=1
$B --timeout 60 "close" > /dev/null 2>&1
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-posts.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
