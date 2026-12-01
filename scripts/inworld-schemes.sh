#!/bin/sh
# In-world schemes built from signal blocks: a full adder (five gates, all 8 input rows checked) and a timer feeding a
# T flip-flop as a divider. Needs no dev client running; exits non-zero on any failed check.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-schemes # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient-schemes.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-schemes" > /dev/null 2>&1

# Helpers. The backslash in "I\;" keeps the final tr from splitting the NBT int array.
u() { printf '[I\;%s,0,0,%s]' "$1" "$1"; }
lk() { printf '{uuid:%s,channel:14}' "$(u "$1")"; }
# conn X Y Z ID LINKS: gives the connector at X Y Z its uuid and links (written under a freeze, as the other scripts do)
conn() { printf 'server data merge block %s %s %s {uuid:%s,links:[%s]}\n' "$1" "$2" "$3" "$(u "$4")" "$5"; }
# port ID LINKS: one entry of a plate's "ports" list (post index = port index: the inputs, then the output)
port() { printf '{uuid:%s,links:[%s]}' "$(u "$1")" "$2"; }
# ports X Z ENTRIES: writes the whole "ports" list of the plate at X,-60,Z
ports() { printf 'server data merge block %s -60 %s {ports:[%s]}\n' "$1" "$2" "$3"; }
# is X Z V: the output of the gate at X,-60,Z must read V
is() { printf 'server execute store result score a n run data get block %s -60 %s output\nserver execute if score a n matches %s\n' "$1" "$2" "$3"; }

SCRIPT=$(
printf '%s\n' 'create world int16stone-schemes flat' 'server tp @p 25 -58 10' 'server scoreboard objectives add n dummy' 'server tick freeze'

# Full adder. Emitters: A at 20,-60,-4; B at 20,-60,14; carry-in at 30,-60,14.
printf '%s\n' 'server setblock 20 -60 -4 int16stone:signal_emitter' 'server setblock 20 -60 14 int16stone:signal_emitter' 'server setblock 30 -60 14 int16stone:signal_emitter'
# G1 XOR(A,B) at 20,0; G2 XOR(G1,Cin) at 30,0 (sum); G3 AND(A,B) at 20,10; G4 AND(G1,Cin) at 30,10; G5 OR(G3,G4) at 40,5 (carry)
printf '%s\n' 'server setblock 20 -60 0 int16stone:signal_xor[facing=east]' 'server setblock 30 -60 0 int16stone:signal_xor[facing=east]' \
  'server setblock 20 -60 10 int16stone:signal_and[facing=east]' 'server setblock 30 -60 10 int16stone:signal_and[facing=east]' \
  'server setblock 40 -60 5 int16stone:signal_or[facing=east]'
# a relay connector on a stone between G3 and G5
printf '%s\n' 'server setblock 31 -60 7 stone' 'server setblock 31 -59 7 int16stone:connector[facing=up]'

# Divider. Timer at 60,-60,0 (default length 10, period 20) into the back post of a T flip-flop at 70,-60,0.
printf '%s\n' 'server setblock 60 -60 0 int16stone:signal_timer[facing=east]' 'server setblock 70 -60 0 int16stone:signal_t_flip_flop[facing=east]'

# Wires (written under the freeze). Post ids: 201, 202 and 302 the emitters; per gate its inputs A and B, then its output.
ports 20 -4 "$(port 201 "$(lk 211),$(lk 221)")"
ports 20 14 "$(port 202 "$(lk 212),$(lk 222)")"
ports 30 14 "$(port 302 "$(lk 312),$(lk 322)")"
ports 20 0 "$(port 211 "$(lk 201)"),$(port 212 "$(lk 202)"),$(port 213 "$(lk 311),$(lk 321)")"
ports 30 0 "$(port 311 "$(lk 213)"),$(port 312 "$(lk 302)"),{}"
ports 20 10 "$(port 221 "$(lk 201)"),$(port 222 "$(lk 202)"),$(port 231 "$(lk 999)")"
ports 30 10 "$(port 321 "$(lk 213)"),$(port 322 "$(lk 302)"),$(port 323 "$(lk 402)")"
ports 40 5 "$(port 401 "$(lk 999)"),$(port 402 "$(lk 323)"),{}"
conn 31 -59 7 999 "$(lk 231),$(lk 401)" # relay: G3's output to G5's input A is 19.3 blocks, over the snap length
ports 60 0 "{},{},$(port 601 "$(lk 611)")"
ports 70 0 "$(port 611 "$(lk 601)"),{}"

# Truth table: each row sets the three emitters (merging only the ones that change), gives the gates ten ticks, then reads
# sum = a^b^c and carry = (a&b)|(c&(a^b)) from the gates' own outputs.
pa=0; pb=0; pcv=0
for a in 0 1; do for b in 0 1; do for c in 0 1; do
  [ "$a" = "$pa" ] || printf 'server data merge block 20 -60 -4 {signal:%s}\n' "$a"
  [ "$b" = "$pb" ] || printf 'server data merge block 20 -60 14 {signal:%s}\n' "$b"
  [ "$c" = "$pcv" ] || printf 'server data merge block 30 -60 14 {signal:%s}\n' "$c"
  pa=$a; pb=$b; pcv=$c
  i=0; while [ $i -lt 10 ]; do printf '%s\n' 'server tick step 1' 'wait 2t'; i=$((i + 1)); done
  is 30 0 $(( a ^ b ^ c ))
  is 40 5 $(( (a & b) | (c & (a ^ b)) ))
done; done; done

# Divider: the T flip-flop must toggle at least twice in 50 ticks (each toggle is a timer rising edge)
printf '%s\n' 'server scoreboard players set chg n 0' 'server execute store result score prv n run data get block 70 -60 0 output'
i=0; while [ $i -lt 50 ]; do
  printf '%s\n' 'server tick step 1' 'wait 2t' 'server execute store result score cur n run data get block 70 -60 0 output' \
    'server scoreboard players operation d n = cur n' 'server scoreboard players operation d n -= prv n' 'server scoreboard players operation d n *= d n' \
    'server scoreboard players operation chg n += d n' 'server scoreboard players operation prv n = cur n'
  i=$((i + 1))
done
printf '%s\n' 'server execute if score chg n matches 2..'
)
$B --timeout 400 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/schemes.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/schemes.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
