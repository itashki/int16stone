#!/bin/sh
# In-world check for the big wire reel stand: reel ownership NBT, the reel model and texture loading (clean log), and two screenshots in build/ for a human.
# Not covered (manual, needs an end on a moving Sable sub-level): the reel spin and the reeling sound.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-reel # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-reel.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-reel" > /dev/null 2>&1

# Up pair: A (10,-59,10) -> B (16,-59,10) on stone. Wall pair: C (10,-59,30) -> D (16,-59,30), facing north on stone at z=31.
SCRIPT=$(
printf '%s\n' 'create world int16stone-reel flat'
printf '%s\n' 'server setblock 10 -60 10 stone' 'server setblock 16 -60 10 stone' 'server setblock 10 -59 31 stone' 'server setblock 16 -59 31 stone'
printf '%s\n' 'server setblock 10 -59 10 int16stone:big_wire_connector' 'server setblock 16 -59 10 int16stone:big_wire_connector'
printf '%s\n' 'server setblock 10 -59 30 int16stone:big_wire_connector[facing=north]' 'server setblock 16 -59 30 int16stone:big_wire_connector[facing=north]'
printf '%s\n' 'server tp @p 13 -59 6' 'server give @p int16stone:big_wire_coil' 'select int16stone:big_wire_coil' 'wait 10t'
printf '%s\n' 'use 10,-59,10' 'wait 10t' 'camera at 13,-57,6 look 10,-58.5,10' 'wait 10t' screenshot
printf '%s\n' 'use 16,-59,10' 'wait 10t'
printf '%s\n' 'server tp @p 13 -59 26' 'wait 10t' 'use 10,-59,30' 'wait 5t' 'use 16,-59,30' 'wait 10t'
# the start end holds the reel, the far end does not
for A in '10 -59 10' '10 -59 30'; do printf '%s\n' "server execute if data block $A links[{reel:1b}]"; done
for A in '16 -59 10' '16 -59 30'; do printf '%s\n' "server execute if data block $A links[0]" "server execute unless data block $A links[{reel:1b}]"; done
printf '%s\n' 'camera at 13,-57,6 look 13,-58.5,10' 'wait 20t' screenshot 'camera at 13,-57,26 look 13,-58.5,30' 'wait 20t' screenshot
)
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld-reel.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-reel.out
grep -o '/[^ ]*screenshots/[^ ]*\.png' build/inworld-reel.out | while read -r f; do cp "$f" build/reel-"$(basename "$f")"; done # screenshots for a human
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
