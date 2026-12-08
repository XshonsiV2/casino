"""Synthesize the original casino sound cues and encode them with ffmpeg/libvorbis."""

import math
from pathlib import Path
import struct
import subprocess

OUTPUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/cobbleroyale/sounds'
RATE = 22_050


def synthesize(notes, duration, overtones):
    audio = [0.0] * int(RATE * duration)
    for start, frequency, decay, gain in notes:
        first_sample = round(start * RATE)
        for index in range(first_sample, len(audio)):
            elapsed = (index - first_sample) / RATE
            envelope = min(elapsed / .004, 1) * math.exp(-elapsed / decay)
            phase = math.tau * frequency * elapsed
            partials = sum(weight * math.sin(phase * multiplier) for multiplier, weight in overtones)
            audio[index] += gain * envelope * partials
    values = [round(max(-1, min(1, sample)) * 32767) for sample in audio]
    return struct.pack(f'<{len(values)}h', *values)


if __name__ == '__main__':
    OUTPUT.mkdir(parents=True, exist_ok=True)
    cues = {
        'slots_turn': ([(0, 660, .024, .18), (.062, 790, .036, .21), (.136, 990, .082, .23)],
                       .46, [(1, 1), (2.08, .22), (3.01, .14)]),
        'wheel_turn': ([(i * .022, 315 + i * 31, .011, .25) for i in range(12)],
                       .40, [(1, 1), (2.25, .28), (4, .18)]),
        'cards_deal': ([(0, 145, .02, .29), (.09, 170, .02, .24), (.178, 188, .02, .27)],
                       .29, [(1, 1), (2.9, .48), (6.1, .2)]),
        'round_end': ([(0, 523.25, .085, .24), (.08, 659.25, .095, .21), (.17, 783.99, .105, .23), (.25, 1046.5, .12, .18)],
                      .68, [(1, 1), (2.01, .22), (3.02, .12)]),
        'ui_click': ([(0, 880, .012, .20), (.018, 1320, .010, .14)],
                     .08, [(1, 1), (2.0, .18)]),
        'chip_place': ([(0, 1480, .015, .24), (.024, 1960, .018, .20), (.045, 2420, .012, .12)],
                       .14, [(1, 1), (1.72, .35), (2.94, .18)]),
        'card_flip': ([(0, 220, .016, .26), (.035, 340, .018, .18)],
                      .12, [(1, 1), (3.1, .42), (5.8, .20)]),
        # Phase 7 thematic original cues (synthesized, zero external samples)
        'dice_roll': ([(0, 420, .014, .22), (.045, 510, .013, .20), (.095, 380, .015, .24),
                       (.145, 590, .012, .18), (.20, 460, .016, .22), (.26, 350, .022, .19)],
                      .36, [(1, 1), (2.63, .40), (4.85, .22)]),
        'coin_flip': ([(0, 1760, .045, .22), (.04, 2349, .055, .18), (.09, 2637, .095, .16)],
                      .34, [(1, 1), (2.0, .26), (3.52, .14)]),
        'mine_gem': ([(0, 1046.5, .055, .22), (.055, 1318.5, .065, .20), (.11, 1567.98, .11, .21)],
                     .38, [(1, 1), (2.0, .24), (4.0, .10)]),
        'mine_hazard': ([(0, 138, .09, .30), (.06, 104, .13, .28), (.13, 82, .16, .24)],
                        .45, [(1, 1), (1.51, .42), (2.38, .22)]),
        'crash_launch': ([(0, 330, .06, .18), (.06, 440, .07, .20), (.12, 587.33, .08, .21), (.19, 880, .12, .22)],
                         .48, [(1, 1), (1.5, .28), (2.0, .20)]),
        'crash_cashout': ([(0, 783.99, .06, .22), (.065, 987.77, .07, .22), (.13, 1318.51, .14, .24)],
                          .44, [(1, 1), (2.0, .22), (3.0, .12)]),
        'limbo_pulse': ([(0, 440, .10, .20), (.07, 659.25, .12, .19), (.15, 880, .14, .17)],
                        .46, [(1, 1), (1.498, .32), (2.0, .18)]),
        'win_fanfare': ([(0, 523.25, .07, .22), (.075, 659.25, .07, .22), (.15, 783.99, .08, .23),
                         (.23, 1046.5, .16, .25), (.33, 1318.51, .18, .20)],
                        .72, [(1, 1), (2.0, .24), (3.0, .14)]),
    }
    for name, (notes, duration, overtones) in cues.items():
        subprocess.run([
            'ffmpeg', '-loglevel', 'error', '-y', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', 'pipe:0',
            '-c:a', 'libvorbis', '-q:a', '4', str(OUTPUT / f'{name}.ogg'),
        ], input=synthesize(notes, duration, overtones), check=True)
