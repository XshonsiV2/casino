"""Generate the official Casinomon Royale 1.0.0 pixel-art mod icon (256x256 RGBA, 4x crisp 64x64 grid)."""

import math
from pathlib import Path
from PIL import Image

OUT = Path("src/main/resources/assets/cobbleroyale/icon.png")

# Art Déco Pokémon Luxury palette (Casinomon Royale)
TRANSPARENT = (0, 0, 0, 0)
OBSIDIAN = (14, 11, 22, 255)
MIDNIGHT = (22, 16, 36, 255)
MIDNIGHT_DOT = (36, 26, 56, 255)
DEEP_NAVY = (28, 22, 48, 255)
GOLD_DARK = (128, 86, 26, 255)
GOLD_MID = (206, 152, 54, 255)
GOLD_BRIGHT = (245, 208, 106, 255)
GOLD_SPEC = (255, 240, 178, 255)
CRIMSON_DARK = (132, 24, 38, 255)
CRIMSON = (206, 42, 60, 255)
CRIMSON_LIGHT = (244, 104, 116, 255)
IVORY = (245, 236, 218, 255)
IVORY_SHADE = (196, 182, 158, 255)
IVORY_DARK = (142, 128, 112, 255)
SAPPHIRE = (72, 162, 245, 255)
EMERALD = (56, 198, 132, 255)


def main():
    size = 64
    img = Image.new("RGBA", (size, size), TRANSPARENT)
    px = img.load()

    # 1. Chamfered octagonal plaque (margin 2, chamfer 8)
    for y in range(size):
        for x in range(size):
            dx = min(x, size - 1 - x)
            dy = min(y, size - 1 - y)
            if dx < 2 or dy < 2 or (dx + dy) < 11:
                continue
            # Outer obsidian hairline
            if dx == 2 or dy == 2 or (dx + dy) == 11:
                px[x, y] = OBSIDIAN
            # Outer gold bevel frame (2px)
            elif dx in (3, 4) or dy in (3, 4) or (dx + dy) in (12, 13):
                if (x + y) < size - 2 and (dx == 3 or dy == 3 or (dx + dy) == 12):
                    px[x, y] = GOLD_BRIGHT
                elif dx == 4 or dy == 4 or (dx + dy) == 13:
                    px[x, y] = GOLD_MID
                else:
                    px[x, y] = GOLD_DARK
            # Inner obsidian groove
            elif dx == 5 or dy == 5 or (dx + dy) == 14:
                px[x, y] = OBSIDIAN
            else:
                # Subtle radial gradient + Art Déco diamond pin-dot pattern
                dist = math.hypot(x - 31.5, y - 35.5)
                base = DEEP_NAVY if dist < 24 else MIDNIGHT
                if (x + y) % 6 == 0 and (x - y) % 6 == 0:
                    base = MIDNIGHT_DOT
                px[x, y] = base

    # Inner Art Déco corner stars
    for cx, cy in ((10, 10), (53, 10), (10, 53), (53, 53)):
        px[cx, cy] = GOLD_SPEC
        for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            px[cx + ox, cy + oy] = GOLD_BRIGHT

    # 2. Central Poké Ball Luxury Casino Chip Medallion (center 31.5, 36.5)
    cx, cy = 31.5, 36.5
    r_outer = 20.2
    r_gold = 18.6
    r_inner_rim = 15.6
    r_ball = 14.5

    for y in range(size):
        for x in range(size):
            dx = x - cx
            dy = y - cy
            d = math.hypot(dx, dy)
            if d > r_outer:
                continue
            if d > r_gold:
                px[x, y] = OBSIDIAN
            elif d > r_inner_rim:
                # 8 casino chip notches around the golden bezel
                ang = (math.degrees(math.atan2(dy, dx)) + 360.0) % 45.0
                if 17.0 <= ang <= 28.0:
                    px[x, y] = IVORY if dy < 0 else IVORY_SHADE
                else:
                    px[x, y] = GOLD_BRIGHT if (dx + dy) < 0 else GOLD_MID
                    if d > r_gold - 0.9 and (dx + dy) > 4:
                        px[x, y] = GOLD_DARK
            elif d > r_ball:
                px[x, y] = OBSIDIAN
            else:
                # Poké Ball interior
                if abs(dy) <= 1.8:
                    px[x, y] = OBSIDIAN
                elif dy < 0:
                    # Upper crimson dome with glossy crescent highlight
                    hl = math.hypot(dx + 4.8, dy + 6.2)
                    if hl < 3.0 and d < 12.6:
                        px[x, y] = CRIMSON_LIGHT
                    elif d > 11.8 and dx > 2:
                        px[x, y] = CRIMSON_DARK
                    else:
                        px[x, y] = CRIMSON
                else:
                    # Lower ivory pearl dome with gentle bottom shading
                    if d > 11.4 and dy > 3:
                        px[x, y] = IVORY_DARK
                    elif d > 9.4 and dx > 1:
                        px[x, y] = IVORY_SHADE
                    else:
                        px[x, y] = IVORY

    # Center gold-rimmed Poké Ball button
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - cx, y - cy)
            if d <= 6.2:
                if d > 5.0:
                    px[x, y] = OBSIDIAN
                elif d > 3.5:
                    px[x, y] = GOLD_BRIGHT if (x - cx + y - cy) < 0 else GOLD_MID
                elif d > 2.8:
                    px[x, y] = GOLD_DARK
                else:
                    px[x, y] = GOLD_SPEC if (x - cx < -0.5 and y - cy < -0.5) else IVORY

    # 3. Royal Gold 3-Point Crown Crest sitting atop the medallion (y = 7..17, x = 19..44)
    crown_rows = [
        # (y, [(x1, x2, color), ...])
        (7,  [(31, 32, OBSIDIAN)]),
        (8,  [(30, 33, OBSIDIAN), (31, 32, GOLD_SPEC)]),
        (9,  [(20, 22, OBSIDIAN), (29, 34, OBSIDIAN), (41, 43, OBSIDIAN),
              (21, 21, GOLD_SPEC), (30, 33, GOLD_BRIGHT), (42, 42, GOLD_SPEC)]),
        (10, [(19, 24, OBSIDIAN), (28, 35, OBSIDIAN), (39, 44, OBSIDIAN),
              (20, 23, GOLD_BRIGHT), (29, 34, GOLD_BRIGHT), (40, 43, GOLD_BRIGHT),
              (31, 32, GOLD_SPEC)]),
        (11, [(19, 44, OBSIDIAN),
              (20, 25, GOLD_BRIGHT), (28, 35, GOLD_BRIGHT), (38, 43, GOLD_BRIGHT),
              (26, 27, OBSIDIAN), (36, 37, OBSIDIAN)]),
        (12, [(20, 43, OBSIDIAN),
              (21, 42, GOLD_MID), (21, 24, GOLD_BRIGHT), (29, 34, GOLD_BRIGHT), (39, 42, GOLD_BRIGHT),
              (31, 32, CRIMSON)]),
        (13, [(20, 43, OBSIDIAN),
              (21, 42, GOLD_MID), (24, 25, SAPPHIRE), (30, 33, CRIMSON), (38, 39, EMERALD)]),
        (14, [(21, 42, OBSIDIAN),
              (22, 41, GOLD_BRIGHT), (24, 25, SAPPHIRE), (31, 32, CRIMSON_LIGHT), (38, 39, EMERALD)]),
        (15, [(21, 42, OBSIDIAN),
              (22, 41, GOLD_DARK), (23, 40, GOLD_MID)]),
        (16, [(22, 41, OBSIDIAN)]),
    ]
    for y, spans in crown_rows:
        for x1, x2, col in spans:
            for x in range(x1, x2 + 1):
                px[x, y] = col

    # Scale 4x nearest-neighbor for ultra-crisp 256x256 icon
    final = img.resize((256, 256), Image.Resampling.NEAREST)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    final.save(OUT, format="PNG", optimize=True)
    print(f"Generated Casinomon Royale icon: {OUT} ({final.size[0]}x{final.size[1]}, {OUT.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
