#!/usr/bin/env bash
# Accelerated, isolated GameTest workloads. Run separately from graphical QA.
set -euo pipefail
cd "$(dirname "$0")/.."
label="${1:?Usage: tools/performance_v43_server.sh <run-label>}"
if [[ ! "$label" =~ ^[a-zA-Z0-9_-]+$ ]]; then
    printf '%s\n' 'Use a run label containing only letters, digits, hyphens or underscores.' >&2
    exit 2
fi
output="$PWD/build/v43-5/server-$label"
mkdir -p "$output"
if [[ -e "$output/source-commit.txt" ]]; then
    printf 'Choose a new run label. Evidence already exists in %s.\n' "$output" >&2
    exit 2
fi
git rev-parse HEAD > "$output/source-commit.txt"
counts=1,5,10,20,50,100
run_game_test() {
    local workload="$1"
    shift
    ./gradlew --offline --console=plain runGameTest -PcasinoBenchmark -PcasinoBenchmarkOnly \
        "-PcasinoBenchmarkRunDir=build/run/v43-5/server-$label-$workload" \
        "-PcasinoBenchmarkJfr=$output/$workload.jfr" "$@" > "$output/$workload.log" 2>&1
}
run_game_test idle "-PcasinoBenchmarkIdle=$counts"
for mode in INSTANT STRICT; do
    run_game_test "${mode,,}" "-PcasinoBenchmarkCounts=$counts" "-PcasinoBenchmarkMode=$mode"
done
python3 tools/economy_benchmark_csv.py "$label=$output/instant.log" "$label=$output/strict.log" > "$output/active.csv"
awk '/Casino scaling tables=/ { sub(/^.*Casino scaling /, ""); print }' "$output/idle.log" > "$output/idle.txt"
python3 tools/summarize_economy_profile.py "$output/idle.jfr" "$output/instant.jfr" "$output/strict.jfr" > "$output/jfr-summary.json"
