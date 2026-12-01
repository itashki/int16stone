#!/bin/sh
# In-world check for the signal gates (docs/plans/signal-gates.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-gates # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-gates" > /dev/null 2>&1

# Script helpers. The backslash in "I\;" keeps the final tr from splitting the NBT int array.
u() { printf '[I\;%s,0,0,%s]' "$1" "$1"; }
lk() { printf '{uuid:%s,channel:%s}' "$(u "$1")" "${2:-14}"; }
# conn X Y Z ID LINKS: gives the connector at X Y Z its uuid and links (written under a freeze, as the other scripts do)
conn() { printf 'server data merge block %s %s %s {uuid:%s,links:[%s]}\n' "$1" "$2" "$3" "$(u "$4")" "$5"; }
# gate K OP A B: gate OP facing east at x=10, z=10*K. Input A (north) comes from an emitter of value A, input B (south) from one of value B.
gate() {
  z=$(($1 * 10))
  printf 'server setblock 10 -60 %s int16stone:signal_%s[facing=east]\n' "$z" "$2"
  printf 'server setblock 10 -60 %s int16stone:signal_emitter\n' $((z - 4))
  test "$3" -eq 0 || printf 'server data merge block 10 -60 %s {signal:%s}\n' $((z - 4)) "$3" # a merge that changes nothing is an error
  printf 'server setblock 10 -59 %s int16stone:connector[facing=up]\nserver setblock 10 -60 %s int16stone:connector[facing=north]\n' $((z - 4)) $((z - 1))
  printf 'server setblock 10 -60 %s int16stone:signal_emitter\n' $((z + 4))
  test "$4" -eq 0 || printf 'server data merge block 10 -60 %s {signal:%s}\n' $((z + 4)) "$4"
  printf 'server setblock 10 -59 %s int16stone:connector[facing=up]\nserver setblock 10 -60 %s int16stone:connector[facing=south]\n' $((z + 4)) $((z + 1))
}
# wires K CA CB: red-by-default wires from the two emitters of gate K to its inputs (connector ids 100K+1..4), on channels CA and CB
wires() {
  z=$(($1 * 10)); n=$(($1 * 100))
  conn 10 -59 $((z - 4)) $((n + 1)) "$(lk $((n + 2)) "$2")"
  conn 10 -60 $((z - 1)) $((n + 2)) "$(lk $((n + 1)) "$2")"
  conn 10 -59 $((z + 4)) $((n + 3)) "$(lk $((n + 4)) "$3")"
  conn 10 -60 $((z + 1)) $((n + 4)) "$(lk $((n + 3)) "$3")"
}
# is X Z V: the output of the gate at X, row Z must read V (the first gate of a row is at x=10)
is() { printf 'server execute store result score a n run data get block %s -60 %s output\nserver execute if score a n matches %s\n' "$1" "$2" "$3"; }
# set Z V: emitter value V on the north (A) emitter of row Z/10; setb does the south one
seta() { printf 'server data merge block 10 -60 %s {signal:%s}\n' $(($1 - 4)) "$2"; }
setb() { printf 'server data merge block 10 -60 %s {signal:%s}\n' $(($1 + 4)) "$2"; }
# sample the NOT gate's output into the change and double-change (bad) counters
nsample() {
  printf '%s\n' 'server execute store result score cur n run data get block 10 -60 50 output' \
    'server scoreboard players operation d1 n = cur n' 'server scoreboard players operation d1 n -= p1 n' 'server scoreboard players operation d1 n *= d1 n' \
    'server scoreboard players operation chg n += d1 n' 'server scoreboard players operation d2 n = p1 n' 'server scoreboard players operation d2 n -= p2 n' \
    'server scoreboard players operation d2 n *= d2 n' 'server scoreboard players operation d1 n *= d2 n' 'server scoreboard players operation bad n += d1 n' \
    'server scoreboard players operation p2 n = p1 n' 'server scoreboard players operation p1 n = cur n'
}
# tsample: fold the timer's output into the high and low marks
tsample() {
  printf '%s\n' 'server execute store result score t n run data get block 10 -60 70 output' \
    'server scoreboard players operation hi n > t n' 'server scoreboard players operation lo n < t n'
}

# Rows (z = 10*row): 0 ADD(7,5) -> MULTIPLY(x=14) with emitter 3; 1 ADD 30000+30000; 2 DIVIDE 5/0; 3 AND 0,5; 4 OR 0,5;
# 5 NOT wired output to input plus an emitter; 6 ADD with wires on channels 3 and 5; 7 TIMER; 8 SR latch. Gallery of every gate at x=30.
GATES="add subtract multiply divide modulo and or xor not nor nand equal implies greater greater_equal less less_equal not_equal bit_and bit_or bit_xor bit_not shift_left shift_right sr_latch d_flip_flop t_flip_flop timer random"
SCRIPT=$(
printf '%s\n' 'create world int16stone-gates flat' 'server tp @p 20 -59 40' 'server scoreboard objectives add n dummy'
gate 0 add 0 0
printf '%s\n' 'server setblock 11 -60 0 int16stone:connector[facing=east]' 'server setblock 14 -60 0 int16stone:signal_multiply[facing=east]' \
  'server setblock 14 -60 -1 int16stone:connector[facing=north]' 'server setblock 14 -60 1 int16stone:connector[facing=south]' \
  'server setblock 14 -60 4 int16stone:signal_emitter' 'server data merge block 14 -60 4 {signal:3}' 'server setblock 14 -59 4 int16stone:connector[facing=up]'
gate 1 add 30000 30000
gate 2 divide 5 0
gate 3 and 0 5
gate 4 or 0 5
printf '%s\n' 'server setblock 10 -60 50 int16stone:signal_not[facing=east]' 'server setblock 11 -60 50 int16stone:connector[facing=east]' \
  'server setblock 9 -60 50 int16stone:connector[facing=west]' 'server setblock 9 -60 46 int16stone:signal_emitter' 'server setblock 9 -59 46 int16stone:connector[facing=up]'
gate 6 add 9 4
printf '%s\n' 'server setblock 10 -60 70 int16stone:signal_timer[facing=east]'
gate 8 sr_latch 0 0
i=0
for g in $GATES; do printf 'server setblock 30 -60 %s int16stone:signal_%s[facing=east]\n' $i "$g"; i=$((i + 1)); done
printf 'server setblock 30 -60 %s int16stone:signal_gate\n' $i
printf '%s\n' 'server tick freeze'
for k in 0 1 2 3 4 8; do wires $k 14 14; done
wires 6 3 5
conn 11 -60 0 5 "$(lk 6)"
conn 14 -60 -1 6 "$(lk 5)"
conn 14 -59 4 7 "$(lk 8)"
conn 14 -60 1 8 "$(lk 7)"
conn 9 -60 50 501 "$(lk 502),$(lk 503)"
conn 11 -60 50 502 "$(lk 501)"
conn 9 -59 46 503 "$(lk 501)"
printf '%s\n' 'server tick unfreeze' 'wait 40t'
# chain: both emitters change, one server tick later 7 + 5 = 12, times 3 = 36
printf '%s\n' 'server tick freeze'
seta 0 7; setb 0 5
printf '%s\n' 'server tick step 1' 'wait 5t'
is 14 0 36
printf '%s\n' 'server tick unfreeze' 'wait 10t'
is 10 10 32767
printf '%s\n' 'server execute if block 10 -60 20 air' # DIVIDE 5 / 0 explodes
is 10 30 0
is 10 40 5
# channels: A rides channel 3, B channel 5; reading only channel 5 for A leaves A without a signal (counts 0)
is 10 60 13
printf '%s\n' 'server data merge block 10 -60 60 {channels:[I\;5,-1,-1]}' 'wait 10t'
is 10 60 4
printf '%s\n' 'server data merge block 10 -60 60 {channels:[I\;3,5,-1]}' 'wait 10t'
is 10 60 13
# timer (length 10, period 20) is seen both high and low
printf '%s\n' 'server scoreboard players set hi n 0' 'server scoreboard players set lo n 1'
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do tsample; printf '%s\n' 'wait 3t'; done
printf '%s\n' 'server execute if score hi n matches 1' 'server execute if score lo n matches 0'
# SR latch: set, hold, reset, hold, reset wins, set again once R drops
seta 80 1; printf '%s\n' 'wait 10t'; is 10 80 1
seta 80 0; printf '%s\n' 'wait 10t'; is 10 80 1
setb 80 1; printf '%s\n' 'wait 10t'; is 10 80 0
setb 80 0; printf '%s\n' 'wait 10t'; is 10 80 0
seta 80 1; setb 80 1; printf '%s\n' 'wait 10t'; is 10 80 0
setb 80 0; printf '%s\n' 'wait 10t'; is 10 80 1
# NOT in a loop: stepped one server tick at a time, the output toggles and never changes in two ticks running
printf '%s\n' 'server tick freeze' 'server scoreboard players set chg n 0' 'server scoreboard players set bad n 0'
printf '%s\n' 'server execute store result score p1 n run data get block 10 -60 50 output' 'server scoreboard players operation p2 n = p1 n'
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do printf '%s\n' 'server tick step 1' 'wait 3t'; nsample; done
printf '%s\n' 'server execute if score bad n matches 0' 'server execute if score chg n matches 2..' 'server tick unfreeze'
# gallery: the front-top and back of six blocks at a time (the Empty Gate is the last)
for z in 0 6 12 18 24; do
  c=$((z + 3))
  printf '%s\n' "camera at 35,-57,$c.5 look 30,-59.7,$c.5" 'wait 20t' screenshot "camera at 25,-57,$c.5 look 30,-59.7,$c.5" 'wait 20t' screenshot
done
printf '%s\n' 'camera reset'
)
$B --timeout 400 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
