#!/bin/sh
# In-world check for the Punch Card (docs/plans/punch-cards.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-punchcard # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-punchcard.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-punchcard" > /dev/null 2>&1

C='SelectedItem.components."int16stone:circuit"'
# near X Z: stand 3 blocks north of the circuit at X,-60,Z
near() { printf 'server tp @p %s -59 %s\nwait 5t\n' "$1" "$(($2 - 3))"; }
# Circuits at z=10 (A, design and signs 5,4,3,2,1,0), z=30 (B, other signs, empty), z=50 (C, empty), z=70 (D, empty, for the dyed card).
SCRIPT=$(
printf '%s\n' 'create world int16stone-punchcard flat'
for z in 10 30 50 70; do printf 'server setblock 10 -60 %s int16stone:signal_circuit\n' "$z"; done
printf '%s\n' 'server data merge block 10 -60 10 {signs:[I\;5,4,3,2,1,0],nodes:[{kind:ADD,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},{from:0,to:-6,port:0,channel:3}]}' \
  'server data merge block 10 -60 30 {signs:[I\;2,3,4,5,0,1]}' 'wait 10t'
# an empty card saves A's design without its signs
printf '%s\n' 'server give @p int16stone:punch_card' 'select int16stone:punch_card'
near 10 10
printf '%s\n' 'use 10,-60,10' 'wait 5t' "server execute if data entity @p $C.nodes[{kind:ADD}]" "server execute unless data entity @p $C.signs"
# the filled card loads on B while sneaking: B gets A's nodes and keeps its own signs
near 10 30
printf '%s\n' 'use 10,-60,30 sneak' 'wait 5t' 'server execute if data block 10 -60 30 nodes[{kind:ADD}]' 'server execute if data block 10 -60 30 {signs:[I\;2,3,4,5,0,1]}'
# without sneaking the filled card does nothing on C
near 10 50
printf '%s\n' 'use 10,-60,50' 'wait 5t' 'server execute unless data block 10 -60 50 nodes[0]'
# a dyed card saves and loads too
printf '%s\n' 'server clear @p' 'server give @p int16stone:punch_card[minecraft:dyed_color={rgb:16711680}]' 'select int16stone:punch_card'
near 10 10
printf '%s\n' 'use 10,-60,10' 'wait 5t' "server execute if data entity @p $C.nodes[{kind:ADD}]" 'server execute if data entity @p SelectedItem.components."minecraft:dyed_color"'
near 10 70
printf '%s\n' 'use 10,-60,70 sneak' 'wait 5t' 'server execute if data block 10 -60 70 nodes[{kind:ADD}]'
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-punchcard.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-punchcard.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
