#!/bin/sh
# In-world cost check for the network search: 256 connectors in one snake network must tick in under 10 ms/t, also while 128 timers on networks of their own change output in between the receivers' ticks (each change once dropped the whole level's search results). Starts the client itself; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-perf # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-perf.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-perf" > /dev/null 2>&1

# Plate i lies at y=-60 on a 16x16 snake over x and z 16..31, its post linked (MULTI) to both neighbours' posts. Plate 0 is an Emitter, the rest are Readers.
SETUP=$(
printf '%s\n' 'create world int16stone-perf flat' 'server tp @p 8 -60 8' 'wait 40t' 'server scoreboard objectives add n dummy'
i=0
while [ $i -lt 256 ]; do
  r=$((i / 16)); c=$((i % 16)); [ $((r % 2)) -eq 1 ] && c=$((15 - c))
  x=$((16 + c)); z=$((16 + r))
  links=""
  [ $i -gt 0 ] && links="{uuid:[I\;1,0,0,$((i - 1))],channel:16}"
  [ $i -lt 255 ] && links="${links:+$links,}{uuid:[I\;1,0,0,$((i + 1))],channel:16}"
  post="ports:[{uuid:[I\;1,0,0,$i],links:[$links]}]"
  if [ $i -eq 0 ]; then printf '%s\n' "server setblock $x -60 $z int16stone:signal_emitter{signal:5,$post}"
  else printf '%s\n' "server setblock $x -60 $z int16stone:reader{$post}"; fi
  # every second plate is followed by a timer (periods 4 to 11) wired to its own decoder, so block entity ticks interleave
  if [ $((i % 2)) -eq 0 ]; then
    t=$((i / 2)); tx=$((16 + t % 8 * 6)); tz=$((60 + t / 8 * 2))
    printf '%s\n' "server setblock $tx -60 $tz int16stone:signal_timer[facing=east]{length:2,period:$((4 + t % 8)),ports:[{},{},{uuid:[I\;3,0,0,$((2 * t))],links:[{uuid:[I\;3,0,0,$((2 * t + 1))],channel:16}]}]}" \
      "server setblock $((tx + 2)) -60 $tz int16stone:signal_decoder{ports:[{uuid:[I\;3,0,0,$((2 * t + 1))],links:[{uuid:[I\;3,0,0,$((2 * t))],channel:16}]}]}"
  fi
  i=$((i + 1))
done
printf '%s\n' 'wait 20t' 'server execute store result score a n run data get block 16 -60 31 ports[0].signals[0]' 'server execute if score a n matches 5'
)
$B --timeout 300 "$(printf '%s' "$SETUP" | tr '\n' ';')" > build/inworld-perf.out 2>&1
R=$?
if [ $R -eq 0 ]; then
  $B --timeout 60 "perf 5s perf" > build/perf.out 2>&1
  cat build/perf.out
  # the readers' posts are the receivers that search the snake: block entity type int16stone:post
  MS=$(sed -n 's/.*int16stone:post \([0-9.]*\)ms\/t.*/\1/p' build/perf.out | head -1)
  awk -v m="$MS" 'BEGIN { exit !(m != "" && m < 10) }' || { echo "post cost '$MS' ms/t is not under 10"; R=1; }
fi
if [ $R -eq 0 ]; then
  $B --timeout 60 "server data merge block 16 -60 16 {signal:9};wait 10t;server execute store result score b n run data get block 16 -60 31 ports[0].signals[0];server execute if score b n matches 9" >> build/inworld-perf.out 2>&1
  R=$?
fi
if [ $R -eq 0 ]; then
  # An open timer gate screen must not send clicks; a decoder clocked by a timer must not send a packet per change. Timer A (x=40,z=50) stays at length 10, period 20; timer B (z=40) runs 2 on, 2 off into a decoder.
  U1='[I\;2,0,0,1]'; U2='[I\;2,0,0,2]'
  GUI=$(printf '%s\n' 'server setblock 40 -60 50 int16stone:signal_timer[facing=east]' \
    "server setblock 40 -60 40 int16stone:signal_timer[facing=east]{length:2,period:4,ports:[{},{},{uuid:$U1,links:[{uuid:$U2,channel:16}]}]}" \
    "server setblock 43 -60 40 int16stone:signal_decoder{ports:[{uuid:$U2,links:[{uuid:$U1,channel:16}]}]}" \
    'server scoreboard players set hi n 0' 'server scoreboard players set lo n 1')
  i=0
  while [ $i -lt 20 ]; do
    GUI=$(printf '%s\n%s\n%s\n%s' "$GUI" 'server execute store result score t n run data get block 43 -60 40 ports[0].signals[0]' \
      'server scoreboard players operation hi n > t n;server scoreboard players operation lo n < t n' 'wait 3t')
    i=$((i + 1))
  done
  GUI=$(printf '%s\n%s' "$GUI" 'server execute if score hi n matches 1;server execute if score lo n matches 0')
  $B --timeout 120 "$(printf '%s' "$GUI" | tr '\n' ';')" >> build/inworld-perf.out 2>&1
  R=$?
fi
if [ $R -eq 0 ]; then
  $B --timeout 60 "perf 3s timer" > build/perf-timer.out 2>&1
  cat build/perf-timer.out
  # each decoder changes its block once per timer edge (its POWER): about 770 changes a second for the 129 pairs here.
  # A post that also sent its signals would double that.
  CH=$(sed -n 's/.*change int16stone:signal_decoder \([0-9.]*\)\/s.*/\1/p' build/perf-timer.out | head -1)
  awk -v c="$CH" 'BEGIN { exit !(c != "" && c < 1000) }' || { echo "decoders changed '$CH' times a second: their posts sync"; R=1; }
fi
if [ $R -eq 0 ]; then
  $B --timeout 60 "server tp @p 38 -59 50;server item replace entity @p weapon.mainhand with minecraft:air;use 40,-60,50;wait 20t" >> build/inworld-perf.out 2>&1
  $B --timeout 60 "perf 3s gui" > build/perf-gui.out 2>&1
  cat build/perf-gui.out
  ! grep -q container_button_click build/perf-gui.out || { echo "an open timer screen sent button clicks"; R=1; }
  $B --timeout 60 "server execute if block 40 -60 50 int16stone:signal_timer{settings:[I\\;10,20,1]}" >> build/inworld-perf.out 2>&1 || R=1
fi
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld-perf.out
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
