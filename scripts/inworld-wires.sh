#!/bin/sh
# In-world check for wires that survive a schematic (open wires in WireEnd). Starts the client itself; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-wires # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-wires.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-wires" > /dev/null 2>&1

# Connectors A (10,-60,10) and B (13,-60,10) hold reciprocal open wires: placing both links them.
# C (10,-60,30) holds an open wire to an empty spot: it must stay open.
SCRIPT=$(
printf '%s\n' 'create world int16stone-wires flat' 'server scoreboard objectives add n dummy'
printf '%s\n' 'server setblock 10 -60 10 int16stone:connector' 'server setblock 13 -60 10 int16stone:connector' 'server setblock 10 -60 30 int16stone:connector'
printf '%s\n' 'server tp @p 10 -59 7' 'wait 10t'
printf '%s\n' 'server data merge block 10 -60 10 {pending:[{x:3,y:0,z:0,channel:0}]}' 'server data merge block 13 -60 10 {pending:[{x:-3,y:0,z:0,channel:0}]}'
printf '%s\n' 'server data merge block 10 -60 30 {pending:[{x:3,y:0,z:0,channel:0}]}' 'wait 20t'
printf '%s\n' 'server execute unless data block 10 -60 10 pending[0]' 'server execute unless data block 13 -60 10 pending[0]'
printf '%s\n' 'server execute if data block 10 -60 10 links[0]' 'server execute if data block 13 -60 10 links[0]'
printf '%s\n' 'server execute if data block 10 -60 30 pending[0]' 'server execute unless data block 10 -60 30 links[0]'
# Matching pending 30 blocks apart on channel 0 is further than a hand-made wire reaches: both ends drop it, no link, no coil.
printf '%s\n' 'server forceload add 10 60' 'server setblock 10 -60 60 int16stone:connector' 'server setblock 40 -60 60 int16stone:connector' 'wait 5t'
printf '%s\n' 'server data merge block 10 -60 60 {pending:[{x:30,y:0,z:0,channel:0}]}' 'server data merge block 40 -60 60 {pending:[{x:-30,y:0,z:0,channel:0}]}' 'wait 20t'
printf '%s\n' 'server execute unless data block 10 -60 60 pending[0]' 'server execute unless data block 40 -60 60 pending[0]' 'server execute unless data block 10 -60 60 links[0]' 'server execute unless data block 40 -60 60 links[0]' 'server execute unless entity @e[type=item]'
# Channel 17 (big) needs big connectors at both ends: plain ones stay unlinked, Big Wire Connectors link.
printf '%s\n' 'server setblock 10 -60 80 int16stone:connector' 'server setblock 15 -60 80 int16stone:connector' 'server setblock 10 -60 90 int16stone:big_wire_connector' 'server setblock 15 -60 90 int16stone:big_wire_connector' 'wait 5t'
printf '%s\n' 'server data merge block 10 -60 80 {pending:[{x:5,y:0,z:0,channel:17}]}' 'server data merge block 15 -60 80 {pending:[{x:-5,y:0,z:0,channel:17}]}'
printf '%s\n' 'server data merge block 10 -60 90 {pending:[{x:5,y:0,z:0,channel:17}]}' 'server data merge block 15 -60 90 {pending:[{x:-5,y:0,z:0,channel:17}]}' 'wait 20t'
printf '%s\n' 'server execute unless data block 10 -60 80 links[0]' 'server execute unless data block 15 -60 80 links[0]' 'server execute if data block 10 -60 90 links[0]' 'server execute if data block 15 -60 90 links[0]'
# Big wires 390 blocks apart, the near end (x 10) holding the higher UUID. A cut with the far end loaded drops one coil at the near end.
printf '%s\n' 'server tp @p 12 -59 298' 'server forceload add 10 300' 'server forceload add 400 300' 'wait 10t'
printf '%s\n' 'server setblock 10 -60 300 int16stone:big_wire_connector' 'server setblock 400 -60 300 int16stone:big_wire_connector' 'server tick freeze'
printf '%s\n' 'server data merge block 10 -60 300 {uuid:[I\;9,0,0,9],links:[{uuid:[I\;8,0,0,8],channel:17,off:[I\;390,0,0]}]}' 'server data merge block 400 -60 300 {uuid:[I\;8,0,0,8],links:[{uuid:[I\;9,0,0,9],channel:17,off:[I\;-390,0,0]}]}' 'server tick unfreeze' 'wait 20t'
printf '%s\n' 'server setblock 10 -60 300 air destroy' 'wait 10t'
printf '%s\n' "server execute store result score c n if entity @e[type=item,nbt={Item:{id:'int16stone:big_wire_coil'}}]" 'server execute if score c n matches 1' "server execute if entity @e[type=item,x=10,y=-60,z=300,distance=..3,nbt={Item:{id:'int16stone:big_wire_coil'}}]" 'server execute unless data block 400 -60 300 links[0]' 'server kill @e[type=item]'
# The same pair with the far end absent: the cut drops nothing; the far end drops the coil once it loads and finds its link gone.
printf '%s\n' 'server forceload add 10 340' 'server forceload add 400 340' 'wait 10t' 'server setblock 10 -60 340 int16stone:big_wire_connector' 'server setblock 400 -60 340 int16stone:big_wire_connector' 'server tick freeze'
printf '%s\n' 'server data merge block 10 -60 340 {uuid:[I\;9,0,0,19],links:[{uuid:[I\;8,0,0,18],channel:17,off:[I\;390,0,0]}]}' 'server data merge block 400 -60 340 {uuid:[I\;8,0,0,18],links:[{uuid:[I\;9,0,0,19],channel:17,off:[I\;-390,0,0]}]}' 'server tick unfreeze' 'wait 20t'
printf '%s\n' 'server forceload remove 400 340' 'server tp @p 12 -59 338' 'wait 10t' 'leave' 'join world int16stone-wires' 'wait 100t'
printf '%s\n' 'server setblock 10 -60 340 air destroy' 'wait 10t' "server execute unless entity @e[type=item,nbt={Item:{id:'int16stone:big_wire_coil'}}]"
printf '%s\n' 'server setblock 10 -60 340 int16stone:big_wire_connector' 'server data merge block 10 -60 340 {uuid:[I\;9,0,0,19]}' 'server tp @p 398 -59 338' 'wait 60t'
printf '%s\n' 'server execute unless data block 400 -60 340 links[0]' "server execute store result score c n if entity @e[type=item,nbt={Item:{id:'int16stone:big_wire_coil'}}]" 'server execute if score c n matches 1'
# old ids still load: a block and a blueprint component saved under aerostone: resolve to int16stone:
printf '%s\n' 'server setblock 20 -60 10 aerostone:reader' 'server execute if block 20 -60 10 int16stone:reader'
printf '%s\n' 'server give @p aerostone:circuit_blueprint[aerostone:circuit={signs:[I\;1,2,3,4,5,0]}]' 'server execute if data entity @p Inventory[{id:"int16stone:circuit_blueprint"}].components."int16stone:circuit"'
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-wires.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-wires.out
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
