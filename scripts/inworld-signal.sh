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

# Path: emitter -1234 + connector 1, red (14) wire to connector 2 on stone (relay), big (17) wire of ~396 blocks to connector 3 on stone,
# red wire to connector 4 on a Reader. Connector 5 on another Reader side gets 500 on red from emitter 2 via connector 6.
# Connectors 7 and 8 sit 20 blocks apart in z only (over the 15 snap length), so serverTick must cut their link.
# Links are written by data merge under a freeze; facing points away from the base block.
SCRIPT=$(cat <<'S'
create world int16stone-signal flat
server tp @p 50 -60 5
server scoreboard objectives add n dummy
server setblock -4 -64 0 int16stone:signal_emitter
server data merge block -4 -64 0 {signal:-1234}
server setblock -4 -63 0 int16stone:connector[facing=up]
server setblock -2 -64 0 minecraft:stone
server setblock -2 -63 0 int16stone:connector[facing=up]
server setblock 101 319 0 minecraft:stone
server setblock 100 319 0 int16stone:connector[facing=west]
server setblock 100 319 2 int16stone:reader
server setblock 100 319 1 int16stone:connector[facing=north]
server setblock 101 319 2 int16stone:connector[facing=east]
server setblock 101 319 4 int16stone:signal_emitter
server data merge block 101 319 4 {signal:500}
server setblock 101 319 3 int16stone:connector[facing=north]
server setblock 20 -64 30 minecraft:stone
server setblock 20 -63 30 int16stone:connector[facing=up]
server setblock 20 -64 50 minecraft:stone
server setblock 20 -63 50 int16stone:connector[facing=up]
server tick freeze
server data merge block -4 -63 0 {uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:14}]}
server data merge block -2 -63 0 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:14},{uuid:[I\;3,0,0,3],channel:17}]}
server data merge block 100 319 0 {uuid:[I\;3,0,0,3],links:[{uuid:[I\;2,0,0,2],channel:17},{uuid:[I\;4,0,0,4],channel:14}]}
server data merge block 100 319 1 {uuid:[I\;4,0,0,4],links:[{uuid:[I\;3,0,0,3],channel:14}]}
server data merge block 101 319 2 {uuid:[I\;5,0,0,5],links:[{uuid:[I\;6,0,0,6],channel:14}]}
server data merge block 101 319 3 {uuid:[I\;6,0,0,6],links:[{uuid:[I\;5,0,0,5],channel:14}]}
server data merge block 20 -63 30 {uuid:[I\;7,0,0,7],links:[{uuid:[I\;8,0,0,8],channel:14}]}
server data merge block 20 -63 50 {uuid:[I\;8,0,0,8],links:[{uuid:[I\;7,0,0,7],channel:14}]}
server tick unfreeze
wait 40t
server execute unless data block 20 -63 30 links[0]
server execute unless data block 20 -63 50 links[0]
server execute if data block -2 -63 0 links[{channel:17}]
server execute if data block 100 319 0 links[{channel:17}]
server execute store result score a n run data get block 100 319 1 signals[14]
server execute if score a n matches -1234
server execute store result score b n run data get block 100 319 1 signals[0]
server execute if score b n matches -2147483648
server execute store result score c n run data get block 101 319 2 signals[14]
server execute if score c n matches 500
camera at 97.5,319.5,2.5 look 100,319.5,2.5
wait 40t
screenshot
camera reset
server setblock -2 -63 0 air destroy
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
