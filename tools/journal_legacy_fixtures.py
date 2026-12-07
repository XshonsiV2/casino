"""Regenerate the deterministic CROYALE1 fixtures used by the migration tests."""

import json
from pathlib import Path
import struct
from uuid import UUID


def identifier(value):
    return str(UUID(int=value))


def crc32c(payload):
    crc = 0xFFFFFFFF
    for byte in payload:
        crc ^= byte
        for _ in range(8):
            crc = (crc >> 1) ^ (0x82F63B78 if crc & 1 else 0)
    return crc ^ 0xFFFFFFFF


def write(path, events):
    with path.open("wb") as output:
        output.write(b"CROYALE1" + UUID(int=1).bytes)
        for event in events:
            payload = json.dumps(event, separators=(",", ":")).encode("utf-8")
            output.write(struct.pack(">II", len(payload), crc32c(payload)))
            output.write(payload)


def settled_round(round_id, request, debit, *, confirm_credit):
    player = identifier(2)
    events = [
        dict(event="RESERVE", round=identifier(round_id), request=identifier(request), player=player, amount=10, operation=0),
        dict(event="CONFIRM", operation=debit),
        dict(event="RESULT", round=identifier(round_id), operation=0, outcome="fixture", payouts={player: 25}),
    ]
    if confirm_credit:
        events.append(dict(event="CONFIRM", operation=debit + 1))
    return events


if __name__ == "__main__":
    destination = Path(__file__).resolve().parents[1] / "src/test/resources/journal"
    destination.mkdir(parents=True, exist_ok=True)
    write(destination / "v42-pending-credit.crj", settled_round(3, 4, 1, confirm_credit=False))
    checkpoint = dict(event="CHECKPOINT", operation=0, checkpoint=dict(
        nextOperation=3, committedRoundCount=1, refundedRoundCount=1,
        confirmedByPlayer={identifier(2): 2},
        statisticsByPlayer={identifier(2): dict(rounds=1, wagered=10, paid=25)},
        committedRounds=[identifier(3)], refundedRounds=[identifier(7)],
    ))
    write(destination / "phase-2a-checkpoint-and-tail.crj",
          [checkpoint, *settled_round(5, 6, 3, confirm_credit=True)])
