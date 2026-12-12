"""Verify the two graphical clients' evidence for a shared last-unit purchase."""

import argparse
import json
from pathlib import Path


def read_snapshot(path):
    return dict(line.split("=", 1) for line in path.read_text().splitlines())


def verify(a_dir, b_dir, max_skew_ms):
    before = [read_snapshot(directory / "before.txt") for directory in (a_dir, b_dir)]
    after = [read_snapshot(directory / "after.txt") for directory in (a_dir, b_dir)]
    if len({snapshot["player"] for snapshot in before}) != 2:
        raise ValueError("Expected two different graphical players")
    if len({snapshot["merchant_id"] for snapshot in before}) != 2:
        raise ValueError("Expected two different villagers of the same role")
    for key in ("role", "cycle_id", "renewal_epoch_ms", "offer", "price", "reward_item"):
        if len({snapshot[key] for snapshot in (*before, *after)}) != 1:
            raise ValueError(f"Expected the same {key} in all four snapshots")
    price = int(before[0]["price"])
    results = []
    for earlier, later in zip(before, after, strict=True):
        for key in ("player", "merchant_id"):
            if earlier[key] != later[key]:
                raise ValueError(f"Changed {key} within one purchaser's snapshots")
        start, limit = earlier["stock"].split("/", 1)
        if start != "1" or later["stock"] != f"0/{limit}":
            raise ValueError(f"Incorrect shared stock for {earlier['player']}")
        notice = later["notice"]
        debit = int(earlier["balance"]) - int(later["balance"])
        items = int(later["reward_count"]) - int(earlier["reward_count"])
        results.append((notice, debit, items))
    expected = [
        ("screen.cobbleroyale.merchant.err.out_of_stock", 0, 0),
        ("screen.cobbleroyale.merchant.ok.purchased", price, 1),
    ]
    if sorted(results) != expected:
        raise ValueError(f"Expected exactly one delivery and debit and one sold-out result, got {results}")
    skew_ms = abs(int(after[0]["sent_epoch_ms"]) - int(after[1]["sent_epoch_ms"]))
    if skew_ms > max_skew_ms:
        raise ValueError(f"The requests were {skew_ms} ms apart, exceeding {max_skew_ms} ms")
    return {
        "cycle_id": int(before[0]["cycle_id"]),
        "role": before[0]["role"],
        "offer": before[0]["offer"],
        "request_skew_ms": skew_ms,
        "total_debit_cd": price,
        "total_items_delivered": 1,
        "clients": after,
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("client_a", type=Path)
    parser.add_argument("client_b", type=Path)
    parser.add_argument("--max-skew-ms", default=250, type=int)
    args = parser.parse_args()
    print(json.dumps(verify(args.client_a, args.client_b, args.max_skew_ms), indent=2))
