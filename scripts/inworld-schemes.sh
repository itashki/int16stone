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
# pc X Y Z FACING: a connector block
pc() { printf 'server setblock %s %s %s int16stone:connector[facing=%s]\n' "$1" "$2" "$3" "$4"; }
# is X Z V: the output of the gate at X,-60,Z must read V
is() { printf 'server execute store result score a n run data get block %s -60 %s output\nserver execute if score a n matches %s\n' "$1" "$2" "$3"; }

SCRIPT=$(
printf '%s\n' 'create world int16stone-schemes flat' 'server tp @p 25 -58 10' 'server scoreboard objectives add n dummy' 'server tick freeze'

# Full adder. Emitters: A at 20,-60,-4; B at 20,-60,14; carry-in at 30,-60,14. Each emitter has a connector on top.
printf '%s\n' 'server setblock 20 -60 -4 int16stone:signal_emitter' 'server setblock 20 -60 14 int16stone:signal_emitter' 'server setblock 30 -60 14 int16stone:signal_emitter'
pc 20 -59 -4 up; pc 20 -59 14 up; pc 30 -59 14 up
# G1 XOR(A,B) at 20,0; G2 XOR(G1,Cin) at 30,0 (sum); G3 AND(A,B) at 20,10; G4 AND(G1,Cin) at 30,10; G5 OR(G3,G4) at 40,5 (carry)
printf '%s\n' 'server setblock 20 -60 0 int16stone:signal_xor[facing=east]' 'server setblock 30 -60 0 int16stone:signal_xor[facing=east]' \
  'server setblock 20 -60 10 int16stone:signal_and[facing=east]' 'server setblock 30 -60 10 int16stone:signal_and[facing=east]' \
  'server setblock 40 -60 5 int16stone:signal_or[facing=east]'
pc 20 -60 -1 north; pc 20 -60 1 south
pc 30 -60 -1 north; pc 30 -60 1 south
pc 20 -60 9 north; pc 20 -60 11 south
pc 30 -60 9 north; pc 30 -60 11 south
pc 40 -60 4 north; pc 40 -60 6 south
printf '%s\n' 'server setblock 31 -60 7 stone'; pc 31 -59 7 up
pc 21 -60 0 east; pc 21 -60 10 east; pc 31 -60 10 east

# Divider. Timer at 60,-60,0 (default length 10, period 20) into a T flip-flop at 70,-60,0 through its back face.
printf '%s\n' 'server setblock 60 -60 0 int16stone:signal_timer[facing=east]' 'server setblock 70 -60 0 int16stone:signal_t_flip_flop[facing=east]'
pc 61 -60 0 east; pc 69 -60 0 west

# Wires (written under the freeze)
conn 20 -59 -4 201 "$(lk 211),$(lk 221)"
conn 20 -59 14 202 "$(lk 212),$(lk 222)"
conn 30 -59 14 302 "$(lk 312),$(lk 322)"
conn 20 -60 -1 211 "$(lk 201)"
conn 20 -60 1 212 "$(lk 202)"
conn 20 -60 9 221 "$(lk 201)"
conn 20 -60 11 222 "$(lk 202)"
conn 21 -60 0 213 "$(lk 311),$(lk 321)"
conn 30 -60 -1 311 "$(lk 213)"
conn 30 -60 1 312 "$(lk 302)"
conn 30 -60 9 321 "$(lk 213)"
conn 30 -60 11 322 "$(lk 302)"
conn 21 -60 10 231 "$(lk 999)"
conn 31 -60 10 323 "$(lk 402)"
conn 40 -60 4 401 "$(lk 999)"
conn 31 -59 7 999 "$(lk 231),$(lk 401)" # relay: 231 to 401 is 19.9 blocks, over the snap length
conn 40 -60 6 402 "$(lk 323)"
conn 61 -60 0 601 "$(lk 611)"
conn 69 -60 0 611 "$(lk 601)"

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
