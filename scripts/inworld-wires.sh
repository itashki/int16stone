#!/bin/sh
# In-world check for wires that survive a schematic (open wires in ConnectorBlockEntity). Starts the client itself; exits non-zero on any failed check.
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
printf '%s\n' 'create world int16stone-wires flat'
printf '%s\n' 'server setblock 10 -60 10 int16stone:connector' 'server setblock 13 -60 10 int16stone:connector' 'server setblock 10 -60 30 int16stone:connector'
printf '%s\n' 'server tp @p 10 -59 7' 'wait 10t'
printf '%s\n' 'server data merge block 10 -60 10 {pending:[{x:3,y:0,z:0,channel:0}]}' 'server data merge block 13 -60 10 {pending:[{x:-3,y:0,z:0,channel:0}]}'
printf '%s\n' 'server data merge block 10 -60 30 {pending:[{x:3,y:0,z:0,channel:0}]}' 'wait 20t'
printf '%s\n' 'server execute unless data block 10 -60 10 pending[0]' 'server execute unless data block 13 -60 10 pending[0]'
printf '%s\n' 'server execute if data block 10 -60 10 links[0]' 'server execute if data block 13 -60 10 links[0]'
printf '%s\n' 'server execute if data block 10 -60 30 pending[0]' 'server execute unless data block 10 -60 30 links[0]'
# old ids still load: a block and a punch card component saved under aerostone: resolve to int16stone:
printf '%s\n' 'server setblock 20 -60 10 aerostone:reader' 'server execute if block 20 -60 10 int16stone:reader'
printf '%s\n' 'server give @p aerostone:punch_card[aerostone:circuit={signs:[I\;1,2,3,4,5,0]}]' 'server execute if data entity @p Inventory[{id:"int16stone:punch_card"}].components."int16stone:circuit"'
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-wires.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-wires.out
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
