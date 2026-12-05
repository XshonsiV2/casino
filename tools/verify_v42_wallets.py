"""Reconcile funded client rounds with the disposable world's journal and saved wallet."""
from argparse import ArgumentParser
import gzip
from io import BytesIO
import json
from pathlib import Path
from shutil import copy2
from struct import pack
from uuid import UUID

from grand_v3_nbt import COMPOUND, Reader
from verify_v41_saved_wallet import read_frames


def read_nbt(path):
    nbt = Reader(BytesIO(gzip.decompress(path.read_bytes())))
    if nbt.number('>B') != COMPOUND:
        raise ValueError(f'Expected an NBT compound in {path.name}')
    nbt.string()
    return nbt.value(COMPOUND, 0)


def require(condition, error):
    if not condition:
        raise ValueError(error)


def reconcile(group, world_override):
    report = json.loads((group / 'playthrough_log.json').read_text())
    world = world_override or (Path((group / 'run-directory.txt').read_text().strip())
                               / 'saves' / report['environment']['world_name'])
    records = [row for row in report['games'].values() if 'economy_game_id' in row]
    require(records, 'No funded minigame provided a terminal record')
    player_file, = world.joinpath('playerdata').glob('*.dat')
    player = read_nbt(player_file)
    journal = world / 'data/cobbleroyale-economy.journal'
    contents = journal.read_bytes()
    frames = list(read_frames(contents))
    round_keys = {}
    confirmed = []
    operation_count = 0
    for frame in frames:
        kind = frame['event']
        if kind == 'RESERVE':
            require(frame['round'] not in round_keys and frame['player'] == player_file.stem,
                    'Expected a single reservation by the QA player per round')
            operation_count += 1
            round_keys[frame['round']] = dict(round=frame['round'], request=frame['request'],
                                              debit_operation=operation_count, stake=int(frame['amount']))
        elif kind == 'RESULT':
            row = round_keys[frame['round']]
            require('game' not in row and row['debit_operation'] in confirmed,
                    'The result requires one confirmed reservation')
            result = json.loads(frame['outcome'])
            row.update(game=result['game'], resolution=result['resolution'],
                       gross=int(frame['payouts'].get(player_file.stem, 0)))
            if row['gross']:
                operation_count += 1
                row['credit_operation'] = operation_count
        elif kind == 'CONFIRM':
            confirmed.append(frame['operation'])
        else:
            raise ValueError(f'Unexpected journal event in completed funded walkthrough: {kind}')
    require(confirmed == list(range(1, operation_count + 1)), 'Unconfirmed, repeated or out-of-order operations')
    require(len({r['request'] for r in round_keys.values()}) == len(round_keys), 'Repeated reservation identifiers')
    require(all(r.get('resolution') == 'completed' for r in round_keys.values()), 'Unresolved or forfeited walkthrough round')

    previous = int(report['initial_cobbledollars'])
    verified = []
    accounted = []
    for record in records:
        game = record['economy_game_id']
        rounds = [r for r in round_keys.values() if r['game'] == game]
        before, final = int(record['balance_before']), int(record['balance_final'])
        require(before == previous, f'{game}: wallet jumped before the round')
        require(len(rounds) == record['completed_rounds'], f'{game}: journal and client round counts differ')
        require(all(r['stake'] == int(record['stake']) for r in rounds), f'{game}: incorrect reservation amount')
        require(final == before + sum(r['gross'] - r['stake'] for r in rounds), f'{game}: wallet differs from durable results')
        accounted.extend(rounds)
        verified.append(dict(id=record['id'], game=game, balance_before=before, balance_final=final, rounds=rounds))
        previous = final
    require(accounted == list(round_keys.values()), 'Journal rounds are missing from the walkthrough or crossed game boundaries')

    witness = player['CobbleRoyaleEconomy']
    identity = str(UUID(bytes=contents[8:24]))
    require(int(player['CobbleDollars']) == previous and witness['operation'] == operation_count
            and witness['ambiguous'] == 0 and str(UUID(bytes=pack('>4i', *witness['journal']))) == identity,
            'Player checkpoint differs from the durable journal')
    owner_file = world / 'level.dat'
    owner = read_nbt(owner_file)['Data']['Player']
    require(owner['CobbleRoyaleEconomy'] == witness and int(owner['CobbleDollars']) == previous,
            'The integrated server owner checkpoint differs from the player file')
    restart = report['wallet_restart']
    require(restart['matches'] is True and int(restart['balance']) == previous
            and restart['witness_operation'] == operation_count and restart['journal_identity'] == identity,
            'The restarted world differs from the journal and saved wallet')
    if world_override is None:
        for source in (player_file, journal, owner_file):
            target = group / 'wallet-fixture' / source.relative_to(world)
            target.parent.mkdir(parents=True, exist_ok=True)
            copy2(source, target)
    return dict(status='PASS', games=verified, saved_balance=previous, witness_operation=operation_count,
                journal_identity=identity)


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('group', type=Path)
    parser.add_argument('--world', type=Path, help='Read an exported QA wallet fixture')
    args = parser.parse_args()
    try:
        result = reconcile(args.group, args.world)
    except (ValueError, KeyError, OSError) as error:
        result = dict(status='FAIL', error=str(error))
    (args.group / 'wallets-v42.json').write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result))
    if result['status'] != 'PASS':
        raise SystemExit(1)


if __name__ == '__main__':
    main()
