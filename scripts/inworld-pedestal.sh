#!/bin/sh
# In-world check for the Sensor Pedestal (docs/plans/sensor-pedestal.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-pedestal" > /dev/null 2>&1

# Each row: pedestal x=0, sensor above it, a pedestal connector, a wire to a reader connector at x=6 (channel 0). Links by data merge under a freeze.
# z=0 optical sensor facing east at a stone 3 blocks away; z=10 resting gimbal, east face; z=20 nothing above the pedestal.
SCRIPT=$(cat <<'S'
create world int16stone-pedestal flat
server tp @p 3 -59 5
server scoreboard objectives add n dummy
server setblock 0 -60 0 int16stone:sensor_pedestal
server setblock 0 -59 0 simulated:optical_sensor[facing=east]
server setblock 3 -59 0 minecraft:stone
server setblock 1 -60 0 int16stone:connector[facing=east]
server setblock 6 -60 0 int16stone:reader
server setblock 6 -59 0 int16stone:connector[facing=up]
server setblock 0 -60 10 int16stone:sensor_pedestal
server setblock 0 -59 10 simulated:gimbal_sensor
server setblock 1 -60 10 int16stone:connector[facing=east]
server setblock 6 -60 10 int16stone:reader
server setblock 6 -59 10 int16stone:connector[facing=up]
server setblock 0 -60 20 int16stone:sensor_pedestal
server setblock 1 -60 20 int16stone:connector[facing=east]
server setblock 6 -60 20 int16stone:reader
server setblock 6 -59 20 int16stone:connector[facing=up]
server tick freeze
server data merge block 1 -60 0 {uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:0}]}
server data merge block 6 -59 0 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:0}]}
server data merge block 1 -60 10 {uuid:[I\;3,0,0,3],links:[{uuid:[I\;4,0,0,4],channel:0}]}
server data merge block 6 -59 10 {uuid:[I\;4,0,0,4],links:[{uuid:[I\;3,0,0,3],channel:0}]}
server data merge block 1 -60 20 {uuid:[I\;5,0,0,5],links:[{uuid:[I\;6,0,0,6],channel:0}]}
server data merge block 6 -59 20 {uuid:[I\;6,0,0,6],links:[{uuid:[I\;5,0,0,5],channel:0}]}
server tick unfreeze
wait 60t
server execute store result score a n run data get block 6 -59 0 signals[0]
server execute if score a n matches 16..
server execute store result score b n run data get block 6 -59 10 signals[0]
server execute if score b n matches -50..50
server execute store result score c n run data get block 6 -59 20 signals[0]
server execute if score c n matches -2147483648
S
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
