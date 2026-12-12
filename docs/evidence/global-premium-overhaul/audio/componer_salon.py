"""Render the repository's original eight-bar loop. Python 3, NumPy and ffmpeg."""
import subprocess
import sys

import numpy as np

SR = 32_000
BEAT = 60 / 88
BOUNDS = round(32 * BEAT * SR)
LENGTH = BOUNDS / SR
MIX = np.zeros(BOUNDS)
RANDOM = np.random.default_rng(1081)

# Original voicings and melodic phrasing for the Royale room.
VOICINGS = [
    (53, (57, 60, 64, 67)), (50, (53, 57, 60, 64)),
    (55, (58, 62, 65, 69)), (48, (52, 57, 58, 62)),
    (53, (55, 57, 60, 64)), (51, (55, 58, 62, 65)),
    (50, (53, 57, 60, 65)), (48, (52, 55, 58, 64)),
]
MELODY = [
    (0.7, 69), (2.1, 72), (3.2, 76), (4.7, 77), (6.8, 72),
    (8.0, 74), (10.0, 69), (11.25, 70), (13.1, 69), (15.1, 67),
    (16.75, 69), (18.15, 72), (20.8, 74), (22.2, 70), (24.3, 69),
    (26.75, 65), (28.3, 67), (29.8, 64), (31.2, 67),
]


def add(start, wave):
    indexes = (round(start * SR) + np.arange(len(wave))) % BOUNDS
    MIX[indexes] += wave


def note(beat, value, duration, volume, bass=False):
    t = np.arange(round(duration * SR)) / SR
    phase = 2 * np.pi * 440 * 2 ** ((value - 69) / 12) * t
    attack = np.minimum(1, t / (0.014 if bass else 0.024))
    decay = np.exp(-t * (4.7 if bass else 5.5))
    release = np.minimum(1, (duration - t) / 0.12)
    harmonics = np.sin(phase) + 0.17 * np.sin(phase * 2) + 0.09 * np.sin(phase * 3)
    add(beat * BEAT, volume * harmonics * attack * decay * release)


for bar, (bass, chord) in enumerate(VOICINGS):
    for offset in (0.05, 2.24):
        for index, value in enumerate(chord):
            note(4 * bar + offset + index * 0.019, value, 1.2, 0.051)
    for offset, value in [(0, bass - 12), (1.68, bass - 5), (3.05, bass - 10)]:
        note(4 * bar + offset, value, 0.66, 0.14, True)
    for offset in (0.03, 1.02, 1.67, 2.04, 3.03, 3.67):
        t = np.arange(2100) / SR
        noise = RANDOM.standard_normal(t.size)
        brush = np.r_[0, np.diff(noise)] * np.minimum(1, t / 0.013) * np.exp(-t * 65)
        add((4 * bar + offset) * BEAT, brush * 0.012)

for beat, value in MELODY:
    note(beat, value, 0.84, 0.105)
dry = MIX.copy()
for delay, amount in [(0.086, 0.12), (0.16, 0.064), (0.31, 0.021)]:
    MIX += np.roll(dry, round(delay * SR)) * amount
MIX = np.rint(MIX * (0.62 / np.max(np.abs(MIX))) * 32767).astype('<i2')
subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 's16le', '-ac', '1', '-ar', str(SR),
                '-i', '-', '-c:a', 'libvorbis', '-q:a', '4', sys.argv[1]], input=MIX.tobytes(), check=True)
