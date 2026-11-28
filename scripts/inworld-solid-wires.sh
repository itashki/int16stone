#!/bin/sh
# In-world check for RedPower-style wires (docs/plans/redpower-wires.md); grown by each step. Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world aerostone-solid-wires" > /dev/null 2>&1
$B --timeout 60 "help" > build/blockpilot-help.txt 2>&1
for c in use place equip; do $B --timeout 60 "help $c" > build/blockpilot-help-$c.txt 2>&1; done

# A dispatcher on an emitter, wired by a multi pipe to a receiver.
SCRIPT=$(cat <<'S'
create world aerostone-solid-wires flat
server tp @p 3 -60 5
server setblock 2 -64 0 aerostone:signal_emitter
server data merge block 2 -64 0 {signal:200}
server setblock 2 -63 0 aerostone:dispatcher_connector[facing=up]
server fill 3 -63 0 4 -63 0 aerostone:multi_wire_pipe
server setblock 5 -63 0 aerostone:receiver_connector[facing=up]
wait 40t
server execute if block 3 -63 0 aerostone:multi_wire_pipe[west=true]
server execute if block 4 -63 0 aerostone:multi_wire_pipe[east=true]
server execute if data block 5 -63 0 {signal:200}
S
)
# Step 2: red 100 and blue 200 reach a Signal Relay by coloured pipes and a multi pipe; a dispatcher on that relay carries the channels on to receivers at z=13..15.
SCRIPT2=$(cat <<'S'
server setblock 0 -64 10 aerostone:signal_emitter
server data merge block 0 -64 10 {signal:100}
server setblock 0 -63 10 aerostone:dispatcher_connector[facing=up]
server setblock 1 -63 10 aerostone:wire_pipe[color=red]
server setblock 2 -64 10 stone
server setblock 2 -63 10 aerostone:relay_connector[facing=up]
server setblock 3 -63 10 aerostone:wire_pipe[color=blue]
server setblock 4 -64 10 aerostone:signal_emitter
server data merge block 4 -64 10 {signal:200}
server setblock 4 -63 10 aerostone:dispatcher_connector[facing=up]
server fill 2 -63 11 2 -63 12 aerostone:multi_wire_pipe
server setblock 2 -64 13 aerostone:signal_relay
server setblock 2 -63 13 aerostone:receiver_connector[facing=up]
server setblock 3 -64 13 aerostone:dispatcher_connector[facing=east]
server fill 4 -64 13 4 -63 13 aerostone:multi_wire_pipe
server setblock 5 -64 13 stone
server setblock 5 -63 13 aerostone:relay_connector[facing=up]
server setblock 6 -63 13 aerostone:wire_pipe[color=red]
server setblock 7 -64 13 stone
server setblock 7 -63 13 aerostone:receiver_connector[facing=up]
server setblock 5 -63 14 aerostone:wire_pipe[color=blue]
server setblock 5 -64 15 stone
server setblock 5 -63 15 aerostone:receiver_connector[facing=up]
server setblock 2 -64 14 aerostone:dispatcher_connector[facing=south]
server fill 2 -64 15 2 -63 15 aerostone:wire_pipe[color=red]
server setblock 2 -64 16 stone
server setblock 2 -63 16 aerostone:receiver_connector[facing=up]
wait 60t
server execute if data block 7 -63 13 {signal:100}
server execute if data block 5 -63 15 {signal:200}
server execute if data block 2 -63 16 {signal:100}
server setblock -1 -63 20 aerostone:multi_wire_pipe
server setblock 0 -63 20 aerostone:wire_pipe[color=red]
server setblock 1 -63 20 aerostone:wire_pipe[color=blue]
wait 5t
server execute if block 0 -63 20 aerostone:wire_pipe[east=false,west=false]
server setblock 20 -64 30 stone
server setblock 20 -63 30 aerostone:multi_surface_wire[down=true]
server setblock 20 -61 30 aerostone:signal_emitter
server data merge block 20 -61 30 {signal:150}
server setblock 20 -62 30 aerostone:dispatcher_connector[facing=down]
server setblock 21 -64 30 stone
server setblock 21 -63 30 aerostone:receiver_connector[facing=up]
server setblock 18 -63 30 stone
server setblock 19 -63 30 aerostone:receiver_connector[facing=east]
wait 60t
server execute if data block 21 -63 30 {signal:150}
server execute if data block 19 -63 30 {signal:150}
server setblock 30 -64 40 aerostone:signal_emitter
server data merge block 30 -64 40 {signal:90}
server setblock 30 -63 40 aerostone:dispatcher_connector[facing=up]
server fill 31 -63 40 32 -63 40 aerostone:wire_pipe[color=red]
server setblock 32 -62 40 aerostone:receiver_connector[facing=up]
wait 60t
server execute if block 32 -63 40 aerostone:wire_pipe[up=false]
server execute if data block 32 -62 40 {signal:90}
server setblock 32 -63 40 air
wait 5t
server execute if block 32 -62 40 air
server setblock 40 -63 50 aerostone:wire_pipe
server setblock 40 -62 50 aerostone:relay_connector[facing=up]
server setblock 41 -63 50 aerostone:relay_connector[facing=east]
server setblock 40 -64 50 aerostone:relay_connector[facing=down]
wait 5t
server execute if block 40 -62 50 aerostone:relay_connector[on_pipe=true]
server execute if block 41 -63 50 aerostone:relay_connector[on_pipe=true]
server execute if block 40 -64 50 aerostone:relay_connector[on_pipe=true]
camera at 44,-60,54 look 40,-63,50
wait 20t
screenshot
camera reset
server fill 51 -60 60 51 -58 60 stone
server setblock 47 -61 60 aerostone:signal_emitter
server data merge block 47 -61 60 {signal:120}
server setblock 47 -60 60 aerostone:dispatcher_connector[facing=up]
server fill 48 -60 60 49 -60 60 aerostone:surface_wire[down=true]
server setblock 50 -60 60 aerostone:surface_wire[down=true,east=true]
server setblock 50 -59 60 aerostone:surface_wire[down=false,east=true]
server setblock 50 -58 60 aerostone:receiver_connector[facing=west]
server fill 53 -60 20 55 -60 20 stone
server setblock 49 -61 20 aerostone:signal_emitter
server data merge block 49 -61 20 {signal:77}
server setblock 49 -60 20 aerostone:dispatcher_connector[facing=up]
server fill 50 -60 20 51 -60 20 aerostone:surface_wire[down=true]
server setblock 52 -60 20 aerostone:surface_wire[down=true,east=true]
server fill 53 -59 20 54 -59 20 aerostone:surface_wire[down=true]
server setblock 55 -59 20 aerostone:receiver_connector[facing=up]
wait 60t
server execute if block 50 -60 60 aerostone:surface_wire[down=true,east=true]
server execute if data block 50 -58 60 {signal:120}
server execute if data block 55 -59 20 {signal:77}
camera at 47,-57,63 look 50,-59,60
wait 20t
screenshot
camera at 50,-57,17 look 53,-59,20
wait 20t
screenshot
camera reset
server setblock 51 -60 60 air
wait 10t
server execute if block 50 -60 60 aerostone:surface_wire[down=true,east=false]
server execute if entity @e[type=item,x=50,y=-60,z=60,distance=..4]
server execute unless entity @e[type=item,x=50,y=-60,z=60,distance=..4,nbt={Item:{count:2}}]
server setblock 52 -60 20 air destroy
server execute if entity @e[type=item,x=52,y=-60,z=20,distance=..4,nbt={Item:{count:2}}]
server fill 41 -60 25 41 -60 30 stone
server setblock 40 -60 25 aerostone:surface_wire[color=red]
server setblock 40 -60 30 aerostone:surface_wire[color=blue]
server tp @p 38 -60 27
server give @p aerostone:surface_wire[minecraft:block_state={color:red}] 2
?select aerostone:surface_wire
?use 40,-60,30 at 0.5,0.05,0.5
?use 40,-60,25 at 0.5,0.05,0.5
wait 10t
server execute if block 40 -60 30 aerostone:surface_wire[color=blue,east=false]
server execute if block 40 -60 25 aerostone:surface_wire[color=red,down=true,east=true]
server setblock 80 -64 100 aerostone:signal_emitter
server data merge block 80 -64 100 {signal:90}
server setblock 80 -63 100 aerostone:dispatcher_connector[facing=up]
server fill 81 -63 100 83 -63 100 aerostone:wire_pipe
server setblock 84 -63 100 aerostone:receiver_connector[facing=up]
server setblock 80 -64 102 aerostone:signal_emitter
server data merge block 80 -64 102 {signal:90}
server setblock 80 -63 102 aerostone:dispatcher_connector[facing=up]
server fill 81 -63 102 83 -63 102 aerostone:surface_wire[down=true]
server setblock 84 -63 102 aerostone:receiver_connector[facing=up]
server fill 80 -61 106 81 -60 106 stone
server setblock 80 -60 106 aerostone:signal_emitter
server data merge block 80 -60 106 {signal:70}
server setblock 80 -59 106 aerostone:dispatcher_connector[facing=up]
server setblock 81 -59 106 aerostone:surface_wire[down=true]
server setblock 82 -60 106 aerostone:surface_wire[down=false,west=true]
server setblock 82 -61 106 aerostone:receiver_connector[facing=east]
wait 60t
server execute if data block 84 -63 100 {signal:90}
server execute if data block 84 -63 102 {signal:90}
server execute if data block 82 -61 106 {signal:70}
server data merge block 82 -63 100 {cut:32}
server data merge block 82 -63 102 {cut:32}
server data merge block 81 -59 106 {cut:32}
wait 20t
server execute if block 82 -63 100 aerostone:wire_pipe[east=false]
server execute if block 83 -63 100 aerostone:wire_pipe[west=false]
server execute unless data block 84 -63 100 {signal:90}
server execute unless data block 84 -63 102 {signal:90}
server execute unless data block 82 -61 106 {signal:70}
server data merge block 82 -63 100 {cut:0}
server data merge block 82 -63 102 {cut:0}
server data merge block 81 -59 106 {cut:0}
server data merge block 83 -63 100 {cut:16}
server data merge block 83 -63 102 {cut:16}
server data merge block 82 -60 106 {cut:2}
wait 20t
server execute if block 82 -63 100 aerostone:wire_pipe[east=false]
server execute unless data block 84 -63 100 {signal:90}
server execute unless data block 84 -63 102 {signal:90}
server execute unless data block 82 -61 106 {signal:70}
server data merge block 83 -63 100 {cut:0}
server data merge block 83 -63 102 {cut:0}
server data merge block 82 -60 106 {cut:0}
wait 20t
server execute if block 82 -63 100 aerostone:wire_pipe[east=true]
server execute if data block 84 -63 100 {signal:90}
server execute if data block 84 -63 102 {signal:90}
server execute if data block 82 -61 106 {signal:70}
server fill 82 -62 99 83 -61 104 air
server tp @p 83.9 -60 98.5
server give @p aerostone:wire_cutter
?select aerostone:wire_cutter
?use 82,-63,100 at 0.85,0.65,0.5
wait 40t
server execute if block 82 -63 100 aerostone:wire_pipe[east=false]
server execute unless data block 84 -63 100 {signal:90}
?use 82,-63,100 at 0.6875,0.5,0.5
wait 40t
server execute if block 82 -63 100 aerostone:wire_pipe[east=true]
server execute if data block 84 -63 100 {signal:90}
server tp @p 83.9 -62 103.5
?use 82,-63,102 at 0.85,0.12,0.5
wait 40t
server execute unless data block 84 -63 102 {signal:90}
?use 82,-63,102 at 0.85,0.12,0.5
wait 40t
server execute if data block 84 -63 102 {signal:90}
S
)
# Step 10 (last cases of SCRIPT2): the Wire Cutter cuts and rejoins one pipe side and one surface side.
# Step 9 (last cases of SCRIPT2): cuts by data merge stop a pipe run, a surface run and an outside corner, and clearing them restores the signal.
# Step 8: several faces in one cell. Signal runs round an inside corner (floor and wall in cell 50 -60 60, then up the wall to a receiver) and up a step (wall wire plus outside corner), a lost face drops one item. (the last cases of SCRIPT2); a held red wire item joins a red cell but not a blue one
# Step 6 (last SCRIPT2 case): connectors on the top, side and underside of a pipe show a foot.
# Step 4 (last cases of SCRIPT2): a floor wire carries a dispatcher hanging in front of it to floor and wall receivers.
SCRIPT="$SCRIPT;$(printf '%s' "$SCRIPT2" | tr '\n' ';')"
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log
