#!/bin/sh
# In-world check for the wrench (docs/plans/wrench-rotate-pickup.md): placement facing, rotation, empty-hand GUI, sneak pickup, circuit state.
# Needs no dev client running; exits non-zero on any failed check. Runs in survival.
B=run/blockpilot/blockpilot
cd "$(dirname "$0")/.." || exit 1
mkdir -p build
touch build/smoke-start
rm -rf run/config/jei/world/local/int16stone-wrench # stale JEI history of a deleted world names removed items
nix develop -c timeout 540 ./gradlew runClient > build/runclient.out 2>&1 &
G=$!
$B --wait-ready 300 "delete world int16stone-wrench" > /dev/null 2>&1

# The backslash in "I\;" keeps the final tr from splitting the NBT int array.
u() { printf '[I\;%s,0,0,%s]' "$1" "$1"; }
lk() { printf '{uuid:%s,channel:14}' "$(u "$1")"; }
conn() { printf 'server data merge block %s %s %s {uuid:%s,links:[%s]}\n' "$1" "$2" "$3" "$(u "$4")" "$5"; }
# hold ITEM: a fresh stack of ITEM in the main hand
hold() { printf '%s\n' "server give @p $1" "select $1"; }
# put ITEM X Z DX YAW: place ITEM on the floor at X,Z from a player standing DX blocks east of it, turned to YAW
put() { hold "$1"; printf '%s\n' "server tp @p $(($2 + $4)) -60 $3.5 $5 0" "use $2,-61,$3"; }
# count ITEM N: the inventory holds exactly N of ITEM
count() { printf 'server execute store result score a n run clear @p %s 0\nserver execute if score a n matches %s\n' "$1" "$2"; }
# link: a gate at 10,-60,Z with a connector on its north face, wired to an emitter connector 4 blocks north (ids 1 and 2)
link() {
  printf '%s\n' "server setblock 10 -60 $1 int16stone:signal_add[facing=east]" "server setblock 10 -60 $(($1 - 1)) int16stone:connector[facing=north]" \
    "server setblock 10 -60 $(($1 - 4)) int16stone:signal_emitter" "server setblock 10 -59 $(($1 - 4)) int16stone:connector[facing=up]" 'server tick freeze'
  conn 10 -60 $(($1 - 1)) 1 "$(lk 2)"; conn 10 -59 $(($1 - 4)) 2 "$(lk 1)"
  printf '%s\n' 'server tick unfreeze' 'wait 10t'
}
# picked Z: the cell is empty, no item entity lies around, and the inventory has the gate, the connector and one coil
picked() {
  printf '%s\n' "server execute if block 10 -60 $1 air" 'server execute unless entity @e[type=item]'
  count int16stone:signal_add 1; count int16stone:connector 1; count int16stone:red_wire_coil 1
}

SCRIPT=$(
printf '%s\n' 'create world int16stone-wrench flat' 'server gamemode survival @p' 'server scoreboard objectives add n dummy'
# placement: two player positions and yaws give two facings
put int16stone:signal_add 10 0 2 90;  printf '%s\n' 'wait 5t' 'server execute if block 10 -60 0 int16stone:signal_add[facing=west]'
put int16stone:signal_add 10 6 -2 -90; printf '%s\n' 'wait 5t' 'server execute if block 10 -60 6 int16stone:signal_add[facing=east]'
put int16stone:signal_gearbox 10 12 2 90;  printf '%s\n' 'wait 5t' 'server execute if block 10 -60 12 int16stone:signal_gearbox[facing=east]'
put int16stone:signal_gearbox 10 18 -2 -90; printf '%s\n' 'wait 5t' 'server execute if block 10 -60 18 int16stone:signal_gearbox[facing=west]'
# rotate: a gate adding 7 and 5 puts 12 on a wire from its output connector to a far connector; one wrench turn clockwise (east to south) leaves that network without the value
printf '%s\n' 'server setblock 10 -60 30 int16stone:signal_add[facing=east]' 'server setblock 11 -60 30 int16stone:connector[facing=east]' 'server setblock 14 -60 30 int16stone:signal_add[facing=east]' 'server setblock 14 -60 29 int16stone:connector[facing=north]' \
  'server setblock 10 -60 26 int16stone:signal_emitter' 'server data merge block 10 -60 26 {signal:7}' 'server setblock 10 -59 26 int16stone:connector[facing=up]' 'server setblock 10 -60 29 int16stone:connector[facing=north]' \
  'server setblock 10 -60 34 int16stone:signal_emitter' 'server data merge block 10 -60 34 {signal:5}' 'server setblock 10 -59 34 int16stone:connector[facing=up]' 'server setblock 10 -60 31 int16stone:connector[facing=south]' 'server tick freeze'
conn 10 -59 26 11 "$(lk 12)"; conn 10 -60 29 12 "$(lk 11)"; conn 10 -59 34 13 "$(lk 14)"; conn 10 -60 31 14 "$(lk 13)"; conn 11 -60 30 15 "$(lk 16)"; conn 14 -60 29 16 "$(lk 15)"
printf '%s\n' 'server tick unfreeze' 'wait 20t' 'server execute store result score a n run data get block 14 -60 29 signals[14]' 'server execute if score a n matches 12'
hold int16stone:wrench; printf '%s\n' 'server tp @p 8 -60 30.5 -90 0' 'use 10,-60,30' 'wait 20t' 'server execute if block 10 -60 30 int16stone:signal_add[facing=south]' \
  'server execute store result score a n run data get block 14 -60 29 signals[14]' 'server execute unless score a n matches 12'
# pickup: a gate with a wired connector comes back as gate, connector and one coil, with nothing on the ground
printf '%s\n' 'server clear @p'; link 50; hold int16stone:wrench
printf '%s\n' 'server tp @p 8 -60 50.5 -90 0' 'use 10,-60,50 sneak' 'wait 10t'; picked 50
# pickup with a full inventory: the items fall at the player, no hang or error
printf '%s\n' 'server clear @p'; link 70; hold int16stone:wrench
for i in $(seq 1 35); do printf 'server item replace entity @p container.%s with minecraft:stone 64\n' "$i"; done
printf '%s\n' 'server tp @p 8 -60 70.5 -90 0' 'use 10,-60,70 sneak' 'wait 10t' 'server execute if block 10 -60 70 air' \
  'server execute if entity @e[type=item,nbt={Item:{id:"int16stone:signal_add"}}]' 'server execute if entity @e[type=item,nbt={Item:{id:"int16stone:red_wire_coil"}}]'
# circuit: a non-default design survives a wrench pickup and a placement
printf '%s\n' 'server clear @p' 'server kill @e[type=item]' 'server setblock 10 -60 90 int16stone:signal_circuit' \
  'server data merge block 10 -60 90 {nodes:[{kind:ADD,x:0,y:0,value:0}]}'
hold int16stone:wrench
printf '%s\n' 'server tp @p 8 -60 90.5 -90 0' 'use 10,-60,90 sneak' 'wait 10t' 'server execute if block 10 -60 90 air'
count int16stone:signal_circuit 1
printf '%s\n' 'select int16stone:signal_circuit' 'use 10,-61,90' 'wait 10t' 'server execute if data block 10 -60 90 nodes[{kind:ADD}]'
# empty hand opens the emitter menu
printf '%s\n' 'server clear @p' 'server setblock 10 -60 110 int16stone:signal_emitter' 'server tp @p 8 -60 110.5 -90 0' 'use 10,-60,110' 'wait 20t' screenshot screen
)
$B --timeout 400 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
# a WARN or ERROR naming an int16stone resource means a dangling model, texture or blockstate reference
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log && ! { grep -E "(aerostone|int16stone):|com\.int16stone" run/logs/latest.log | grep -E "/(WARN|ERROR)\]"; }
