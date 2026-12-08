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
    profile+=("-PqaIrisJar=$(realpath -e -- "$3")")
    mkdir -p "$run/config"
    iris_config="$run/config/iris.properties"
    printf '%s\n' 'enableShaders=false' > "$iris_config"
    if (( $# == 4 )); then
        mkdir -p "$run/shaderpacks"
        cp -- "$4" "$run/shaderpacks/"
        printf 'enableShaders=true\nshaderPack=%s\n' "$(basename -- "$4")" > "$iris_config"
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
