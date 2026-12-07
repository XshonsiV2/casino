"""Extract the active-table measurements from labeled Gradle log files."""

import csv
from pathlib import Path
import sys


def read(path, series):
    for line in path.read_text(encoding="utf-8").splitlines():
        _, marker, values = line.partition("Casino active mode=")
        if marker:
            yield {"series": series, **dict(token.split("=", 1) for token in ("mode=" + values).split())}


if __name__ == "__main__":
    rows = [row for entry in sys.argv[1:] for series, _, file in [entry.partition("=")]
            for row in read(Path(file), series)]
    if not rows:
        raise SystemExit("Usage: economy_benchmark_csv.py series=gradle.log ...")
    out = csv.DictWriter(sys.stdout, rows[0].keys(), lineterminator="\n")
    out.writeheader()
    out.writerows(sorted(rows, key=lambda row: (row["series"], row["mode"], int(row["tables"]))))
