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
        'slots_turn': ([(0, 660, .021, .18), (.062, 790, .034, .21), (.136, 990, .078, .23)],
                       .46, [(1, 1), (2.08, .2), (3.01, .15)]),
        'wheel_turn': ([(i * .022, 315 + i * 31, .01, .26) for i in range(12)],
                       .4, [(1, 1), (2.25, .28), (4, .18)]),
        'cards_deal': ([(0, 145, .02, .29), (.09, 170, .02, .24), (.178, 188, .02, .27)],
                       .29, [(1, 1), (2.9, .48), (6.1, .2)]),
        'round_end': ([(0, 522, .08, .25), (.08, 659, .09, .20), (.17, 783, .10, .23), (.25, 1045, .11, .17)],
                      .68, [(1, 1), (2.03, .22), (3.02, .12)]),
    }
    for name, (notes, duration, overtones) in cues.items():
        subprocess.run([
            'ffmpeg', '-loglevel', 'error', '-y', '-f', 's16le', '-ar', str(RATE), '-ac', '1', '-i', 'pipe:0',
            '-c:a', 'libvorbis', '-q:a', '4', str(OUTPUT / f'{name}.ogg'),
        ], input=synthesize(notes, duration, overtones), check=True)
