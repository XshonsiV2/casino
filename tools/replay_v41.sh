#!/usr/bin/env bash
# Run one disposable client group. Exit 1 for a failed or incomplete playthrough.
set -euo pipefail
if [[ $# != 7 ]]; then
    printf 'Usage: %s OUTPUT LOCALE WIDTH HEIGHT SCALE grand|compact|funded GAME_IDS\n' "$0" >&2
    exit 2
fi

repo="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p -- "$1"
output="$(cd "$1" && pwd)"
if [[ -e "$output/launcher.log" ]]; then
    printf 'Use a fresh output directory to preserve each QA attempt.\n' >&2
    exit 2
fi
locale="$2"
width="$3"
height="$4"
scale="$5"
mode="$6"
games="$7"
case "$locale" in en_us|es_es|es_mx) ;; *) exit 2 ;; esac
case "$mode" in grand|compact|funded) ;; *) exit 2 ;; esac

cd "$repo"
mkdir -p run
run="$(mktemp -d run/qa-v41-XXXXXX)"
mkdir -p "$run/config"
if [[ -n "${COBBLE_ROYALE_QA_MODS_DIR:-}" ]]; then
    mkdir -p "$run/mods"
    cp -- "$COBBLE_ROYALE_QA_MODS_DIR"/*.jar "$run/mods/"
fi
printf 'lang:%s\nonboardAccessibility:false\npauseOnLostFocus:false\n' "$locale" > "$run/options.txt"
# Shorter countdowns for disposable worlds. Fund only the selected Grand minigames.
if [[ "$mode" == funded ]]; then
    python3 - "$games" > "$run/config/cobbleroyale.json" <<'PY'
import json
import sys

ids = ('coin_flip', 'hilo', 'chuck_a_luck', 'red_dog', 'fan_tan', 'andar_bahar',
       'boule', 'stud', 'mines', 'limbo', 'crash', 'omaha')
games = {str(i).zfill(2): name for i, name in enumerate(ids, 6)}
wagers = {games[game]: 1000 if games[game] == 'omaha' else 25
          for game in sys.argv[1].split(',') if game in games}
if not wagers:
    raise SystemExit('Select at least one funded Grand minigame (06–17).')
print(json.dumps(dict(schemaVersion=5, bettingTicks=120, minigameWagers=wagers)))
PY
else
    printf '{"schemaVersion":5,"bettingTicks":120}\n' > "$run/config/cobbleroyale.json"
fi
cp -- "$run/config/cobbleroyale.json" "$output/fixture.json"
printf '%s\n' "$run" > "$output/run-directory.txt"
git rev-parse HEAD > "$output/source-commit.txt"

if [[ -r /sys/fs/cgroup/memory.events ]]; then
    cat /sys/fs/cgroup/memory.max /sys/fs/cgroup/memory.events > "$output/memory.before.txt"
fi
(
    while true; do
        printf '%s ' "$(date -u +%FT%TZ)"
        if [[ -r /sys/fs/cgroup/memory.current ]]; then
            cat /sys/fs/cgroup/memory.current
        else
            printf 'unavailable\n'
        fi
        ps -C java -o pid=,ppid=,rss=,comm= || true
        sleep 2
    done
) > "$output/memory-samples.txt" &
sampler=$!
trap 'kill "$sampler" 2>/dev/null || true' EXIT

compact=false
if [[ "$mode" == compact ]]; then
    compact=true
fi
status=0
gradle_options=()
if [[ -n "${COBBLE_ROYALE_QA_PROFILE:-}" ]]; then
    gradle_options+=("-Pcobbledollars_release=$COBBLE_ROYALE_QA_PROFILE")
fi
if [[ "${COBBLE_ROYALE_QA_TRANSVERSAL:-}" == true ]]; then
    gradle_options+=(-PqaTransversal=true)
fi
./gradlew --no-daemon --max-workers=2 --console=plain '-Dorg.gradle.jvmargs=-Xmx1400m -Dfile.encoding=UTF-8' \
    "${gradle_options[@]}" \
    -PenableQaClient=true -PqaMode=full_playthrough "-PqaGames=$games" "-PqaRunDir=$run" \
    "-PqaPlaythroughOut=$output" "-PqaWidth=$width" "-PqaHeight=$height" "-PqaScale=$scale" \
    "-PqaCompact=$compact" runQaClient 2>&1 | tee "$output/launcher.log" || status=$?
printf '%s\n' "$status" > "$output/launcher.exit"
if [[ -r /sys/fs/cgroup/memory.events ]]; then
    cat /sys/fs/cgroup/memory.max /sys/fs/cgroup/memory.events > "$output/memory.after.txt"
fi
if [[ "$mode" == funded ]]; then
    wallet_status=0
    python3 tools/verify_v42_wallets.py "$output" || wallet_status=$?
    printf '%s\n' "$wallet_status" > "$output/wallet-verification.exit"
fi
python3 - "$output" "$games" "$mode" <<'PY'
import json
import sys
from pathlib import Path

output = Path(sys.argv[1])
games = list(dict.fromkeys(sys.argv[2].split(",")))
report = output / "playthrough_log.json"
data = json.loads(report.read_text()) if report.is_file() else {}
rows = {value["id"]: value for value in data.get("games", {}).values()}
results = {}
for game in games:
    row = rows.get(game)
    if row is None:
        status = "NOT RUN"
    elif row.get("defects") or not row.get("gui_opened") or row.get("completed_rounds", 0) < 1:
        status = "FAIL"
    elif sys.argv[3] == "funded" and game == "06" and row.get("balance_matches") is not True:
        status = "FAIL"
    elif sys.argv[3] == "funded" and int(game) >= 6 and row.get("economy") != "CobbleDollars":
        status = "FAIL"
    elif row.get("economy") == "Puntos gratuitos" and row.get("cobbledollars_untouched") is not True:
        status = "FAIL"
    elif any(row.get(key) is False for key in ("privacy_ok", "active_privacy_ok", "bit27_valid")):
        status = "FAIL"
    elif "grid_packed_server" in row and row["grid_packed_server"] != row.get("grid_packed_client"):
        status = "FAIL"
    elif "winning_pocket_server" in row and row["winning_pocket_server"] != row.get("winning_pocket_client"):
        status = "FAIL"
    else:
        status = "PASS"
    results[game] = status
complete = (
    (output / "launcher.exit").read_text().strip() == "0"
    and data.get("finished") is True and data.get("economy_ready") is True
)
if sys.argv[3] == "funded":
    complete = (complete and data.get("wallet_restart", {}).get("matches") is True
                and (output / "wallet-verification.exit").read_text().strip() == "0")
summary = dict(games=results, status="PASS" if complete and all(v == "PASS" for v in results.values()) else "FAIL")
(output / "status.json").write_text(json.dumps(summary, indent=2) + "\n")
print(json.dumps(summary))
if summary["status"] != "PASS":
    sys.exit(1)
PY
