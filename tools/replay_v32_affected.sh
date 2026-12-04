#!/usr/bin/env bash
set -euo pipefail

repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
cd "$repo"
games=${1:-01,02,03,04,05,16}
if [[ ! $games =~ ^(0[1-9]|1[0-7])(,(0[1-9]|1[0-7]))*$ || $# -gt 1 ]]; then
    printf 'Uso: %s [01,02,03,04,05,16]\n' "$0" >&2
    exit 2
fi

mkdir -p build/qa
run=$(mktemp -d build/qa/replay.XXXXXXXX)
mkdir "$run/client"
printf 'onboardAccessibility:false\npauseOnLostFocus:false\n' > "$run/client/options.txt"
printf 'Mundo, registros y capturas en %s\n' "$run"

./gradlew --no-daemon --console=plain -PenableQaClient=true -PqaMode=full_playthrough \
    "-PqaGames=$games" "-PqaRunDir=$run/client" "-PqaPlaythroughOut=$run/evidence" \
    runQaClient 2>&1 | tee "$run/gradle.log"

python3 - "$run/evidence/playthrough_log.json" "$games" <<'PY'
import json
import sys
from pathlib import Path

path = Path(sys.argv[1])
report = json.loads(path.read_text(encoding="utf-8"))
games = {record["id"]: record for record in report["games"].values()}
ok = report.get("economy_ready") is True and "fatal_error" not in report
if not ok:
    print("Arranque o economía de QA incompletos", file=sys.stderr)
for game in dict.fromkeys(sys.argv[2].split(",")):
    record = games.get(game, {})
    rounds = record.get("completed_rounds", 0)
    defects = list(record.get("defects", []))
    if game == "16" and not (
        rounds == 4
        and record.get("route_a_outcome") == "crashed"
        and record.get("route_b_outcome") == "all_ejected"
        and record.get("route_b_actual_flight_altitude") == record.get("route_b_stopped_altitude")
        and record.get("route_c_3d_frames_captured", 0) >= 2
        and record.get("midflight_gui_reopen_ok") is True
        and record.get("route_d_outcome") == "all_ejected"
        and record.get("cobbledollars_untouched") is True
        and record.get("final_phase") == "lobby"
    ):
        defects.append("Faltan desenlaces o comprobaciones de Crash")
    if game == "05" and record.get("bet2_straight:00") is not True:
        defects.append("Falta la apuesta directa a 00")
    passed = rounds > 0 and not defects
    print(f'{game} {record.get("game", "")} | rondas: {rounds} | '
          f'{"OK" if passed else ", ".join(defects) or "incompleto"}')
    ok &= passed
raise SystemExit(0 if ok else 1)
PY
