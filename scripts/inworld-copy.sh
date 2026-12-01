#!/bin/sh
# In-world check that a copied connector never disturbs its original (ConnectorIndex shadows). Starts the client itself; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-copy # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-copy.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-copy" > /dev/null 2>&1

# An Emitter {signal:7} at 4 -60 40 (post A) and a Reader at 7 -60 40 (post B), one red wire; links are written under a freeze.
SCRIPT=$(cat <<'S'
create world int16stone-copy flat
server tp @p 6 -59 55
server scoreboard objectives add n dummy
server setblock 4 -60 40 int16stone:signal_emitter
server setblock 7 -60 40 int16stone:reader
server tick freeze
server data merge block 4 -60 40 {signal:7,ports:[{uuid:[I\;50,0,0,1],links:[{uuid:[I\;50,0,0,2],channel:14,off:[I\;3,0,0]}]}]}
server data merge block 7 -60 40 {ports:[{uuid:[I\;50,0,0,2],links:[{uuid:[I\;50,0,0,1],channel:14,off:[I\;-3,0,0]}]}]}
server tick unfreeze
wait 20t
server execute store result score a n run data get block 7 -60 40 ports[0].signals[14]
server execute if score a n matches 7
server clone 4 -60 40 4 -60 40 4 -60 70
wait 60t
server execute store result score a n run data get block 7 -60 40 ports[0].signals[14]
server execute if score a n matches 7
server execute if data block 4 -60 40 ports[0].links[0]
server execute unless data block 4 -60 40 ports[0].links[1]
server execute if data block 7 -60 40 ports[0].links[0]
server execute unless data block 7 -60 40 ports[0].links[1]
server execute unless entity @e[type=item]
server execute if block 4 -60 70 int16stone:signal_emitter
server execute unless data block 4 -60 70 ports[{uuid:[I\;50,0,0,1]}]
server execute unless data block 4 -60 70 ports[0].links[0]
server setblock 4 -60 70 air
wait 10t
server execute unless entity @e[type=item]
server execute store result score a n run data get block 7 -60 40 ports[0].signals[14]
server execute if score a n matches 7
server clone 4 -60 40 7 -60 40 4 -60 80
wait 80t
server execute if data block 7 -60 80 ports[0].links[0]
server execute unless data block 7 -60 80 ports[0].links[1]
server execute store result score b n run data get block 7 -60 80 ports[0].signals[14]
server execute if score b n matches 7
server execute store result score a n run data get block 7 -60 40 ports[0].signals[14]
server execute if score a n matches 7
server execute if data block 4 -60 40 ports[{uuid:[I\;50,0,0,1]}]
server execute if data block 7 -60 40 ports[{uuid:[I\;50,0,0,2]}]
server execute if data block 4 -60 40 ports[0].links[0]
server execute unless data block 4 -60 40 ports[0].links[1]
server execute unless entity @e[type=item]
S
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-copy.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-copy.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
