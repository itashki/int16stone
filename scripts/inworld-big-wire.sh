#!/bin/sh
# In-world check for the big wire connector (docs/plans/big-wire-connector.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world aerostone-big-wire" > /dev/null 2>&1

# Bottom end (0,-64,0) and top end (100,319,0): centres ~396 apart. Both sit on a relay block in the second half.
SCRIPT=$(cat <<'S'
create world aerostone-big-wire flat
server tp @p 50 -60 5
server setblock 0 -64 0 aerostone:big_wire_connector[facing=east]
server fill 0 -63 0 1 -63 0 aerostone:wire_pipe[color=red]
server setblock 2 -64 0 aerostone:signal_emitter
server data merge block 2 -64 0 {signal:200}
server setblock 2 -63 0 aerostone:dispatcher_connector[facing=up]
server setblock 100 319 0 aerostone:big_wire_connector[facing=west]
server fill 100 318 0 101 318 0 aerostone:wire_pipe[color=red]
server setblock 102 318 0 aerostone:receiver_connector[facing=up]
server fill 99 319 0 98 319 0 aerostone:wire_pipe[color=blue]
server setblock 97 319 0 aerostone:receiver_connector[facing=up]
server setblock 100 319 -1 aerostone:multi_wire_pipe
server tick freeze
server data merge block 0 -64 0 {uuid:[I\;1,0,0,1],links:[{uuid:[I\;2,0,0,2],channel:16}]}
server data merge block 100 319 0 {uuid:[I\;2,0,0,2],links:[{uuid:[I\;1,0,0,1],channel:16}]}
server tick unfreeze
wait 40t
server execute if data block 0 -64 0 links[0]
server execute if data block 100 319 0 links[0]
server execute if data block 102 318 0 {signal:200}
server execute if data block 97 319 0 {signal:0}
server execute if block 100 319 -1 aerostone:multi_wire_pipe[south=true]
server setblock -1 -64 0 aerostone:signal_relay
server setblock -2 -64 0 aerostone:receiver_connector[facing=west]
server fill -2 -63 0 -3 -63 0 aerostone:wire_pipe[color=green]
server setblock -4 -64 0 aerostone:signal_emitter
server data merge block -4 -64 0 {signal:150}
server setblock -4 -63 0 aerostone:dispatcher_connector[facing=up]
server fill 100 319 1 100 319 2 aerostone:wire_pipe[color=green]
server setblock 100 319 3 aerostone:receiver_connector[facing=up]
server setblock 101 319 0 aerostone:signal_relay
server setblock 102 319 0 aerostone:dispatcher_connector[facing=east]
server fill 102 319 1 102 319 2 aerostone:wire_pipe[color=yellow]
server setblock 102 319 3 aerostone:receiver_connector[facing=up]
wait 20t
server execute if data block 100 319 3 {signal:150}
server execute if data block 102 319 3 {signal:200}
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
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log
