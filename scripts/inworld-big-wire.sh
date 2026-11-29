#!/bin/sh
# In-world check for the big wire connector (docs/plans/big-wire-connector.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/aerostone-big-wire # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world aerostone-big-wire" > /dev/null 2>&1

# Bottom end (0,-64,0) and top end (100,319,0): centres ~396 apart. Both sit on a relay block. Coils are red (14), written by data merge under a freeze.
# Signal path: far receiver, coil, far dispatcher, relay hop, far big, big link, near big, relay hop, near receiver, coil, near dispatcher on the emitter.
SCRIPT=$(cat <<'S'
create world aerostone-big-wire flat
server tp @p 50 -60 5
server setblock -1 -64 0 aerostone:signal_relay
server setblock 0 -64 0 aerostone:big_wire_connector[facing=east]
server setblock -2 -64 0 aerostone:receiver_connector[facing=west]
server setblock -4 -64 0 aerostone:signal_emitter
server data merge block -4 -64 0 {signal:200}
server setblock -4 -63 0 aerostone:dispatcher_connector[facing=up]
server setblock 101 319 0 aerostone:signal_relay
server setblock 100 319 0 aerostone:big_wire_connector[facing=west]
server setblock 102 319 0 aerostone:dispatcher_connector[facing=east]
server setblock 102 318 2 minecraft:stone
server setblock 102 319 2 aerostone:receiver_connector[facing=up]
server tick freeze
server data merge block 0 -64 0 {uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:16}]}
server data merge block 100 319 0 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:16}]}
server data merge block -4 -63 0 {uuid:[I\;3,0,0,3],links:[{uuid:[I\;4,0,0,4],channel:14}]}
server data merge block -2 -64 0 {uuid:[I\;4,0,0,4],links:[{uuid:[I\;3,0,0,3],channel:14}]}
server data merge block 102 319 0 {uuid:[I\;5,0,0,5],links:[{uuid:[I\;6,0,0,6],channel:14}]}
server data merge block 102 319 2 {uuid:[I\;6,0,0,6],links:[{uuid:[I\;5,0,0,5],channel:14}]}
server tick unfreeze
wait 40t
server execute if data block 0 -64 0 links[0]
server execute if data block 100 319 0 links[0]
server execute if data block 102 319 2 {signal:200}
camera at 95,325,-8 look 50,120,0
wait 40t
screenshot
camera reset
server scoreboard objectives add n dummy
server setblock 0 -64 0 air destroy
wait 10t
server execute store result score c n if entity @e[type=item,nbt={Item:{id:'aerostone:big_wire_coil',count:1}}]
server execute if score c n matches 1
server execute unless data block 100 319 0 links[0]
S
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an aerostone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "aerostone:|com\.aerostone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
