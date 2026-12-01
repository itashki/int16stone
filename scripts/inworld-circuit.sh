#!/bin/sh
# In-world check for the Signal Circuit (docs/plans/signal-circuit.md). Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-circuit # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-circuit" > /dev/null 2>&1

# Helpers. The backslash in "I\;" keeps the final tr from splitting the NBT int array.
u() { printf '[I\;%s,0,0,%s]' "$1" "$1"; }
lk() { printf '{uuid:%s,channel:%s}' "$(u "$1")" "${2:-14}"; }
conn() { printf 'server data merge block %s %s %s {uuid:%s,links:[%s]}\n' "$1" "$2" "$3" "$(u "$4")" "$5"; }
# em X Z V ID: an emitter of value V at X,z with a connector (uuid ID) on top
em() {
  printf 'server setblock %s -60 %s int16stone:signal_emitter\n' "$1" "$2"
  test "$3" -eq 0 || printf 'server data merge block %s -60 %s {signal:%s}\n' "$1" "$2" "$3" # a merge that changes nothing is an error
  printf 'server setblock %s -59 %s int16stone:connector[facing=up]\n' "$1" "$2"
}
# sig X Y Z CH V: the connector at X Y Z reads V on channel CH
sig() { printf 'server execute store result score a n run data get block %s %s %s signals[%s]\nserver execute if score a n matches %s\n' "$1" "$2" "$3" "$4" "$5"; }
NONE=-2147483648
# Circuit A (z=10): default signs, face order down up north south west east = SPIRAL EYE CROWN KEY FLAME WAVE. North (CROWN) 7 and south (KEY) 5
# feed an ADD whose output goes to the WAVE terminal on channel 3 only, seen by a reader on the east face (and on the up face after a swap).
# Circuit B (z=30): west terminal to east terminal on "all"; up terminal back out of the up face on "all", with an emitter and a reader on that network.
# Circuit D (z=50): DIVIDE 5 / 0 must remove the block.
SCRIPT=$(
printf '%s\n' 'create world int16stone-circuit flat' 'server tp @p 20 -59 40' 'server scoreboard objectives add n dummy'
printf '%s\n' 'server setblock 10 -60 10 int16stone:signal_circuit' 'server setblock 10 -60 9 int16stone:connector[facing=north]' 'server setblock 10 -60 11 int16stone:connector[facing=south]' \
  'server setblock 11 -60 10 int16stone:connector[facing=east]' 'server setblock 13 -60 10 int16stone:reader' 'server setblock 12 -60 10 int16stone:connector[facing=west]' \
  'server setblock 10 -59 10 int16stone:connector[facing=up]' 'server setblock 10 -57 10 int16stone:reader' 'server setblock 10 -58 10 int16stone:connector[facing=down]'
em 10 5 7; em 10 15 5
printf '%s\n' 'server setblock 10 -60 30 int16stone:signal_circuit' 'server setblock 9 -60 30 int16stone:connector[facing=west]' \
  'server setblock 11 -60 30 int16stone:connector[facing=east]' 'server setblock 13 -60 30 int16stone:reader' 'server setblock 12 -60 30 int16stone:connector[facing=west]' \
  'server setblock 10 -59 30 int16stone:connector[facing=up]' 'server setblock 10 -60 36 int16stone:reader' 'server setblock 10 -59 36 int16stone:connector[facing=up]'
em 6 30 9; em 10 33 5
printf '%s\n' 'server setblock 10 -60 50 int16stone:signal_circuit' 'server setblock 10 -60 49 int16stone:connector[facing=north]' 'server setblock 10 -60 51 int16stone:connector[facing=south]'
em 10 45 5; em 10 55 0
# Circuit M (z=90): MODULO 5 % 0 must remove the block.
printf '%s\n' 'server setblock 10 -60 90 int16stone:signal_circuit' 'server setblock 10 -60 89 int16stone:connector[facing=north]' 'server setblock 10 -60 91 int16stone:connector[facing=south]'
em 10 85 5; em 10 95 0
# Circuit L (z=70): an SR latch, S from the north emitter, output on the WAVE face (channel 3) to a reader.
printf '%s\n' 'server setblock 10 -60 70 int16stone:signal_circuit' 'server setblock 10 -60 69 int16stone:connector[facing=north]' 'server setblock 11 -60 70 int16stone:connector[facing=east]' \
  'server setblock 12 -60 70 int16stone:connector[facing=west]' 'server setblock 13 -60 70 int16stone:reader'
em 10 65 1
# Circuit S (z=130): north and south both carry CROWN (emitters 7 and 4); the CROWN input passes on "all" to WAVE, which the west and east faces both carry, each with a reader.
printf '%s\n' 'server setblock 10 -60 130 int16stone:signal_circuit' 'server setblock 10 -60 129 int16stone:connector[facing=north]' 'server setblock 10 -60 131 int16stone:connector[facing=south]' \
  'server setblock 9 -60 130 int16stone:connector[facing=west]' 'server setblock 11 -60 130 int16stone:connector[facing=east]' \
  'server setblock 6 -60 130 int16stone:reader' 'server setblock 6 -59 130 int16stone:connector[facing=up]' 'server setblock 14 -60 130 int16stone:reader' 'server setblock 14 -59 130 int16stone:connector[facing=up]'
em 10 125 7; em 10 135 4
# Circuit T (z=110): a running TIMER, opened with an empty hand for the live editor smoke.
printf '%s\n' 'server setblock 10 -60 110 int16stone:signal_circuit'
printf '%s\n' 'server tick freeze'
conn 10 -60 9 1 "$(lk 2)"; conn 10 -59 5 2 "$(lk 1)"; conn 10 -60 11 3 "$(lk 4)"; conn 10 -59 15 4 "$(lk 3)"
conn 11 -60 10 5 "$(lk 6 16)"; conn 12 -60 10 6 "$(lk 5 16)"; conn 10 -59 10 7 "$(lk 8 16)"; conn 10 -58 10 8 "$(lk 7 16)"
conn 9 -60 30 21 "$(lk 22)"; conn 6 -59 30 22 "$(lk 21)"; conn 11 -60 30 23 "$(lk 24)"; conn 12 -60 30 24 "$(lk 23)"
conn 10 -59 30 25 "$(lk 26),$(lk 27)"; conn 10 -59 33 26 "$(lk 25)"; conn 10 -59 36 27 "$(lk 25)"
conn 10 -60 49 31 "$(lk 32)"; conn 10 -59 45 32 "$(lk 31)"; conn 10 -60 51 33 "$(lk 34)"; conn 10 -59 55 34 "$(lk 33)"
conn 10 -60 89 41 "$(lk 42)"; conn 10 -59 85 42 "$(lk 41)"; conn 10 -60 91 43 "$(lk 44)"; conn 10 -59 95 44 "$(lk 43)"
conn 10 -60 69 51 "$(lk 52)"; conn 10 -59 65 52 "$(lk 51)"; conn 11 -60 70 53 "$(lk 54 16)"; conn 12 -60 70 54 "$(lk 53 16)"
conn 10 -60 129 61 "$(lk 62)"; conn 10 -59 125 62 "$(lk 61)"; conn 10 -60 131 63 "$(lk 64)"; conn 10 -59 135 64 "$(lk 63)"
conn 9 -60 130 65 "$(lk 66)"; conn 6 -59 130 66 "$(lk 65)"; conn 11 -60 130 67 "$(lk 68)"; conn 14 -59 130 68 "$(lk 67)"
# inputs: terminal -3 = CROWN (north), -4 = KEY (south), -5 = FLAME (west), -6 = WAVE (east), -2 = EYE (up)
printf '%s\n' 'server data merge block 10 -60 10 {nodes:[{kind:ADD,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},{from:-4,to:0,port:1,channel:-1},{from:0,to:-6,port:0,channel:3}]}'
printf '%s\n' 'server data merge block 10 -60 30 {wires:[{from:-5,to:-6,port:0,channel:-1},{from:-2,to:-2,port:0,channel:-1}]}'
printf '%s\n' 'server data merge block 10 -60 70 {nodes:[{kind:SR_LATCH,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},{from:0,to:-6,port:0,channel:3}]}' \
  'server data merge block 10 -60 110 {nodes:[{kind:TIMER,x:0,y:0,value:0,length:10,period:20}],wires:[{from:0,to:-6,port:0,channel:3}]}'
printf '%s\n' 'server data merge block 10 -60 130 {signs:[I\;0,1,2,2,5,5],wires:[{from:-3,to:-6,port:0,channel:-1}]}'
printf '%s\n' 'server tick unfreeze' 'wait 40t'
# the sum 12 is on channel 3 of the WAVE face only
sig 12 -60 10 3 12
sig 12 -60 10 5 $NONE
sig 10 -58 10 3 $NONE
# swap the signs of the up and east faces: WAVE moves to the up face
printf '%s\n' 'server data merge block 10 -60 10 {signs:[I\;0,5,2,3,4,1]}' 'wait 20t'
sig 10 -58 10 3 12
sig 12 -60 10 3 $NONE
# terminal to terminal on all passes 9 through
sig 12 -60 30 14 9
# self-exclusion: the up face passes 5 back out; the outside emitter drops to 3 and the reader on that network follows
sig 10 -59 36 14 5
printf '%s\n' 'server data merge block 10 -60 33 {signal:3}' 'wait 20t'
sig 10 -59 36 14 3
# shared signs: both output faces show the larger emitter, and follow it down
sig 6 -59 130 14 7
sig 14 -59 130 14 7
printf '%s\n' 'server data merge block 10 -60 125 {signal:2}' 'wait 20t'
sig 6 -59 130 14 4
sig 14 -59 130 14 4
# 5 / 0 removes the block
printf '%s\n' 'server execute if block 10 -60 50 int16stone:signal_circuit' 'server tick freeze' \
  'server data merge block 10 -60 50 {nodes:[{kind:DIVIDE,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},{from:-4,to:0,port:1,channel:-1},{from:0,to:-6,port:0,channel:-1}]}' \
  'server tick unfreeze' 'wait 20t' 'server execute if block 10 -60 50 air'
# 5 % 0 removes the block
printf '%s\n' 'server execute if block 10 -60 90 int16stone:signal_circuit' 'server tick freeze' \
  'server data merge block 10 -60 90 {nodes:[{kind:MODULO,x:0,y:0,value:0}],wires:[{from:-3,to:0,port:0,channel:-1},{from:-4,to:0,port:1,channel:-1},{from:0,to:-6,port:0,channel:-1}]}' \
  'server tick unfreeze' 'wait 20t' 'server execute if block 10 -60 90 air'
# the latch is set by S = 1 and keeps 1 after the emitter drops to 0
sig 12 -60 70 3 1
printf '%s\n' 'server data merge block 10 -60 65 {signal:0}' 'wait 20t'
sig 12 -60 70 3 1
# restart: a disk round trip keeps the latch, its q and the ADD sum (the swapped signs put the sum on the up face)
printf '%s\n' 'leave' 'join world int16stone-circuit' 'wait 100t'
sig 12 -60 70 3 1
printf '%s\n' 'server execute store result score a n run data get block 10 -60 70 nodes[0].q' 'server execute if score a n matches 1'
sig 10 -58 10 3 12
# live editor smoke: open the timer circuit with an empty hand and look at it
printf '%s\n' 'wait 20t' 'server tp @p 10 -59 107' 'server item replace entity @p weapon.mainhand with minecraft:air' 'use 10,-60,110' 'wait 20t' screenshot screen
)
$B --timeout 400 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
if [ $R -eq 0 ]; then
  # The editor starts from the server's design: drag the first palette icon into the field of the open timer circuit; both nodes must reach the block.
  # The panel's corner comes from the Circuit tab button (w1) that `screen` listed: it sits at left+72, top+18; the first icon at left+16, top+174; the field's lower middle at left+160, top+130.
  XY=$(sed -n 's/.*w1:button "Circuit" @\([0-9]*\),\([0-9]*\),.*/\1 \2/p' build/inworld.out | tail -1)
  L=$(( ${XY% *} - 72 )); T=$(( ${XY#* } - 18 ))
  $B --timeout 60 "click w1;wait 5t;drag left $((L + 16)),$((T + 174)) $((L + 160)),$((T + 130)) 10t;wait 20t;server execute if data block 10 -60 110 nodes[{kind:TIMER}];server execute if data block 10 -60 110 nodes[{kind:ADD}]" >> build/inworld.out 2>&1
  R=$?
fi
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
