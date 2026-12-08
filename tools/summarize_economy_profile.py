"""Export reproducible, path-free JFR summaries for the economy GameTest workload."""

from collections import Counter
import json
from pathlib import Path
import re
import subprocess
import sys


EVENTS = (
    "jdk.CPULoad", "jdk.ThreadCPULoad", "jdk.ExecutionSample", "jdk.NativeMethodSample",
    "jdk.ObjectAllocationSample", "jdk.GarbageCollection", "jdk.GCPhasePause",
    "jdk.JavaMonitorEnter", "jdk.ThreadPark", "jdk.FileWrite", "jdk.FileRead",
)


def milliseconds(duration):
    match = re.fullmatch(r"PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?", duration)
    if not match:
        raise ValueError(duration)
    hours, minutes, seconds = (float(value or 0) for value in match.groups())
    return (hours * 3600 + minutes * 60 + seconds) * 1000


def frames(values):
    trace = values.get("stackTrace") or {}
    for frame in trace.get("frames", []):
        method = frame["method"]
        owner = method["type"]["name"].replace("/", ".")
        yield owner + "." + method["name"]


def recording_events(input_file):
    command = ["jfr", "print", "--json", "--stack-depth", "24", "--events", ",".join(EVENTS), input_file]
    # JDK 21 starts each top-level event at the same indentation. Keep only one
    # complete event in memory, even for long client recordings.
    with subprocess.Popen(command, stdout=subprocess.PIPE, text=True) as process:
        event = None
        finished = False
        for line in process.stdout:
            if line.startswith('    "events": ['):
                payload = line.partition("[")[2].strip()
                finished = payload == "]"
                event = None if finished else [payload]
            elif event is not None and line.startswith("    }, {"):
                yield json.loads("".join(event) + "}")
                event = ["{"]
            elif event is not None and line.startswith("    }]"):
                yield json.loads("".join(event) + "}")
                event = None
                finished = True
            elif event is not None:
                event.append(line)
        if process.wait():
            raise subprocess.CalledProcessError(process.returncode, command)
        if not finished:
            raise ValueError("Unexpected JFR JSON event format")


def summarize(input_file):
    counts = Counter({name: 0 for name in EVENTS})
    cpu = []
    gc_pause_ms = 0
    allocation_bytes = 0
    mod = "com.xshonsi.cobbleroyale."
    mod_samples = Counter()
    mod_allocations = Counter()
    io_samples = Counter()
    mod_wait_ms = Counter()
    for event in recording_events(input_file):
        kind = event["type"]
        values = event["values"]
        counts[kind] += 1
        trace = list(frames(values))
        owner = next((symbol.removeprefix(mod) for symbol in trace if symbol.startswith(mod)), None)
        if kind == "jdk.CPULoad":
            cpu.append(values["jvmUser"] + values["jvmSystem"])
        elif kind == "jdk.GCPhasePause":
            gc_pause_ms += milliseconds(values["duration"])
        elif kind == "jdk.ObjectAllocationSample":
            weight = values["weight"]
            allocation_bytes += weight
            if owner:
                mod_allocations[owner] += weight
        elif kind in ("jdk.ExecutionSample", "jdk.NativeMethodSample") and owner:
            mod_samples[owner] += 1
            if any("force" in symbol for symbol in trace):
                io_samples[owner] += 1
        elif kind in ("jdk.JavaMonitorEnter", "jdk.ThreadPark") and owner:
            mod_wait_ms[owner] += milliseconds(values["duration"])
    return {
        "recording": Path(input_file).name,
        "event_counts": counts,
        "mean_jvm_cpu_fraction_of_machine": round(sum(cpu) / len(cpu), 5) if cpu else None,
        "gc_pause_ms": round(gc_pause_ms, 3),
        "allocation_sample_weight_bytes": allocation_bytes,
        "mod_samples_by_first_mod_frame": mod_samples.most_common(12),
        "mod_allocation_sample_weight_by_first_mod_frame": mod_allocations.most_common(12),
        "mod_force_samples_by_first_mod_frame": io_samples.most_common(12),
        "mod_recorded_monitor_or_park_ms_by_first_mod_frame": [
            (frame, round(total, 3)) for frame, total in mod_wait_ms.most_common(12)],
    }


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("Usage: summarize_economy_profile.py <recording.jfr> ...")
    print(json.dumps([summarize(path) for path in sys.argv[1:]], indent=2))
