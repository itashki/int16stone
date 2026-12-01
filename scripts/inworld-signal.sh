#!/bin/sh
# In-world check for the signal model (docs/plans/universal-connector.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-signal # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient "$@" > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-signal" > /dev/null 2>&1

# Path: an Emitter (-1234, post 1), a red (14) wire to connector 2 on stone (relay), a big (17) wire of ~390 blocks to connector 3
# on stone, a red wire to post 4 of Reader A. Reader B's post 5 gets 500 on red from a second Emitter's post 6.
# Connectors 7 and 8 sit 20 blocks apart in z only (over the 15 snap length), so serverTick must cut their link.
# Links are written by data merge under a freeze: at a connector's root, and in a plate's "ports" list (one entry per post).
SCRIPT=$(cat <<'S'
create world int16stone-signal flat
server tp @p 50 -60 5
server scoreboard objectives add n dummy
server setblock -4 -60 0 int16stone:signal_emitter
server setblock -2 -60 0 minecraft:stone
server setblock -2 -59 0 int16stone:connector[facing=up]
server setblock 101 319 0 minecraft:stone
server setblock 100 319 0 int16stone:connector[facing=west]
server setblock 100 318 2 minecraft:stone
server setblock 100 319 2 int16stone:reader[facing=north]
server setblock 103 318 2 minecraft:stone
server setblock 103 319 2 int16stone:reader[facing=north]
server setblock 103 318 4 minecraft:stone
server setblock 103 319 4 int16stone:signal_emitter
server setblock 20 -60 30 minecraft:stone
server setblock 20 -59 30 int16stone:connector[facing=up]
server setblock 20 -60 50 minecraft:stone
server setblock 20 -59 50 int16stone:connector[facing=up]
server tick freeze
server data merge block -4 -60 0 {signal:-1234,ports:[{uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:14}]}]}
server data merge block -2 -59 0 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:14},{uuid:[I\;3,0,0,3],channel:17}]}
server data merge block 100 319 0 {uuid:[I\;3,0,0,3],links:[{uuid:[I\;2,0,0,2],channel:17},{uuid:[I\;4,0,0,4],channel:14}]}
server data merge block 100 319 2 {ports:[{uuid:[I\;4,0,0,4],links:[{uuid:[I\;3,0,0,3],channel:14}]}]}
server data merge block 103 319 2 {ports:[{uuid:[I\;5,0,0,5],links:[{uuid:[I\;6,0,0,6],channel:14}]}]}
server data merge block 103 319 4 {signal:500,ports:[{uuid:[I\;6,0,0,6],links:[{uuid:[I\;5,0,0,5],channel:14}]}]}
server data merge block 20 -59 30 {uuid:[I\;7,0,0,7],links:[{uuid:[I\;8,0,0,8],channel:14}]}
server data merge block 20 -59 50 {uuid:[I\;8,0,0,8],links:[{uuid:[I\;7,0,0,7],channel:14}]}
server tick unfreeze
wait 40t
server execute unless data block 20 -59 30 links[0]
server execute unless data block 20 -59 50 links[0]
server execute if data block -2 -59 0 links[{channel:17}]
server execute if data block 100 319 0 links[{channel:17}]
server execute store result score a n run data get block 100 319 2 ports[0].signals[14]
server execute if score a n matches -1234
server execute store result score b n run data get block 100 319 2 ports[0].signals[0]
server execute if score b n matches -2147483648
server execute store result score c n run data get block 103 319 2 ports[0].signals[14]
server execute if score c n matches 500
camera at 100.5,320.6,3.7 look 100.5,319.1,2.5
wait 40t
screenshot
camera reset
server setblock -2 -59 0 air destroy
wait 10t
server execute store result score d n if entity @e[type=item,nbt={Item:{id:'int16stone:big_wire_coil',count:1}}]
server execute if score d n matches 1
server execute unless data block 100 319 0 links[{channel:17}]
S
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
