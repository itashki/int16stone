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
$B --timeout 300 "$(printf '%s' "$SCRIPT" | tr '\n' ';')" > build/inworld.out 2>&1
R=$?
$B --timeout 60 quit > /dev/null 2>&1
wait $G
cat build/inworld.out
test $R -eq 0 && test run/logs/latest.log -nt build/smoke-start && ! grep -E "/(ERROR|FATAL)\]" run/logs/latest.log
