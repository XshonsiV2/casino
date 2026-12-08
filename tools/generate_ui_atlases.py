#!/usr/bin/env python3
"""Generate original Cobble Royale 2D GUI texture atlases and felts using pure Python (stdlib only).

Exclusively writes to src/main/resources/assets/cobbleroyale/textures/gui/.
Does NOT touch textures/block/ or textures/entity/ (owned by the 3D pipeline).
"""

from __future__ import annotations

import math
import os
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GUI_DIR = ROOT / "src" / "main" / "resources" / "assets" / "cobbleroyale" / "textures" / "gui"

# Master Cobble Royale Palette (R, G, B, A)
TRANSPARENT = (0, 0, 0, 0)
OBSIDIAN = (0x10, 0x12, 0x16, 255)
CHARCOAL = (0x19, 0x1C, 0x22, 255)
DARK_EMERALD = (0x10, 0x3E, 0x30, 255)
FELT_GREEN = (0x19, 0x53, 0x3D, 255)
ANTIQUE_GOLD = (0xC4, 0x9A, 0x52, 255)
BRIGHT_GOLD = (0xE8, 0xC7, 0x7A, 255)
PURE_GOLD = (0xFF, 0xEE, 0xA8, 255)
IVORY = (0xF1, 0xE7, 0xD3, 255)
IVORY_SHADE = (0xD8, 0xCA, 0xB0, 255)
WHITE = (0xFF, 0xFC, 0xF2, 255)
BURGUNDY = (0x64, 0x1F, 0x35, 255)
CRIMSON = (0xC4, 0x30, 0x45, 255)
CRIMSON_DARK = (0x7E, 0x19, 0x29, 255)
SAPPHIRE = (0x2E, 0x6B, 0xB8, 255)
SAPPHIRE_LIGHT = (0x66, 0xA6, 0xE8, 255)
EMERALD_BRIGHT = (0x3A, 0xA6, 0x6D, 255)
PLUM_DARK = (0x1B, 0x13, 0x28, 255)
PLUM_MID = (0x34, 0x22, 0x52, 255)
PLUM_LIGHT = (0x7B, 0x52, 0xAB, 255)
BRONZE = (0x8F, 0x62, 0x36, 255)
STEEL = (0x8C, 0x94, 0xA4, 255)
STEEL_DARK = (0x4A, 0x50, 0x5E, 255)
SKIN = (0xE8, 0xBE, 0x96, 255)
SKIN_SHADE = (0xC4, 0x94, 0x6E, 255)


class Canvas:
    def __init__(self, width: int, height: int, fill=TRANSPARENT):
        self.w = width
        self.h = height
        self.px = bytearray(width * height * 4)
        if fill != TRANSPARENT:
            self.fill_rect(0, 0, width, height, fill)

    def put(self, x: int, y: int, color):
        if 0 <= x < self.w and 0 <= y < self.h:
            i = (y * self.w + x) * 4
            r, g, b, a = color
            if a == 255 or self.px[i + 3] == 0:
                self.px[i:i + 4] = bytes((r, g, b, a))
            elif a > 0:
                inv = 255 - a
                self.px[i] = (r * a + self.px[i] * inv) // 255
                self.px[i + 1] = (g * a + self.px[i + 1] * inv) // 255
                self.px[i + 2] = (b * a + self.px[i + 2] * inv) // 255
                self.px[i + 3] = min(255, a + self.px[i + 3])

    def fill_rect(self, x: int, y: int, w: int, h: int, color):
        for py in range(y, y + h):
            for px in range(x, x + w):
                self.put(px, py, color)

    def stroke_rect(self, x: int, y: int, w: int, h: int, color):
        for px in range(x, x + w):
            self.put(px, y, color)
            self.put(px, y + h - 1, color)
        for py in range(y, y + h):
            self.put(x, py, color)
            self.put(x + w - 1, py, color)

    def fill_circle(self, cx: float, cy: float, r: float, color):
        r2 = r * r
        for py in range(int(math.floor(cy - r - 1)), int(math.ceil(cy + r + 1))):
            for px in range(int(math.floor(cx - r - 1)), int(math.ceil(cx + r + 1))):
                dx = px + 0.5 - cx
                dy = py + 0.5 - cy
                if dx * dx + dy * dy <= r2:
                    self.put(px, py, color)

    def draw_bitmap(self, ox: int, oy: int, rows: list[str], palette: dict[str, tuple[int, int, int, int]]):
        for r_idx, row in enumerate(rows):
            for c_idx, ch in enumerate(row):
                if ch in palette:
                    self.put(ox + c_idx, oy + r_idx, palette[ch])

    def save_png(self, path: Path):
        path.parent.mkdir(parents=True, exist_ok=True)
        raw = bytearray()
        stride = self.w * 4
        for y in range(self.h):
            raw.append(0)  # Filter type 0 (None)
            raw.extend(self.px[y * stride:(y + 1) * stride])

        def chunk(tag: bytes, data: bytes) -> bytes:
            crc = zlib.crc32(tag + data) & 0xFFFFFFFF
            return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

        ihdr = struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0)
        idat = zlib.compress(bytes(raw), level=9)
        png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")
        path.write_bytes(png)


def mix_rgb(c1, c2, t: float):
    return (
        int(c1[0] + (c2[0] - c1[0]) * t),
        int(c1[1] + (c2[1] - c1[1]) * t),
        int(c1[2] + (c2[2] - c1[2]) * t),
        255,
    )


def build_ui_icons():
    """256x32 atlas: 16 crisp 16x16 pixel-art icons (1px outer transparent margin)."""
    c = Canvas(256, 32)
    pal = {
        "k": OBSIDIAN,
        "c": CHARCOAL,
        "g": ANTIQUE_GOLD,
        "G": BRIGHT_GOLD,
        "w": WHITE,
        "i": IVORY,
        "s": IVORY_SHADE,
        "r": CRIMSON,
        "R": CRIMSON_DARK,
        "e": EMERALD_BRIGHT,
        "E": DARK_EMERALD,
        "b": SAPPHIRE,
        "B": SAPPHIRE_LIGHT,
        "p": PLUM_LIGHT,
        "m": STEEL,
        "d": STEEL_DARK,
        "u": BURGUNDY,
    }

    icons = [
        # 0: CHIP
        [
            ".....kkkkkk.....",
            "...kkGiiiiGkk...",
            "..kGiiGGGGiiGk..",
            ".kGiGrrrrrrGiGk.",
            ".kGiGrGwwGrGiGk.",
            "kGiiGrwGGwrGiiGk",
            "kGiiGrwGGwrGiiGk",
            "kGiiGrGwwGrGiiGk",
            ".kGiGrrrrrrGiGk.",
            ".kGiGrrrrrrGiGk.",
            "..kGiiGGGGiiGk..",
            "...kkGiiiiGkk...",
            ".....kkkkkk.....",
            "................",
        ],
        # 1: CARDS
        [
            "..kkkkkkk.......",
            ".kiiiiiiik......",
            ".kiGiiiikkkkk...",
            ".kiiiiikiiiiik..",
            ".kiiiikiiGiiiik.",
            ".kiiiikiirriiik.",
            ".kiiiikrrrrrrik.",
            ".kiiiikrrrrrrik.",
            ".kiiiik.rrrriik.",
            ".kiiiik..rriiik.",
            "..kkkkkiiiGiiik.",
            "......kiiiiiiik.",
            ".......kkkkkkk..",
            "................",
        ],
        # 2: BALANCE (coin stack)
        [
            "....kkkkkkkk....",
            "..kkGGGGGGGGkk..",
            ".kGwwwwGGGGGGgk.",
            ".kGGGGggggggggk.",
            "..kkkkkkkkkkkk..",
            ".kGGGGGGGGggggk.",
            "..kkkkkkkkkkkk..",
            ".kGGGGGGGGggggk.",
            "..kkkkkkkkkkkk..",
            ".kGGGGGGGGggggk.",
            ".kgggGGGGgggggk.",
            "..kkggggggggkk..",
            "....kkkkkkkk....",
            "................",
        ],
        # 3: PAYOUT (crown / trophy)
        [
            ".......kk.......",
            ".kk...kGGk...kk.",
            "kGGk..kwwk..kGGk",
            "kGGk.kGGGGk.kGGk",
            ".kGGkGGGGGGkGGk.",
            ".kGGGrGGGGGrGGk.",
            ".kGGGGGGGGGGGGk.",
            ".kGGGgGGGGgGGGk.",
            "..kggggggggggk..",
            "..kGGGGGGGGGGk..",
            "..kggggggggggk..",
            "..kkkkkkkkkkkk..",
            "................",
            "................",
        ],
        # 4: WAGER (coin + upward bet arrow)
        [
            ".......kk.......",
            "......kGGk......",
            ".....kGwwGk.....",
            "....kGGGGGGk....",
            "...kkkkGGkkkk...",
            "......kGGk......",
            "...kkkGGGGkkk...",
            "..kGiiGGGGiiGk..",
            ".kGiGeeeeeeGiGk.",
            ".kGiGeGwwGeGiGk.",
            "..kGiiGGGGiiGk..",
            "...kkkggggkkk...",
            "......kkkk......",
            "................",
        ],
        # 5: POT (stacked mixed chips)
        [
            "......kkkk......",
            "....kkGGGGkk....",
            "...kGwwGGGGgk...",
            "..kkkkkkkkkkkk..",
            ".krrGrrrrrrGrrk.",
            "krrrrrrrrrrrrrrk",
            "kbbbbGbbbbGbbbbk",
            "kbbbbbbbbbbbbbbk",
            "keeeeGeeeeGeeeek",
            "keeeeeeeeeeeeeek",
            ".kggggGGGGggggk.",
            "..kkkkkkkkkkkk..",
            "................",
            "................",
        ],
        # 6: SEAT (velvet casino chair)
        [
            "....kkkkkkkk....",
            "...krrrrrrrrk...",
            "...krRRrrRRrk...",
            "...krrrrrrrrk...",
            "...kGGGGGGGGk...",
            "..kggggggggggk..",
            "..kkkkkkkkkkkk..",
            "......kGGk......",
            "......kggk......",
            ".....kGGGGk.....",
            "....kggggggk....",
            "...kkkkkkkkkk...",
            "................",
            "................",
        ],
        # 7: SPECTATOR (eye)
        [
            "................",
            "................",
            "....kkkkkkkk....",
            "..kkiiiiiiiiKk..".replace("K", "k"),
            ".kiiiBBBBBBiiik.",
            "kiiiBBkwwkBBiiik",
            "kiiiBBkkkkBBiiik",
            "kiiiBBbbbbBBiiik",
            ".kiiiBBBBBBiiik.",
            "..kkiiiiiiiiKk..".replace("K", "k"),
            "....kkkkkkkk....",
            "................",
            "................",
            "................",
        ],
        # 8: PLAYER (trainer bust)
        [
            ".....kkkkkk.....",
            "....krrrrrrk....",
            "...krrrwwrrrk...",
            "...kkkkkkkkkk...",
            "....kiiiiiiik...",
            "....kikiiikik...",
            ".....kiiiiik....",
            "....kEkkkkEk....",
            "...kEEGGGGEEk...",
            "..kEEEGEEGEEEk..",
            "..kEEEEEEEEEEk..",
            "..kkkkkkkkkkkk..",
            "................",
            "................",
        ],
        # 9: SOUND_ON
        [
            ".......kk.......",
            "......kGgk..k...",
            ".....kGGgk...k..",
            "..kkkkGGgk.k..k.",
            ".kmmmkGGgk..k..k",
            ".kmddkGGgk..k..k",
            ".kmddkGGgk..k..k",
            ".kmddkGGgk..k..k",
            ".kmmmkGGgk..k..k",
            "..kkkkGGgk.k..k.",
            ".....kGGgk...k..",
            "......kGgk..k...",
            ".......kk.......",
            "................",
        ],
        # 10: SOUND_OFF
        [
            ".......kk.......",
            "......kGgk......",
            ".....kGGgk......",
            "..kkkkGGgk.rr.rr",
            ".kmmmkGGgk..rrr.",
            ".kmddkGGgk...r..",
            ".kmddkGGgk..rrr.",
            ".kmddkGGgk.rr.rr",
            ".kmmmkGGgk......",
            "..kkkkGGgk......",
            ".....kGGgk......",
            "......kGgk......",
            ".......kk.......",
            "................",
        ],
        # 11: CLOSE (X)
        [
            "................",
            "..kkk......kkk..",
            ".krrrk....krrrk.",
            ".krrrrk..krrrrk.",
            "..krrrrkkrrrrk..",
            "...krrrrrrrrk...",
            "....krrrrrrk....",
            "...krrrrrrrrk...",
            "..krrrrkkrrrrk..",
            ".krrrrk..krrrrk.",
            ".krrrk....krrrk.",
            "..kkk......kkk..",
            "................",
            "................",
        ],
        # 12: BACK (left arrow)
        [
            "................",
            "......kk........",
            ".....kGGk.......",
            "....kGGGk.......",
            "...kGGGGkkkkkk..",
            "..kGGGGGGGGGGGk.",
            ".kGwwwwGGGGGGGk.",
            "..kGGGGGGGGGGGk.",
            "...kGGGGkkkkkk..",
            "....kGGGk.......",
            ".....kGGk.......",
            "......kk........",
            "................",
            "................",
        ],
        # 13: INFO / PAYTABLE
        [
            "....kkkkkkkk....",
            "..kkGGGGGGGGkk..",
            ".kGGccccccccGGk.",
            ".kGc...ww...cGk.",
            "kGgc...ww...cgGk",
            "kGgc........cgGk",
            "kGgc...GG...cgGk",
            "kGgc...GG...cgGk",
            "kGgc...GG...cgGk",
            ".kGc..GGGG..cGk.",
            ".kGGccccccccGGk.",
            "..kkggggggggkk..",
            "....kkkkkkkk....",
            "................",
        ],
        # 14: ERROR (warning)
        [
            ".......kk.......",
            "......kGGk......",
            ".....kGrrGk.....",
            "....kGrwwrGk....",
            "....kGrwwrGk....",
            "...kGrrwwrrGk...",
            "...kGrrwwrrGk...",
            "..kGrrrwwrrrGk..",
            "..kGrrrrrrrrGk..",
            ".kGrrrrwwrrrrGk.",
            ".kGrrrrrrrrrrGk.",
            ".kGGGGGGGGGGGGk.",
            "..kkkkkkkkkkkk..",
            "................",
        ],
        # 15: CONNECTION (3 signal bars)
        [
            "................",
            "...........kkk..",
            "..........keeek.",
            "..........keeek.",
            "......kkk.keeek.",
            ".....keeekkeeek.",
            ".....keeekkeeek.",
            ".kkk.keeekkeeek.",
            "keeekkeeekkeeek.",
            "keeekkeeekkeeek.",
            "keeekkeeekkeeek.",
            "kkkkkkkkkkkkkkk.",
            "................",
            "................",
        ],
    ]

    for idx, bmp in enumerate(icons):
        ox = idx * 16 + 1
        oy = 1
        c.draw_bitmap(ox, oy, bmp, pal)

    c.save_png(GUI_DIR / "ui_icons.png")


def build_ui_chips():
    """128x32 atlas: 7 physical casino chips + Dealer button puck (16x16 each)."""
    c = Canvas(128, 32)
    chip_colors = [
        (IVORY, IVORY_SHADE, ANTIQUE_GOLD),       # 10
        (CRIMSON, CRIMSON_DARK, IVORY),           # 100
        (SAPPHIRE, (0x1D, 0x45, 0x7A, 255), IVORY),  # 1K
        (EMERALD_BRIGHT, DARK_EMERALD, BRIGHT_GOLD),  # 10K
        (CHARCOAL, OBSIDIAN, STEEL),              # 100K
        (PLUM_LIGHT, PLUM_MID, BRIGHT_GOLD),      # 1M
        (BRIGHT_GOLD, ANTIQUE_GOLD, WHITE),       # 10M
    ]
    for idx, (main, shade, inlay) in enumerate(chip_colors):
        cx = idx * 16 + 8.0
        cy = 8.0
        c.fill_circle(cx, cy, 6.8, OBSIDIAN)
        c.fill_circle(cx, cy, 5.8, main)
        c.fill_circle(cx, cy, 4.1, shade)
        c.fill_circle(cx, cy, 3.1, main)
        # 4 radial inlays
        ox = idx * 16
        for dx, dy in ((7, 2), (8, 2), (7, 13), (8, 13), (2, 7), (2, 8), (13, 7), (13, 8)):
            c.put(ox + dx, dy, inlay)
        # Center star dot
        c.fill_rect(ox + 7, 7, 2, 2, inlay)
        c.put(ox + 6, 5, WHITE)

    # Cell 7: Dealer puck ('D' in ivory + antique gold)
    ox = 7 * 16
    c.fill_circle(ox + 8.0, 8.0, 6.8, OBSIDIAN)
    c.fill_circle(ox + 8.0, 8.0, 5.8, ANTIQUE_GOLD)
    c.fill_circle(ox + 8.0, 8.0, 4.7, IVORY)
    d_glyph = [
        "kkk..",
        "k..k.",
        "k...k",
        "k...k",
        "k..k.",
        "kkk..",
    ]
    c.draw_bitmap(ox + 6, 5, d_glyph, {"k": OBSIDIAN})
    c.save_png(GUI_DIR / "ui_chips.png")


def build_ai_avatars():
    """144x24 atlas: 6 distinct 20x20 portraits inside 24x24 padded slots."""
    c = Canvas(144, 24)
    # (bg, trim, hat/hair, coat, accent)
    profiles = [
        (DARK_EMERALD, BRIGHT_GOLD, CRIMSON, FELT_GREEN, IVORY),       # 0: Human player
        ((0x20, 0x45, 0x6A, 255), STEEL, SAPPHIRE_LIGHT, SAPPHIRE, BRIGHT_GOLD),  # 1: Beginner
        (BURGUNDY, ANTIQUE_GOLD, CHARCOAL, (0x44, 0x16, 0x26, 255), PURE_GOLD),   # 2: Conservative
        (DARK_EMERALD, ANTIQUE_GOLD, BRONZE, CHARCOAL, EMERALD_BRIGHT),           # 3: Balanced
        (PLUM_MID, BRIGHT_GOLD, PLUM_LIGHT, PLUM_DARK, CRIMSON),                  # 4: Unpredictable
        (OBSIDIAN, PURE_GOLD, OBSIDIAN, CHARCOAL, BRIGHT_GOLD),                   # 5: Advanced
    ]
    for idx, (bg, trim, hat, coat, accent) in enumerate(profiles):
        ox = idx * 24 + 2
        oy = 2
        # Outer medal frame (20x20)
        c.fill_circle(ox + 10.0, oy + 10.0, 9.8, OBSIDIAN)
        c.fill_circle(ox + 10.0, oy + 10.0, 8.8, trim)
        c.fill_circle(ox + 10.0, oy + 10.0, 7.6, bg)
        # Shoulders / coat
        c.fill_rect(ox + 4, oy + 13, 12, 5, coat)
        c.fill_rect(ox + 8, oy + 13, 4, 5, accent)
        # Head
        c.fill_rect(ox + 6, oy + 6, 8, 7, SKIN)
        c.fill_rect(ox + 6, oy + 11, 8, 2, SKIN_SHADE)
        # Hat / hood / hair
        c.fill_rect(ox + 5, oy + 4, 10, 3, hat)
        c.fill_rect(ox + 7, oy + 3, 6, 2, hat)
        c.fill_rect(ox + 8, oy + 4, 4, 1, accent)
        # Eyes
        if idx == 5:
            # Advanced grandmaster: hooded with glowing gold eyes
            c.fill_rect(ox + 6, oy + 6, 8, 5, OBSIDIAN)
            c.fill_rect(ox + 7, oy + 8, 2, 1, PURE_GOLD)
            c.fill_rect(ox + 11, oy + 8, 2, 1, PURE_GOLD)
        elif idx == 4:
            # Unpredictable: domino mask
            c.fill_rect(ox + 6, oy + 7, 8, 3, OBSIDIAN)
            c.put(ox + 8, oy + 8, WHITE)
            c.put(ox + 11, oy + 8, WHITE)
        else:
            c.put(ox + 8, oy + 8, OBSIDIAN)
            c.put(ox + 11, oy + 8, OBSIDIAN)
            if idx == 2:
                # Conservative monocle
                c.stroke_rect(ox + 10, oy + 7, 3, 3, PURE_GOLD)
        # Crisp circular outline mask clean-up
        for py in range(20):
            for px in range(20):
                dx = px + 0.5 - 10.0
                dy = py + 0.5 - 10.0
                if dx * dx + dy * dy > 9.8 * 9.8:
                    c.put(ox + px, oy + py, TRANSPARENT)
    c.save_png(GUI_DIR / "ai_avatars.png")


def build_cards_atlas():
    """64x48 cards atlas keeping exact legacy UVs (0,0,20,28 front; 20,0,20,28 back; 0..31,32,8,8 suits)."""
    c = Canvas(64, 48)

    # 1. Card Front (0,0, 20x28)
    c.fill_rect(1, 0, 18, 28, OBSIDIAN)
    c.fill_rect(0, 1, 20, 26, OBSIDIAN)
    c.fill_rect(1, 1, 18, 26, IVORY)
    c.fill_rect(2, 1, 16, 1, WHITE)
    c.fill_rect(1, 2, 1, 24, WHITE)
    c.fill_rect(2, 26, 16, 1, IVORY_SHADE)
    c.fill_rect(18, 2, 1, 24, IVORY_SHADE)
    c.stroke_rect(2, 2, 16, 24, (0xE5, 0xDA, 0xC4, 255))

    # 2. Exclusive Cobble Royale V4.3 Crimson-Velvet & Gold Poké Ball Card Back (20,0, 20x28)
    bx = 20
    c.fill_rect(bx + 1, 0, 18, 28, OBSIDIAN)
    c.fill_rect(bx, 1, 20, 26, OBSIDIAN)
    c.fill_rect(bx + 1, 1, 18, 26, IVORY)
    c.fill_rect(bx + 2, 2, 16, 24, BURGUNDY)
    c.stroke_rect(bx + 2, 2, 16, 24, ANTIQUE_GOLD)
    c.stroke_rect(bx + 4, 4, 12, 20, BRIGHT_GOLD)
    # Art Déco crimson velvet diamond weave
    for y in range(5, 23):
        for x in range(5, 15):
            if (x + y) % 2 == 0:
                c.put(bx + x, y, CRIMSON_DARK)
    # Art Déco corner gold filigree dots
    for cx, cy in ((5, 5), (14, 5), (5, 22), (14, 22)):
        c.put(bx + cx, cy, PURE_GOLD)
    # Central Poké-Ball gold-rimmed medallion
    c.fill_circle(bx + 10.0, 14.0, 4.4, BRIGHT_GOLD)
    c.fill_circle(bx + 10.0, 14.0, 3.8, OBSIDIAN)
    for py in range(10, 18):
        for px in range(6, 14):
            dx = px + 0.5 - 10.0
            dy = py + 0.5 - 14.0
            if dx * dx + dy * dy <= 3.1 * 3.1:
                if py < 14:
                    c.put(bx + px, py, CRIMSON)
                elif py == 14:
                    c.put(bx + px, py, OBSIDIAN)
                else:
                    c.put(bx + px, py, IVORY)
    c.fill_rect(bx + 9, 13, 2, 2, PURE_GOLD)

    # 3. Four razor-sharp 8x8 suits at y=32 (CLUBS, DIAMONDS, HEARTS, SPADES)
    dark_pal = {"#": OBSIDIAN, "h": STEEL_DARK}
    red_pal = {"#": CRIMSON, "h": CRIMSON_DARK, "l": (0xE8, 0x6A, 0x7A, 255)}

    clubs = [
        "...##...",
        "..####..",
        ".##..##.",
        "########",
        "###hh###",
        ".#.##.#.",
        "...##...",
        "..####..",
    ]
    diamonds = [
        "...##...",
        "..#ll#..",
        ".##ll##.",
        "###ll###",
        "###hh###",
        ".##hh##.",
        "..####..",
        "...##...",
    ]
    hearts = [
        ".##..##.",
        "#ll##ll#",
        "#ll##ll#",
        "########",
        ".##hh##.",
        "..####..",
        "...##...",
        "........",
    ]
    spades = [
        "...##...",
        "..####..",
        ".######.",
        "########",
        "###hh###",
        ".#.##.#.",
        "...##...",
        "..####..",
    ]
    c.draw_bitmap(0, 32, clubs, dark_pal)
    c.draw_bitmap(8, 32, diamonds, red_pal)
    c.draw_bitmap(16, 32, hearts, red_pal)
    c.draw_bitmap(24, 32, spades, dark_pal)

    # Legacy mini chip stack at (32, 32, 12x16) for TableStage compatibility
    for i, col in enumerate((CRIMSON, SAPPHIRE, BRIGHT_GOLD)):
        y = 43 - i * 4
        c.fill_rect(33, y, 10, 4, OBSIDIAN)
        c.fill_rect(34, y + 1, 8, 2, col)

    c.save_png(GUI_DIR / "cards.png")


def build_slot_symbols():
    """128x32 atlas: five crisp 24x24 pixel-art symbols at x = 0, 24, 48, 72, 96."""
    c = Canvas(128, 32)

    def draw_ball(slot_idx: int, top_col, top_hi, band_acc=None, fins=None, chevron=False):
        ox = slot_idx * 24
        cx, cy = ox + 12.0, 12.0
        c.fill_circle(cx, cy, 10.2, OBSIDIAN)
        for py in range(2, 22):
            for px in range(2, 22):
                dx = px + 0.5 - 12.0
                dy = py + 0.5 - 12.0
                d2 = dx * dx + dy * dy
                if d2 <= 9.0 * 9.0:
                    if py < 11:
                        col = top_hi if (dx < -1.5 and dy < -2.0) else top_col
                        c.put(ox + px, py, col)
                    elif py <= 12:
                        c.put(ox + px, py, OBSIDIAN)
                    else:
                        c.put(ox + px, py, IVORY_SHADE if dy > 4.5 else IVORY)
        if fins:
            for (fx, fy) in ((5, 6), (6, 6), (6, 7), (7, 7), (7, 8), (18, 6), (17, 6), (17, 7), (16, 7), (16, 8)):
                c.put(ox + fx, fy, fins)
        if chevron:
            # Ultra Ball bold golden H/U bar
            c.fill_rect(ox + 7, 4, 2, 6, BRIGHT_GOLD)
            c.fill_rect(ox + 15, 4, 2, 6, BRIGHT_GOLD)
            c.fill_rect(ox + 9, 4, 6, 2, PURE_GOLD)
        # Center button
        c.fill_circle(cx, cy, 3.2, OBSIDIAN)
        c.fill_circle(cx, cy, 2.0, WHITE)
        c.put(ox + 11, 11, band_acc or IVORY_SHADE)
        # Specular shine
        c.fill_rect(ox + 7, 6, 2, 2, WHITE)

    # 0: Poké Ball
    draw_ball(0, CRIMSON, (0xE8, 0x56, 0x68, 255))
    # 1: Great Ball
    draw_ball(1, SAPPHIRE, SAPPHIRE_LIGHT, fins=CRIMSON)
    # 2: Ultra Ball
    draw_ball(2, CHARCOAL, STEEL_DARK, band_acc=BRIGHT_GOLD, chevron=True)

    # 3: Golden Berry (ox = 72)
    ox = 72
    c.fill_circle(ox + 12.0, 14.0, 7.6, OBSIDIAN)
    c.fill_circle(ox + 12.0, 14.0, 6.5, ANTIQUE_GOLD)
    c.fill_circle(ox + 11.2, 13.0, 5.2, BRIGHT_GOLD)
    c.fill_circle(ox + 9.5, 11.5, 2.2, PURE_GOLD)
    c.put(ox + 9, 10, WHITE)
    # Emerald stem & leaf
    c.fill_rect(ox + 11, 4, 2, 4, OBSIDIAN)
    c.fill_rect(ox + 12, 5, 1, 3, BRONZE)
    leaf = [
        "..kkk..",
        ".kEEEk.",
        "kEeeeEk",
        ".keeeEk",
        "..kkkk.",
    ]
    c.draw_bitmap(ox + 12, 3, leaf, {"k": OBSIDIAN, "E": DARK_EMERALD, "e": EMERALD_BRIGHT})

    # 4: Cobble Royale Jackpot Star (ox = 96)
    ox = 96
    cx, cy = ox + 12.0, 12.0
    for py in range(1, 23):
        for px in range(1, 23):
            dx = px + 0.5 - 12.0
            dy = py + 0.5 - 12.0
            ang = math.atan2(dy, dx) - math.pi / 2.0
            dist = math.hypot(dx, dy)
            # 5-point star radius envelope
            sector = ((ang % (2 * math.pi)) / (2 * math.pi / 5.0)) % 1.0
            t = abs(sector - 0.5) * 2.0
            outer_r = 4.6 + 5.8 * t
            if dist <= outer_r + 1.1:
                if dist > outer_r:
                    c.put(ox + px, py, OBSIDIAN)
                elif dist < 3.4:
                    c.put(ox + px, py, WHITE)
                elif dist < 5.6:
                    c.put(ox + px, py, PURE_GOLD)
                elif dy < 0:
                    c.put(ox + px, py, BRIGHT_GOLD)
                else:
                    c.put(ox + px, py, ANTIQUE_GOLD)

    c.save_png(GUI_DIR / "slot_symbols.png")


def build_marquee():
    """Pokédex Royale Art Déco header marquee in crimson lacquer, midnight obsidian, and brushed gold."""
    c = Canvas(96, 24)
    navy = (0x15, 0x10, 0x26, 255)
    c.fill_rect(2, 0, 92, 24, OBSIDIAN)
    c.fill_rect(0, 2, 96, 20, OBSIDIAN)
    c.fill_rect(2, 1, 92, 22, CRIMSON_DARK)
    c.fill_rect(3, 2, 90, 20, navy)
    c.stroke_rect(2, 1, 92, 22, ANTIQUE_GOLD)
    c.stroke_rect(4, 3, 88, 18, BRIGHT_GOLD)
    # Art Déco sunbeams & flanking gold chevrons
    for x in range(8, 36, 4):
        c.fill_rect(x, 6, 2, 12, BURGUNDY)
        c.fill_rect(96 - x - 2, 6, 2, 12, BURGUNDY)
    c.fill_rect(6, 5, 28, 2, ANTIQUE_GOLD)
    c.fill_rect(62, 5, 28, 2, ANTIQUE_GOLD)
    c.fill_rect(6, 17, 28, 2, ANTIQUE_GOLD)
    c.fill_rect(62, 17, 28, 2, ANTIQUE_GOLD)
    # Center Poké Ball crest medallion
    c.fill_circle(48.0, 12.0, 8.2, BRIGHT_GOLD)
    c.fill_circle(48.0, 12.0, 7.0, OBSIDIAN)
    for py in range(5, 19):
        for px in range(41, 55):
            dx = px + 0.5 - 48.0
            dy = py + 0.5 - 12.0
            if dx * dx + dy * dy <= 6.1 * 6.1:
                if py < 11:
                    c.put(px, py, CRIMSON)
                elif py <= 12:
                    c.put(px, py, OBSIDIAN)
                else:
                    c.put(px, py, IVORY)
    c.fill_circle(48.0, 12.0, 2.3, OBSIDIAN)
    c.fill_circle(48.0, 12.0, 1.4, PURE_GOLD)
    c.save_png(GUI_DIR / "marquee.png")


def build_felts():
    """Author Phase 7 Art Déco luxury felts with distinct Pokémon casino identities."""
    specs = {
        "slots": ((0x2E, 0x12, 0x28, 255), (0x1B, 0x0A, 0x1A, 255), BRIGHT_GOLD),
        "blackjack": ((0x12, 0x4E, 0x36, 255), (0x0A, 0x31, 0x22, 255), BRIGHT_GOLD),
        "poker": ((0x14, 0x1E, 0x44, 255), (0x0B, 0x11, 0x2A, 255), BRIGHT_GOLD),
        "european_roulette": ((0x14, 0x4B, 0x35, 255), (0x0B, 0x2E, 0x20, 255), CRIMSON),
        "american_roulette": ((0x18, 0x15, 0x22, 255), (0x0D, 0x0B, 0x14, 255), PURE_GOLD),
    }
    for design, (base, dark, edge) in specs.items():
        c = Canvas(64, 64, base)
        seam = mix_rgb(base, edge, 0.28)
        gold_seam = mix_rgb(base, ANTIQUE_GOLD, 0.34)
        dark_seam = mix_rgb(base, dark, 0.62)
        top = mix_rgb(base, edge, 0.08)
        c.fill_rect(0, 0, 64, 30, top)
        # Subtle luxury baize diagonal micro-weave
        for y in range(2, 62, 2):
            for x in range(2 + (y % 4 == 0), 62, 4):
                c.put(x, y, dark_seam)
        c.stroke_rect(1, 1, 62, 62, dark_seam)
        c.stroke_rect(2, 2, 60, 60, gold_seam)
        # Art Déco corner filigree chevrons
        for cx, cy in ((4, 4), (57, 4), (4, 57), (57, 57)):
            c.fill_rect(cx, cy, 3, 1, seam)
            c.fill_rect(cx, cy, 1, 3, seam)
        if design == "slots":
            # Pokédex Royale gold racing stripes
            for x in (6, 56):
                c.fill_rect(x, 6, 2, 52, gold_seam)
            for y in range(10, 56, 8):
                c.fill_rect(10, y, 44, 1, dark_seam)
        elif design == "blackjack":
            # Trainer Club curved gold insurance arc
            for x in range(8, 56):
                dy = int(((x - 32) ** 2) / 90)
                y = 48 - dy
                if 12 < y < 58:
                    c.put(x, y, gold_seam)
        elif design == "poker":
            # Elite Four octagonal lounge trim
            c.stroke_rect(6, 6, 52, 52, seam)
        elif design == "european_roulette":
            # Single-zero crimson/gold track bands
            for x in (6, 55):
                c.fill_rect(x, 8, 3, 48, seam)
        else:
            # Ultra Ball obsidian + gold double chevron stripes
            for i in range(0, 48, 12):
                c.fill_rect(6, 8 + i, 4, 2, seam)
                c.fill_rect(54, 8 + i, 4, 2, seam)
                c.fill_rect(8, 11 + i, 2, 2, gold_seam)
                c.fill_rect(54, 11 + i, 2, 2, gold_seam)
        c.save_png(GUI_DIR / ("felt_" + design + ".png"))


def main():
    build_ui_icons()
    build_ui_chips()
    build_ai_avatars()
    build_cards_atlas()
    build_slot_symbols()
    build_marquee()
    build_felts()
    print(f"Generated Cobble Royale 2D UI atlases in {GUI_DIR}")


if __name__ == "__main__":
    main()
