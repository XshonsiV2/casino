#!/usr/bin/env bash
# Run Fabric's dev-only gallery and record aggregate host observations.
set -euo pipefail
cd "$(dirname "$0")/.."
repo="$PWD"
label="${1:?Usage: tools/performance_v43_client.sh <run-label> [sodium.jar [iris.jar [shader.zip]]]}"
if (( $# > 4 )); then
    printf '%s\n' 'Provide at most Sodium, Iris and one shader pack in that order.' >&2
    exit 2
fi
if [[ ! "$label" =~ ^[a-zA-Z0-9_-]+$ ]]; then
    printf '%s\n' 'Use a run label containing only letters, digits, hyphens or underscores.' >&2
    exit 2
fi
output="$repo/build/v43-5/client-$label"
run_relative="build/run/v43-5/client-$label"
run="$repo/$run_relative"
mkdir -p "$run" "$output"
if [[ -e "$output/launcher.log" ]]; then
    printf 'Choose a new run label. Evidence already exists in %s.\n' "$output" >&2
    exit 2
fi
printf '%s\n' 'onboardAccessibility:false' 'pauseOnLostFocus:false' 'lang:en_us' > "$run/options.txt"
git rev-parse HEAD > "$output/source-commit.txt"
profile=()
if [[ "${COBBLE_ROYALE_QA_LIFECYCLE:-false}" == true ]]; then
    profile+=(-PqaLifecycle=true)
fi
if (( $# >= 2 )); then
    profile+=("-PqaSodiumJar=$(realpath -e -- "$2")")
fi
if (( $# >= 3 )); then
    iris_jar=$(realpath -e -- "$3")
    profile+=("-PqaIrisJar=$iris_jar")
    mkdir -p "$run/config"
    iris_config="$run/config/iris.properties"
    printf '%s\n' 'enableShaders=false' > "$iris_config"
    if (( $# == 4 )); then
        mkdir -p "$run/shaderpacks"
        cp -- "$4" "$run/shaderpacks/"
        printf 'enableShaders=true\nshaderPack=%s\n' "$(basename -- "$4")" > "$iris_config"
        # Loom strips Iris's Jar-in-Jar dependencies in the development classpath.
        iris_libraries="$run/iris-libraries"
        python3 - "$iris_jar" "$iris_libraries" <<'PY'
import json
from pathlib import Path, PurePosixPath
import sys
from zipfile import ZipFile

directory = Path(sys.argv[2])
directory.mkdir(exist_ok=True)
with ZipFile(sys.argv[1]) as archive:
    manifest = json.loads(archive.read("fabric.mod.json"))
    jars = {item["file"] for item in manifest["jars"]}
    for prefix in ("antlr4-runtime-", "glsl-transformer-", "jcpp-"):
        paths = [path for path in jars if PurePosixPath(path).name.startswith(prefix) and path.endswith(".jar")]
        if len(paths) != 1:
            raise SystemExit(f"Expected one embedded Iris library with prefix {prefix}")
        path = paths[0]
        (directory / PurePosixPath(path).name).write_bytes(archive.read(path))
PY
        profile+=("-PqaIrisLibraries=$iris_libraries")
    fi
fi

gpu_sampler=
if command -v nvidia-smi > /dev/null; then
    nvidia-smi --query-gpu=timestamp,utilization.gpu,memory.used --format=csv,nounits -l 1 \
        > "$output/gpu.csv" 2> "$output/gpu.stderr" &
    gpu_sampler=$!
fi

(
    last_probe=0
    printf '%s\n' 'elapsed_s,cpu_percent_since_start,rss_kib' > "$output/jvm.csv"
    while sleep 1; do
        # Match this exact isolated Gradle client directory through /proc, not a personal client.
        for proc in /proc/[0-9]*/cwd; do
            [[ "$(readlink "$proc" 2>/dev/null || true)" == "$run" ]] || continue
            pid="${proc#/proc/}"
            pid="${pid%/cwd}"
            [[ "$(ps -p "$pid" -o comm=)" == java ]] || continue
            ps -p "$pid" -o etimes=,pcpu=,rss= | awk 'NF == 3 { print $1 "," $2 "," $3 }' >> "$output/jvm.csv"
            if (( SECONDS >= last_probe + 10 )); then
                printf '\nElapsed shell time %s s\n' "$SECONDS" >> "$output/jvm-native.txt"
                "${JAVA_HOME:+$JAVA_HOME/bin/}jcmd" "$pid" VM.native_memory summary scale=MB \
                    | sed '1d' >> "$output/jvm-native.txt" || true
                last_probe="$SECONDS"
            fi
        done
    done
) &
jvm_sampler=$!

cleanup() {
    kill "$jvm_sampler" 2>/dev/null || true
    if [[ -n "$gpu_sampler" ]]; then
        kill "$gpu_sampler" 2>/dev/null || true
    fi
}
trap cleanup EXIT
timeout 420s ./gradlew --offline --console=plain runQaClient -PenableQaClient -PqaPerformance=true \
    -PqaWidth=1920 -PqaHeight=1080 "-PqaRunDir=$run_relative" "-PqaGalleryOut=$output/gallery" \
    "-PqaPerfOut=$output" "-PqaJfr=$output/client.jfr" "${profile[@]}" > "$output/launcher.log" 2>&1
python3 - "$output" "${COBBLE_ROYALE_QA_LIFECYCLE:-false}" <<'PY'
import json
from pathlib import Path
import sys

directory = Path(sys.argv[1])
summary = json.loads((directory / "gallery/qa_runtime_summary.json").read_text())
if "error" in summary:
    raise SystemExit(summary["error"])
frames = json.loads((directory / "client_benchmark_v3.2.json").read_text())
expected = 7 if sys.argv[2] == "true" else 9
if len(frames) != expected or any(
    (row["framebuffer_width"], row["framebuffer_height"]) != (1920, 1080)
    or row["frames_sampled"] == 0
    for row in frames
):
    raise SystemExit("The client did not record all expected windows at 1920 x 1080")
PY
