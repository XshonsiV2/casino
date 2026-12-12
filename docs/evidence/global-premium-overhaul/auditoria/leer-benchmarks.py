#!/usr/bin/env python3
"""Extrae las tablas de CPU del log Gradle y compara la base con el candidato."""

import argparse
import csv
import io
import json
import re
import statistics
from pathlib import Path


def section(lines, header, pattern):
    start = lines.index(header)
    values = []
    for line in lines[start + 1:]:
        if not pattern.match(line):
            break
        values.append(line)
    return list(csv.DictReader(io.StringIO("\n".join([header, *values]))))


def extract(path):
    lines = path.read_text().splitlines()
    assert any(line.startswith("BUILD SUCCESSFUL") for line in lines), path
    geometry = section(lines, "sample,manifests,wall_ms,thread_cpu_ms,thread_allocated_bytes",
                       re.compile(r"^\d+,\d+,"))
    fixtures = section(lines, "fixture,samples,p50_us,p95_us,p99_us,max_us,mean_cpu_us,mean_alloc_bytes,encoded_bytes",
                       re.compile(r"^(holdem|omaha|codec)_"))
    assert len(geometry) == 12 and len(fixtures) == 7
    assert {int(r["sample"]) for r in geometry} == set(range(1, 13))
    assert len({r["manifests"] for r in geometry}) == 1 and {r["samples"] for r in fixtures} == {"2000"}
    return geometry, fixtures


def write_csv(path, entries):
    with path.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(entries[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(entries)


def main(before, after, output):
    geometry, fixtures = {}, {}
    for name, path in (("base", before), ("candidato", after)):
        geometry[name], fixtures[name] = extract(path)
    write_csv(output / "bench-geometria-cpu.csv", [{"revision": rev, **item}
              for rev, items in geometry.items() for item in items])
    write_csv(output / "bench-juegos-cpu.csv", [{"revision": rev, **item}
              for rev, items in fixtures.items() for item in items])
    summary = {rev: {"muestras": len(values), "manifiestos_por_muestra": int(values[0]["manifests"]),
                      "mediana_ms": round(statistics.median(float(v["wall_ms"]) for v in values), 3),
                      "mediana_cpu_ms": round(statistics.median(float(v["thread_cpu_ms"]) for v in values), 3),
                      "mediana_bytes_asignados": round(statistics.median(int(v["thread_allocated_bytes"]) for v in values))}
               for rev, values in geometry.items()}
    for left, right in zip(fixtures["base"], fixtures["candidato"]):
        assert left["fixture"] == right["fixture"] and left["encoded_bytes"] == right["encoded_bytes"]
    (output / "bench-cpu-resumen.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n")
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", type=Path)
    parser.add_argument("candidato", type=Path)
    parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parent)
    opts = parser.parse_args()
    main(opts.base, opts.candidato, opts.output)
