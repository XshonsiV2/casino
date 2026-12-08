#!/usr/bin/env bash
# Two independent Fabric JVMs connect to one loopback-only disposable server.
set -euo pipefail
if [[ $# != 1 ]]; then
    printf 'Usage: %s OUTPUT\n' "$0" >&2
    exit 2
fi
rounds="${COBBLE_ROYALE_QA_DEDICATED_ROUNDS:-1}"
if [[ ! "$rounds" =~ ^([1-9]|[12][0-9]|30)$ ]]; then
    printf '%s\n' 'Dedicated QA supports one to thirty rounds.' >&2
    exit 2
fi
client_timeout=$((330 + (rounds - 1) * 60))
mkdir -p -- "$1"
out="$(cd "$1" && pwd)"
if [[ -e "$out/server.log" ]]; then
    printf 'Use a fresh output directory for this run.\n' >&2
    exit 2
fi
cd "$(dirname "$0")/.."
if command -v ss > /dev/null && [[ -n "$(ss -Hltn 'sport = :25566')" ]]; then
    printf '%s\n' 'Loopback QA port 25566 is already in use.' >&2
    exit 1
fi
mkdir -p run
work="$(mktemp -d run/qa-v42-lan-XXXXXX)"
server="$work/server"
mkdir -p "$server/config"
printf 'eula=true\n' > "$server/eula.txt"
cat > "$server/server.properties" <<'CFG'
online-mode=false
server-ip=127.0.0.1
server-port=25566
level-type=minecraft:flat
spawn-protection=0
view-distance=4
simulation-distance=4
max-players=4
gamemode=creative
difficulty=peaceful
spawn-monsters=false
CFG
printf '{"schemaVersion":5,"demoOnlyMode":true,"economyEnabled":false,"bettingTicks":120}\n' > "$server/config/cobbleroyale.json"
mkfifo "$work/console"
exec {console}<>"$work/console"
launcher=(./gradlew --offline --no-daemon --max-workers=2 --console=plain '-Dorg.gradle.jvmargs=-Xmx900m -Dfile.encoding=UTF-8')
"${launcher[@]}" "-PqaServerDir=$server" runServer <&"$console" > "$out/server.log" 2>&1 &
server_pid=$!
sampler_pid=
metrics_pid=
cleanup() {
    printf 'stop\n' >&"$console" || true
    if [[ -n "$sampler_pid" ]]; then kill "$sampler_pid" 2>/dev/null || true; fi
    if [[ -n "$metrics_pid" ]]; then kill "$metrics_pid" 2>/dev/null || true; fi
    if [[ -r /sys/fs/cgroup/memory.events ]]; then
        cp /sys/fs/cgroup/memory.events "$out/memory.after.txt"
    fi
}
trap cleanup EXIT
if [[ -r /sys/class/net/lo/statistics/rx_bytes ]]; then
    cat /sys/class/net/lo/statistics/rx_bytes > "$out/loopback.before.bytes"
    cat /sys/class/net/lo/statistics/rx_packets > "$out/loopback.before.packets"
    date +%s > "$out/loopback.before.seconds"
fi
if [[ -r /sys/fs/cgroup/memory.events ]]; then
    cp /sys/fs/cgroup/memory.events "$out/memory.before.txt"
    (
        while kill -0 "$server_pid" 2>/dev/null; do
            cat /sys/fs/cgroup/memory.current
            sleep 2
        done
    ) > "$out/memory.bytes" &
    sampler_pid=$!
fi
for attempt in $(seq 1 180); do
    if grep -q 'Done (.*)!' "$out/server.log"; then break; fi
    kill -0 "$server_pid" 2>/dev/null || break
    sleep 1
done
grep -q 'Done (.*)!' "$out/server.log"
printf 'setworldspawn 0 -60 2\ngamerule spawnRadius 0\nsetblock 0 -60 0 cobbleroyale:european_roulette\n' >&"$console"
(
    while kill -0 "$server_pid" 2>/dev/null; do
        printf 'tick query\n' >&"$console"
        if command -v ss > /dev/null; then
            ss -Htin 'sport = :25566' | awk '
                $1 == "ESTAB" { peer = $NF; next }
                peer ~ /^127\.0\.0\.1:/ || peer ~ /^\[::ffff:127\.0\.0\.1\]:/ {
                    delete fields
                    for (i = 1; i <= NF; i++) {
                        split($i, field, ":")
                        fields[field[1]] = field[2]
                    }
                    print peer, fields["bytes_sent"] + 0, fields["bytes_received"] + 0,
                        fields["data_segs_out"] + 0, fields["data_segs_in"] + 0
                    peer = ""
                }'
        fi
        sleep 2
    done
) > "$out/tcp-samples.txt" &
metrics_pid=$!
run_client() {
    local role="$1"
    mkdir -p "$work/$role" "$out/$role"
    printf 'lang:en_us\nonboardAccessibility:false\npauseOnLostFocus:false\n' > "$work/$role/options.txt"
    if [[ -n "${COBBLE_ROYALE_DIRECT_QA_CLIENT:-}" ]]; then
        timeout "$client_timeout" "$COBBLE_ROYALE_DIRECT_QA_CLIENT" "$work/$role" "$out/$role" "$role" > "$out/$role.log" 2>&1
        return
    fi
    timeout "$client_timeout" "${launcher[@]}" -PenableQaClient=true -PqaMode=dedicated_roulette -PqaHeap=1800m \
        "-PqaDedicatedRounds=$rounds" \
        "-PqaUsername=$role" "-PqaRunDir=$work/$role" "-PqaPlaythroughOut=$out/$role" runQaClient > "$out/$role.log" 2>&1
}
run_client RoyaleAlice &
first=$!
for attempt in $(seq 1 100); do
    if grep -q 'RoyaleAlice.*logged in' "$out/server.log"; then break; fi
    kill -0 "$first" 2>/dev/null || break
    sleep 1
done
run_client RoyaleBob &
second=$!
first_status=0
second_status=0
wait "$first" || first_status=$?
wait "$second" || second_status=$?
printf 'stop\n' >&"$console"
wait "$server_pid" || true
if [[ -r /sys/class/net/lo/statistics/rx_bytes ]]; then
    cat /sys/class/net/lo/statistics/rx_bytes > "$out/loopback.after.bytes"
    cat /sys/class/net/lo/statistics/rx_packets > "$out/loopback.after.packets"
    date +%s > "$out/loopback.after.seconds"
fi
python3 - "$out" "$first_status" "$second_status" "$rounds" <<'PY'
import json
from pathlib import Path
import re
import sys

group = Path(sys.argv[1])
records = []
for name in ('RoyaleAlice', 'RoyaleBob'):
    path = group / name / 'network-result.json'
    records.append(json.loads(path.read_text()) if path.is_file() else {'status': 'NOT RUN', 'player': name})
def pockets(record):
    return record.get('settled_pockets', [record['pocket']] if 'pocket' in record else [])

success = (sys.argv[2:4] == ['0', '0'] and all(r['status'] == 'PASS' and r.get('dedicated') for r in records)
           and records[0]['player'] != records[1]['player']
           and len(pockets(records[0])) == int(sys.argv[4]) and pockets(records[0]) == pockets(records[1]))
summary = dict(status='PASS' if success else 'FAIL', clients=records)
if (group / 'loopback.after.packets').is_file():
    summary['host_loopback_deltas'] = {
        unit: int((group / f'loopback.after.{unit}').read_text())
        - int((group / f'loopback.before.{unit}').read_text())
        for unit in ('bytes', 'packets', 'seconds')
    }
if (group / 'tcp-samples.txt').is_file():
    connections = {}
    for line in (group / 'tcp-samples.txt').read_text().splitlines():
        peer, *counters = line.split()
        connections[peer] = [max(previous, int(value))
                             for previous, value in zip(connections.get(peer, [0] * 4), counters)]
    summary['sampled_tcp_connections'] = [
        dict(zip(('bytes_sent', 'bytes_received', 'data_segments_out', 'data_segments_in'), counters))
        for counters in connections.values()
    ]
    tick_rows = re.findall(r'Percentiles: P50: ([\d.,]+)ms P95: ([\d.,]+)ms P99: ([\d.,]+)ms, sample: (\d+)',
                           (group / 'server.log').read_text())
    summary['tick_query_samples'] = [
        dict(p50_ms=float(p50.replace(',', '.')), p95_ms=float(p95.replace(',', '.')),
             p99_ms=float(p99.replace(',', '.')), ticks=int(count))
        for p50, p95, p99, count in tick_rows
    ]
(group / 'summary.json').write_text(json.dumps(summary, indent=2) + '\n')
print(json.dumps(summary))
raise SystemExit(0 if success else 1)
PY
