#!/bin/sh
# In-world check for the signal gearbox (docs/plans/digital-gearbox-remake.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-gearbox # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-gearbox" > /dev/null 2>&1

# Row z=0: motor (16 RPM) -> shaft -> gearbox facing=east at x=2 -> output shaft x=3. Receiver connector on its north side face,
# red (14) wire to connector + emitter. Row z=10: facing=west gearbox x=8 at signal 100. Row z=20: motor feeds the output face of the gearbox x=22.
# Links are written by data merge under a freeze; facing points away from the base block.
SCRIPT=$(cat <<'S'
create world int16stone-gearbox flat
server tp @p 5 -59 5
server scoreboard objectives add n dummy
server setblock 0 -60 0 create:creative_motor[facing=east]
server setblock 1 -60 0 create:shaft[axis=x]
server setblock 2 -60 0 int16stone:signal_gearbox[facing=east]
server setblock 3 -60 0 create:shaft[axis=x]
server setblock 2 -60 -1 int16stone:connector[facing=north]
server setblock 5 -60 -3 int16stone:signal_emitter
server setblock 5 -59 -3 int16stone:connector[facing=up]
server setblock 10 -60 10 create:creative_motor[facing=west]
server setblock 9 -60 10 create:shaft[axis=x]
server setblock 8 -60 10 int16stone:signal_gearbox[facing=west]
server setblock 7 -60 10 create:shaft[axis=x]
server setblock 8 -60 9 int16stone:connector[facing=north]
server setblock 12 -60 6 int16stone:signal_emitter
server data merge block 12 -60 6 {signal:100}
server setblock 12 -59 6 int16stone:connector[facing=up]
server setblock 24 -60 20 create:creative_motor[facing=west]
server setblock 23 -60 20 create:shaft[axis=x]
server setblock 22 -60 20 int16stone:signal_gearbox[facing=east]
server setblock 21 -60 20 create:shaft[axis=x]
server tick freeze
server data merge block 2 -60 -1 {uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:14}]}
server data merge block 5 -59 -3 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:14}]}
server data merge block 8 -60 9 {uuid:[I\;3,0,0,3],links:[{uuid:[I\;4,0,0,4],channel:14}]}
server data merge block 12 -59 6 {uuid:[I\;4,0,0,4],links:[{uuid:[I\;3,0,0,3],channel:14}]}
server tick unfreeze
wait 60t
server execute store result score a n run data get block 1 -60 0 Speed
server execute if score a n matches 16
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches 0
server data merge block 5 -60 -3 {signal:100}
wait 40t
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches 100
server execute store result score a n run data get block 1 -60 0 Speed
server execute if score a n matches 16
server execute store result score b n run data get block 7 -60 10 Speed
server execute if score b n matches -100
server execute store result score c n run data get block 21 -60 20 Speed
server execute if score c n matches 0
camera at 2.5,-58.5,4.5 look 2.5,-59.5,0.5
wait 10t
screenshot
wait 7t
screenshot
camera reset
server data merge block 5 -60 -3 {signal:-100}
wait 40t
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches -100
server execute store result score a n run data get block 1 -60 0 Speed
server execute if score a n matches 16
server data merge block 5 -60 -3 {signal:300}
wait 40t
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches 256
server data merge block 5 -60 -3 {signal:-300}
wait 40t
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches -256
server data merge block 5 -60 -3 {signal:0}
wait 40t
server execute store result score a n run data get block 3 -60 0 Speed
server execute if score a n matches 0
server execute store result score a n run data get block 1 -60 0 Speed
server execute if score a n matches 16
S
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
