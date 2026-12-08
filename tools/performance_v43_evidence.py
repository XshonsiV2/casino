"""Collect portable Phase 5 benchmark evidence from completed dev runs."""

import csv
import json
import re
import shutil
from pathlib import Path


BUILD = Path("build/v43-5")
OUTPUT = Path("docs/benchmarks/v43/performance")


def read_csv(path):
    with path.open(newline="") as stream:
        return list(csv.DictReader(stream, skipinitialspace=True))


def write_csv(path, rows):
    if rows:
        with path.open("w", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=rows[0], lineterminator="\n")
            writer.writeheader()
            writer.writerows(rows)


def write_json(path, data):
    path.write_text(json.dumps(data, indent=2) + "\n")


def collect_clients():
    profiles = ("base-1080", "after-1080", "sodium-1080", "iris-off-1080",
                "iris-on-1080", "lifecycle-1080")
    frames = []
    hardware = {}
    for profile in profiles:
        directory = BUILD / ("client-" + profile)
        summary_path = directory / "gallery/qa_runtime_summary.json"
        if not summary_path.is_file():
            continue
        summary = json.loads(summary_path.read_text())
        if "error" in summary:
            continue
        rows = json.loads((directory / "client_benchmark_v3.2.json").read_text())
        frames.extend({"profile": profile, **row} for row in rows)
        memory = read_csv(directory / "jvm.csv")
        native = (directory / "jvm-native.txt").read_text() if (directory / "jvm-native.txt").is_file() else ""
        committed = re.findall(r"^Total: reserved=(\d+)MB, committed=(\d+)MB", native, re.M)
        gpu = read_csv(directory / "gpu.csv") if (directory / "gpu.csv").is_file() else []
        launch = (directory / "launcher.log").read_text()
        placement = {structure: int(elapsed) for structure, elapsed in re.findall(
            r"Structure placement duration (\w+) ns=(\d+)", launch)}
        placement_allocations = {structure: int(allocated) for structure, allocated in re.findall(
            r"Structure placement duration (\w+) ns=\d+ thread_allocated_bytes=(\d+)", launch)}
        hardware[profile] = {
            "renderer": summary["renderer"],
            "assemblies_placed": summary["assemblies_placed"],
            "screen_cycles": summary.get("slots_interface_open_close_successes"),
            "crash_live_ascent": summary["crash_live_ascent_confirmed"],
            "crash_eject": summary["crash_manual_eject_clicked"],
            "max_sampled_rss_kib": max((int(row["rss_kib"]) for row in memory), default=None),
            "max_nmt_committed_mb": max((int(total) for _, total in committed), default=None),
            "max_sampled_host_gpu_used_mib": max((int(row["memory.used [MiB]"]) for row in gpu), default=None),
            "max_sampled_host_gpu_utilization_percent": max(
                (int(row["utilization.gpu [%]"]) for row in gpu), default=None),
            "placement_wall_ns": placement,
            "placement_thread_allocated_bytes": placement_allocations,
            "lifecycle_heap_after_gc_bytes": summary.get("lifecycle_heap_after_gc_bytes"),
        }
    write_csv(OUTPUT / "client-frames.csv", frames)
    write_json(OUTPUT / "client-hardware.json", hardware)


def collect_servers():
    idle = []
    active = []
    for label in ("base", "after"):
        directory = BUILD / ("server-" + label)
        csv_file = directory / "active.csv"
        if csv_file.is_file():
            active.extend(read_csv(csv_file))
        log_path = directory / "idle.log"
        if log_path.is_file():
            for line in log_path.read_text().splitlines():
                _, marker, row = line.partition("Casino scaling ")
                if marker:
                    idle.append({"series": label, **dict(word.split("=", 1) for word in row.split())})
        profile = directory / "jfr-summary.json"
        if profile.is_file() and profile.stat().st_size:
            shutil.copyfile(profile, OUTPUT / ("server-" + label + "-jfr.json"))
    write_csv(OUTPUT / "server-idle.csv", idle)
    write_csv(OUTPUT / "server-active.csv", active)


def collect_fixtures():
    geometry = []
    for series, log in (("base", "geometry-base.log"), ("after", "geometry-after-2.log")):
        path = BUILD / log
        if path.is_file():
            for line in path.read_text().splitlines():
                if re.fullmatch(r"\d+,\d+,\d+\.\d+,\d+\.\d+,\d+", line):
                    sample, manifests, wall_ms, cpu_ms, allocated = line.split(",")
                    geometry.append(dict(series=series, sample=sample, manifests=manifests, wall_ms=wall_ms,
                                         thread_cpu_ms=cpu_ms, thread_allocated_bytes=allocated))
    write_csv(OUTPUT / "geometry.csv", geometry)
    regression = BUILD / "regression-junit-release.log"
    if regression.is_file():
        rows = [line for line in regression.read_text().splitlines()
                if re.match(r"^(fixture,samples,|holdem_|omaha_|codec_)", line)]
        if rows:
            (OUTPUT / "ai-network-fixtures.csv").write_text("\n".join(rows) + "\n")
    rollback = Path("build/test-results/test/TEST-com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacerAndWorldgenTest.xml")
    if rollback.is_file():
        rows = re.findall(r"venue_rollback,(\w+),(\d+),(\d+)", rollback.read_text())
        if rows:
            write_csv(OUTPUT / "structure-rollback.csv", [
                dict(structure=structure, positions_restored=blocks, wall_ns=elapsed)
                for structure, blocks, elapsed in rows
            ])
    for source, destination in (
        ("client-jfr-paired.json", "client-fabric-jfr.json"),
        ("dedicated-2/summary.json", "dedicated-loopback.json"),
    ):
        path = BUILD / source
        if path.is_file() and path.stat().st_size:
            shutil.copyfile(path, OUTPUT / destination)


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    collect_clients()
    collect_servers()
    collect_fixtures()


if __name__ == "__main__":
    main()
