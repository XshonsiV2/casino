"""Compare the funded Coin Flip evidence to the closed QA world's player data and journal."""

import gzip
from argparse import ArgumentParser
from io import BytesIO
import json
from pathlib import Path

from grand_v3_nbt import COMPOUND, Reader


def read_frames(data):
    if len(data) < 24 or data[:8] != b"CROYALE1":
        raise ValueError("Invalid journal header")
    cursor = 24
    while cursor < len(data):
        length = int.from_bytes(data[cursor:cursor + 4], "big")
        end = cursor + 8 + length
        if not 0 < length <= 2 * 1024 * 1024 or end > len(data):
            raise ValueError("Incomplete journal record")
        yield json.loads(data[cursor + 8:end])
        cursor = end


def main(group, world=None):
    report = json.loads((group / "playthrough_log.json").read_text())
    played = report["games"]["06_coin_flip"]
    expected = int(played["balance_expected"])
    if world is None:
        world = Path((group / "run-directory.txt").read_text().strip()) / "saves" / report["environment"]["world_name"]
    player_file, = world.joinpath("playerdata").glob("*.dat")

    nbt = Reader(BytesIO(gzip.decompress(player_file.read_bytes())))
    if nbt.number(">B") != COMPOUND:
        raise ValueError("Expected a compound player checkpoint")
    nbt.string()
    player = nbt.value(COMPOUND, 0)
    saved = int(player["CobbleDollars"])
    witness = player["CobbleRoyaleEconomy"]

    data = (world / "data/cobbleroyale-economy.journal").read_bytes()
    frames = list(read_frames(data))
    reservations = {frame["round"]: frame for frame in frames if frame["event"] == "RESERVE"}
    results = [(frame, json.loads(frame["outcome"])) for frame in frames if frame["event"] == "RESULT"]
    settled, = [frame for frame, outcome in results if isinstance(outcome, dict) and outcome.get("game") == "coin_flip"]
    debit = int(reservations[settled["round"]]["amount"])
    gross = int(settled["payouts"].get(player_file.stem, 0))
    last_confirmed = max(frame["operation"] for frame in frames if frame["event"] == "CONFIRM")
    valid = (expected == saved == int(played["balance_final"]) == int(played["balance_before"]) - debit + gross
             and witness["operation"] == last_confirmed and witness["ambiguous"] == 0)
    proof = dict(status="PASS" if valid else "FAIL", expected=expected, saved=saved, reserved=debit, gross=gross,
                 witness_operation=witness["operation"], journal_operation=last_confirmed)
    (group / "wallet-saved.json").write_text(json.dumps(proof, indent=2) + "\n")
    print(json.dumps(proof))
    if not valid:
        raise SystemExit(1)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="Client evidence directory")
    parser.add_argument("--world", type=Path, help="Read an exported world or its playerdata and data directories")
    args = parser.parse_args()
    main(args.directory, args.world)
