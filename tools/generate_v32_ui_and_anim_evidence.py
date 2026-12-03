"""Generate V3.2 UI plates (es_es, en_us, 4-state Crash telemetry) & Animation evidence."""

from collections import defaultdict
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
import math
import sys

from PIL import Image, ImageDraw, ImageFont

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))
from generate_grand_v3_ui import TITLES, ICONS  # noqa: E402
from grand_v3_classics import roulette_pockets  # noqa: E402
from grand_v3_expansion import boule_pockets  # noqa: E402
from grand_v3_mesh import ROOT, ASSET, MANIFEST, Mesh, assembly, read  # noqa: E402
from grand_v3_render import VIEWS, viewport, canvas, pane as render_pane  # noqa: E402
from grand_v32_blender_studio import invoke_blender  # noqa: E402

SRC = ROOT / "src/client/java/com/xshonsi/cobbleroyale/client"
QA_ROOT = ROOT / "art/runtime_qa/grand_v3.2"
W, H = 480, 268
SCALE = 2
PAPER, INK, GOLD, MUTED = "#15191f", "#f6ead1", "#d6b079", "#c3b7a8"


def load_font(size, bold=False, serif=False):
    name = "DejaVuSerif-Bold.ttf" if serif else ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf")
    for base in ("/usr/share/fonts/TTF", "/usr/share/fonts/truetype/dejavu", "/usr/share/fonts/dejavu"):
        p = Path(base) / name
        if p.exists():
            return ImageFont.truetype(str(p), size)
    return ImageFont.load_default()


def layouts(width=W, height=H):
    files = (SRC / "ui/layout/UiRect.java", SRC / "screen/grand/GrandLayout.java", ROOT / "tools/VerifyGrandLayout.java")
    with TemporaryDirectory() as path:
        run(["/usr/lib/jvm/java-21-openjdk/bin/javac", "-d", path, *map(str, files)], check=True)
        report = run(
            ["/usr/lib/jvm/java-21-openjdk/bin/java", "-cp", path, "VerifyGrandLayout", "--export", str(width), str(height)],
            capture_output=True, text=True, check=True,
        ).stdout
    views = defaultdict(lambda: defaultdict(list))
    for row in report.splitlines():
        key, role, name, x, y, w, h = row.split("\t")
        views[key][role].append((name, tuple(map(int, (x, y, w, h)))))
    return views


def pretty(code):
    return code[:-1] + dict(C="♣", D="♦", H="♥", S="♠")[code[-1]]


def crash_curve(elapsed_ticks, current_basis):
    # Matches CrashHandler.altitudeForElapsed(t) and GrandPresentationAdapter.buildConfirmedCrashCurve
    if elapsed_ticks <= 0:
        return [1.0]
    pts = []
    for t in range(elapsed_ticks + 1):
        val = math.exp(0.0145 * t)
        pts.append(min(current_basis / 100.0, max(1.0, val)))
    pts[-1] = max(1.0, current_basis / 100.0)
    return pts


def draw_pane(draw, box, fill, rim="#ae8657", radius=2):
    x, y, w, h = box
    draw.rounded_rectangle(
        (x * SCALE, y * SCALE, (x + w) * SCALE - 1, (y + h) * SCALE - 1),
        radius=radius * SCALE, fill=fill, outline=rim, width=SCALE,
    )


def draw_label(draw, box, words, anchor="middle", fill=INK, size=9, y_offset=0):
    x, y, w, h = box
    text_font = load_font(size * SCALE, bold=True)
    if w <= 0 or h <= 0:
        return
    if draw.textlength(words, font=text_font) > (w - 4) * SCALE:
        while words and draw.textlength(words + "…", font=text_font) > (w - 4) * SCALE:
            words = words[:-1]
        words += "…"
    xx = {"left": x + 3, "middle": x + w / 2, "right": x + w - 3}[anchor]
    draw.text(
        (xx * SCALE, (y + h / 2 + y_offset) * SCALE), words,
        font=text_font, fill=fill, anchor={"left": "lm", "middle": "mm", "right": "rm"}[anchor],
    )


def paste_symbol(image, box, path, icon):
    idx = ICONS.index(icon)
    x, y, w, h = box
    u, v = (idx % 8) * 16, (idx // 8) * 16
    with Image.open(path) as atlas:
        glyph = atlas.crop((u, v, u + 16, v + 16))
    glyph = glyph.resize((w * SCALE, h * SCALE), Image.Resampling.NEAREST)
    image.paste(glyph, (x * SCALE, y * SCALE), glyph)


def draw_crash_graph(draw, rect, pts, eject_mult=None, crashed=False):
    # Faithful V3.2 GrandTableScreen.drawCrashGraph() representation
    x, y, w, h = rect
    draw_pane(draw, rect, "#0b1118", rim="#c99f57", radius=2)
    pad_l, pad_r, pad_t, pad_b = 26, 8, 8, 12
    gx0, gy0 = (x + pad_l) * SCALE, (y + pad_t) * SCALE
    gx1, gy1 = (x + w - pad_r) * SCALE, (y + h - pad_b) * SCALE
    gw, gh = max(1, gx1 - gx0), max(1, gy1 - gy0)
    max_mult = max(2.2, max(pts) * 1.25)
    log_max = math.log(max_mult)

    def y_for(mult):
        norm = math.log(max(1.0, mult)) / max(1e-4, log_max)
        return int(gy1 - max(0.0, min(1.0, norm)) * gh)

    # Logarithmic gridlines (1x, 2x, 5x, 15x, 60x)
    f_grid = load_font(7 * SCALE, bold=True)
    for ref in (1.0, 2.0, 5.0, 15.0, 60.0):
        if ref <= max_mult * 1.02:
            ry = y_for(ref)
            draw.line((gx0, ry, gx1, ry), fill="#223344", width=SCALE)
            draw.text((gx0 - 4 * SCALE, ry), f"{ref:g}×", fill="#8ea4b8", font=f_grid, anchor="rm")
    draw.line((gx0, gy0, gx0, gy1), fill="#567085", width=SCALE)
    draw.line((gx0, gy1, gx1, gy1), fill="#567085", width=SCALE)

    # Shaded area under confirmed curve + 2px polyline + tip beacon
    n = len(pts)
    poly = []
    for i, val in enumerate(pts):
        px = gx0 if n == 1 else int(gx0 + (i / (n - 1)) * gw * 0.92)
        py = y_for(val)
        poly.append((px, py))
    fill_col = "#4a1b27" if crashed else "#1c4a47"
    line_col = "#e55866" if crashed else "#f2d28b"
    if len(poly) >= 2:
        area_poly = [(poly[0][0], gy1), *poly, (poly[-1][0], gy1)]
        draw.polygon(area_poly, fill=fill_col)
        draw.line(poly, fill=line_col, width=2 * SCALE)
    # Rocket tip marker
    tx, ty = poly[-1]
    tip_col = "#ff6874" if crashed else "#9be4bd"
    draw.ellipse((tx - 4 * SCALE, ty - 4 * SCALE, tx + 4 * SCALE, ty + 4 * SCALE), fill=tip_col, outline="#ffffff", width=SCALE)

    # Eject marker (emerald dashed horizontal reference)
    if eject_mult is not None and eject_mult >= 1.0:
        ey = y_for(eject_mult)
        for sx in range(gx0, gx1, 8 * SCALE):
            draw.line((sx, ey, min(gx1, sx + 4 * SCALE), ey), fill="#59d49d", width=SCALE)
        draw.text((gx1 - 3 * SCALE, ey - 5 * SCALE), f"Eject ×{eject_mult:.2f}", fill="#6be6ae", font=f_grid, anchor="rm")


def render_v32_screen(key, view, lang, snap_override=None, mode="normal", crash_extra=None):
    fixture = read(ROOT / "docs/v3/fixtures" / (key + ".json"))
    snap = snap_override or next(iter(fixture["sampleSnapshots"].values()))
    pub, priv = snap["publicFields"], snap["privateFields"]
    public, private = snap["publicCards"], snap["privateCards"]
    points = snap["sessionPoints"]
    cards = lambda values: [(pretty(c), "", "card") for c in values]
    cover = ("", "lock", "hidden")
    hidden_card = (lang["screen.cobbleroyale.grand.covered"], "card_back", "hidden")
    empty = None
    meter = None

    if key == "coin_flip":
        tiles = [(lang["screen.cobbleroyale.grand.heads"], "crown", "revealed" if pub["result_side"] == "crown" else "display"),
                 (lang["screen.cobbleroyale.grand.tails"], "sun", "revealed" if pub["result_side"] == "crest" else "display")]
    elif key == "hilo":
        tiles = [(lang["screen.cobbleroyale.grand.up"], "up", "display"), *cards(public[:1]),
                 (lang["screen.cobbleroyale.grand.down"], "down", "display")]
    elif key == "chuck_a_luck":
        dice = pub.get("dice", "").split(",")
        tiles = [(symbol, ICONS[int(symbol) + 6], "revealed") if symbol.isdigit() else cover for symbol in dice[:3]]
        tiles += (3 - len(tiles)) * [cover]
        tiles.extend((str(n), ICONS[n + 6], "selected" if str(n) == priv.get("own_selection") else "display") for n in range(1, 7))
    elif key == "red_dog":
        spread = lang["screen.cobbleroyale.grand.spread"] % pub.get("spread", "")
        tiles = [*cards(public[:1]), *(cards(public[2:3]) or [(spread, "card_back", "display")]),
                 *(cards(public[1:2]) or [hidden_card])]
    elif key == "fan_tan":
        tiles = [(str(n), "check" if str(n) == pub.get("winning_sector") else "star",
                  "revealed" if str(n) == pub.get("winning_sector") else "display") for n in range(1, 5)]
    elif key == "andar_bahar":
        tiles = [empty, empty, *(cards(public[:1]) or [hidden_card]), empty, empty]
        dealt = public[1:]
        start = pub.get("starting_side", "andar")
        for side in ("andar", "bahar"):
            hand = cards(dealt[(0 if side == start else 1)::2][:4])
            tiles.append((f"{side.title()} ({pub.get(side + '_count', '0')})",
                          "check" if side == pub.get("matched_side") else "star", "display"))
            tiles += hand + [empty] * (4 - len(hand))
    elif key == "boule":
        tiles = [(str(n), "ball" if str(n) == pub.get("winning_sector") else "crown" if n == 5 else "star",
                  "revealed" if str(n) == pub.get("winning_sector") else "display") for n in range(1, 10)]
    elif key in ("stud", "omaha"):
        board = cards(public[:5])
        hand = cards(private[:(5 if key == "stud" else 4)])
        tiles = board + [hidden_card] * (5 - len(board))
        hand_size = 5 if key == "stud" else 4
        tiles += hand + [empty] * (hand_size - len(hand))
        if key == "omaha":
            tiles.append((lang["screen.cobbleroyale.grand.pot_value"] % pub.get("pot", ""), "crown", "display"))
    elif key == "mines":
        tiles = [("", "diamond", "revealed") if c == "S" else ("", "danger", "error") if c == "H"
                 else ("", "cover", "display") for c in pub.get("board_mask", "." * 25)]
    elif key == "limbo":
        target = int(pub["target_basis"]) / 100
        result = int(pub["result_basis"]) / 100 if pub.get("result_basis") else None
        meter = ("bar", math.log10(target) / 2, None if result is None else math.log10(result) / 2)
        tiles = [(f"×{target:.2f}", "target", "selected"), (f"×{result:.2f}" if result else "—", "star", "display")]
    else:
        alt_basis = int(pub.get("current_altitude_basis", "100"))
        elapsed = int(pub.get("elapsed_ticks", crash_extra.get("elapsed", 110) if crash_extra else 110))
        crashed = bool(crash_extra.get("crashed", False)) if crash_extra else (snap["phase"] == "SHOWING")
        eject = crash_extra.get("eject") if crash_extra else None
        pts = crash_curve(elapsed, alt_basis)
        meter = ("crash_graph", pts, eject, crashed)
        design = "error" if crashed else ("selected" if eject else "revealed")
        tiles = [(f"×{alt_basis / 100:.2f}", "rocket", design)]

    image = Image.new("RGB", (W * SCALE, H * SCALE), "#101317")
    draw = ImageDraw.Draw(image)
    box = lambda role: view[role][0][1]
    draw_pane(draw, box("shell"), "#191c22")
    stage = box("stage")
    draw_pane(draw, stage, "#253842")
    x, y, w, h = stage
    atlas_path = ROOT / ASSET / "textures/gui/grand_v3"
    index = list(TITLES).index(key)
    u, v = (index % 4) * 64, (index // 4) * 64
    with Image.open(atlas_path / "baize.png") as atlas:
        board = atlas.crop((u, v, u + 64, v + 64)).resize(((w - 4) * SCALE, (h - 4) * SCALE), Image.Resampling.NEAREST)
    image.paste(board, ((x + 2) * SCALE, (y + 2) * SCALE))

    # V3.2 Header: left title + right-aligned Free points / Puntos gratis pill badge!
    hx, hy, hw, hh = box("header")
    badge_text = lang["screen.cobbleroyale.grand.free_mode_badge"]
    badge_w = int(draw.textlength(badge_text, font=load_font(8 * SCALE, bold=True)) / SCALE) + 12
    draw_label(draw, (hx, hy, hw - badge_w - 6, hh), lang["screen.cobbleroyale.grand." + key], "left", size=10)
    badge_box = (hx + hw - badge_w - 2, hy + 2, badge_w, hh - 4)
    draw_pane(draw, badge_box, "#1d3834", rim="#69b894", radius=2)
    draw_label(draw, badge_box, badge_text, "middle", fill="#b7f0d4", size=7)

    for caption, rect in view["caption"]:
        draw_label(draw, rect, lang["screen.cobbleroyale.grand." + caption], "left", size=8)

    if mode != "offline":
        for tile, (_, rect) in zip(tiles, view["tile"]):
            if tile is None:
                continue
            value, icon, design = tile
            fill = {"hidden": "#0c0e12", "display": "#2a4442", "revealed": "#346249",
                    "selected": "#624724", "error": "#6e2233", "card": "#f1e7d3"}[design]
            draw_pane(draw, rect, fill, "#e8c77a" if design == "selected" else "#c49a52", 3 if key in ("coin_flip", "boule") else 1)
            tx, ty, tw, th = rect
            if icon and (th >= 24 or not value):
                size = min(16, tw - 4, th - (12 if value else 2))
                if size >= 5:
                    paste_symbol(image, (tx + (tw - size) // 2, ty + (th - size - (8 if value else 0)) // 2, size, size),
                                 atlas_path / "instruments.png", icon)
            if value:
                color = "#8b2940" if value.endswith(("♥", "♦")) else "#191c22" if design == "card" else INK
                draw_label(draw, rect, value, fill=color, y_offset=7 if icon and th >= 24 else 0)
        if meter is not None:
            rect = box("meter")
            if meter[0] == "crash_graph":
                draw_crash_graph(draw, rect, meter[1], eject_mult=meter[2], crashed=meter[3])
            else:
                draw_pane(draw, rect, "#0c0e12")
                mx, my, mw, mh = rect
                line = (my + mh // 2) * SCALE
                draw.line(((mx + 3) * SCALE, line, (mx + mw - 3) * SCALE, line), fill="#666152", width=SCALE)
                for sample, b in zip(meter[1:], ("#e9d6a3", "#f2e5ce")):
                    if sample is not None:
                        mark = (mx + 3 + sample * (mw - 7)) * SCALE
                        draw.line((mark, (my + 3) * SCALE, mark, (my + mh - 3) * SCALE), fill=b, width=2 * SCALE)

    rx, ry, rw, rh = box("readout")
    notice = (
        lang["screen.cobbleroyale.grand.disconnected"] if mode == "offline" else
        lang["screen.cobbleroyale.grand.pending"] if mode == "pending" else
        lang.get("casino.cobbleroyale.v3.phase." + snap["phase"].lower(), snap["phase"])
    )
    draw_label(draw, (rx, ry, rw // 2, rh), notice, "left", fill="#e6aeaa" if mode == "offline" else INK)
    if mode != "offline":
        draw_label(draw, (rx + rw // 2, ry, rw // 2, rh), lang["screen.cobbleroyale.grand.session_points"] % points, "right", fill=GOLD)
        # Render controls
        labels = []
        skip_ids = {"flip", "guess", "select_number", "select_sector", "select_side", "reveal"}
        for control in snap["controls"]:
            action = control["actionId"]
            opt = control["optionHint"]
            if action in skip_ids or (action == "select_zone" and opt.startswith("number:")):
                continue
            if action == "select_zone" and opt.startswith("outside:"):
                labels.append(lang["screen.cobbleroyale.grand." + opt.split(":")[1]])
            elif action == "launch":
                labels.extend((lang["screen.cobbleroyale.grand.target_down"],
                               lang["screen.cobbleroyale.grand.target_up"],
                               lang["casino.cobbleroyale.v3.action.launch"]))
            else:
                val = lang.get("casino.cobbleroyale.v3.action." + action,
                               lang.get("casino.cobbleroyale.action." + action, action))
                labels.append(val + (" " + opt if opt and opt.isdigit() else ""))
        for name, (_, rect) in zip(labels, view["control"]):
            draw_pane(draw, rect, "#3c393e" if mode == "pending" else "#2e4b48")
            draw_label(draw, rect, name, size=8)
    return image


def build_ui_sheets(geo):
    for locale, subtitle in (
        ("es_es", "RENDER OFFLINE UI V3.2 · Coordenadas reales GrandLayout + insignia 'Puntos gratis' + gráfica Crash · es_es"),
        ("en_us", "OFFLINE UI RENDER V3.2 · Real GrandLayout coordinates + 'Free points' badge + Crash telemetry graph · en_us"),
    ):
        lang = read(ROOT / ASSET / f"lang/{locale}.json")
        key_modes = [(k, "normal") for k in TITLES] + [("mines", "pending"), ("crash", "offline")]
        cols = 2
        tile_w, tile_h = W * SCALE, H * SCALE
        rows = (len(key_modes) + cols - 1) // cols
        result, draw = canvas((2 * tile_w + 83, 128 + rows * (tile_h + 30)), f"Grand UX V3.2  /  Pantallas ({locale})", subtitle)
        for i, (key, mode) in enumerate(key_modes):
            r, c = divmod(i, cols)
            x, y = 27 + c * (tile_w + 29), 128 + r * (tile_h + 30)
            if mode != "normal":
                draw.text((x + 5, y - 18), "Pending / En espera" if mode == "pending" else "Offline / Desconexión",
                          font=load_font(12, bold=True), fill=MUTED)
            extra = {"elapsed": 130, "eject": 2.40, "crashed": False} if (key == "crash" and mode == "normal") else None
            snap_ov = None
            if key == "crash" and mode == "normal":
                snap_ov = {
                    "phase": "PLAYING", "sessionPoints": 120,
                    "publicFields": {"current_altitude_basis": "645", "elapsed_ticks": "130"},
                    "privateFields": {}, "publicCards": [], "privateCards": [],
                    "controls": [{"actionId": "stop", "optionHint": ""}],
                }
            result.paste(render_v32_screen(key, geo[key], lang, snap_override=snap_ov, mode=mode, crash_extra=extra), (x, y))
        out = QA_ROOT / f"06_interfaces/interfaces_v3.2_{locale}.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        result.save(out, format="PNG", optimize=True)
        print(f"Wrote UI sheet: {out}")

    # 4-state Crash live flight UI sequence sheet
    lang_es = read(ROOT / ASSET / "lang/es_es.json")
    states = [
        ("1. En plataforma (lobby / ×1.00)",
         {"phase": "lobby", "sessionPoints": 100, "publicFields": {"current_altitude_basis": "100", "elapsed_ticks": "0"},
          "privateFields": {}, "publicCards": [], "privateCards": [],
          "controls": [{"actionId": "board", "optionHint": ""}, {"actionId": "launch_now", "optionHint": ""}]},
         {"elapsed": 0, "eject": None, "crashed": False}),
        ("2. Ascenso temprano en vivo (playing / ×1.85 · t=42 ticks)",
         {"phase": "playing", "sessionPoints": 100, "publicFields": {"current_altitude_basis": "185", "elapsed_ticks": "42"},
          "privateFields": {}, "publicCards": [], "privateCards": [],
          "controls": [{"actionId": "stop", "optionHint": ""}]},
         {"elapsed": 42, "eject": None, "crashed": False}),
        ("3. Ascenso alto con eyección marcada (playing / ×6.45 · Eject ×3.20)",
         {"phase": "playing", "sessionPoints": 132, "publicFields": {"current_altitude_basis": "645", "elapsed_ticks": "130"},
          "privateFields": {}, "publicCards": [], "privateCards": [],
          "controls": [{"actionId": "leave", "optionHint": ""}]},
         {"elapsed": 130, "eject": 3.20, "crashed": False}),
        ("4. Impacto / cierre de ronda (showing / ×12.40)",
         {"phase": "showing", "sessionPoints": 132, "publicFields": {"current_altitude_basis": "1240", "elapsed_ticks": "175"},
          "privateFields": {}, "publicCards": [], "privateCards": [],
          "controls": [{"actionId": "board", "optionHint": ""}]},
         {"elapsed": 175, "eject": 3.20, "crashed": True}),
    ]
    tile_w, tile_h = W * SCALE, H * SCALE
    board, draw = canvas((2 * tile_w + 83, 2 * tile_h + 190),
                         "Crash · Royale Launch — Secuencia de Telemetría UI V3.2",
                         "RENDER OFFLINE UI V3.2 · Reconstrucción fiel de GrandTableScreen + GrandPresentationAdapter (sin extrapolar futuros ticks)")
    for i, (cap, snap_ov, extra) in enumerate(states):
        r, c = divmod(i, 2)
        x, y = 27 + c * (tile_w + 29), 132 + r * (tile_h + 34)
        draw.text((x + 4, y - 20), cap, font=load_font(13, bold=True), fill=GOLD)
        board.paste(render_v32_screen("crash", geo["crash"], lang_es, snap_override=snap_ov, crash_extra=extra), (x, y))
    out_c = QA_ROOT / "06_interfaces/crash_ui_states_v3.2.png"
    board.save(out_c, format="PNG", optimize=True)
    print(f"Wrote Crash 4-state UI sheet: {out_c}")


def build_animation_evidence():
    # 1. Full 17-game poses sheet V3.2
    euro = roulette_pockets(False)[0]
    america = roulette_pockets(True)[0]
    boule = list(boule_pockets())
    cases = (
        ("crash", "result", 1240, "V3.2 ascenso logarítmico ×12,40"),
        ("slots", "motion", 0, "Palanca abatida y carretes en giro"),
        ("slots", "result", 0, "Cuadrícula 3 × 3 asentada"),
        ("coin_flip", "result", 0, "Cara corona · código 0"),
        ("coin_flip", "result", 1, "Cara emblema · código 1"),
        ("european_roulette", "result", euro.index(17), "Casilla 17 · bola asentada"),
        ("american_roulette", "result", america.index(37), "Casilla 00 · bola asentada"),
        ("boule", "result", boule.index(5), "Sector 5 · bola asentada"),
        ("chuck_a_luck", "result", (2, 4, 6), "Dados 2 · 4 · 6 en jaula"),
        ("mines", "authored", 13, "Compuerta abierta + gema segura #13"),
        ("fan_tan", "result", 3, "Cubierta alzada + 3 cuentas de marfil"),
        ("limbo", "result", 500, "Aguja barrida en ×5,00"),
        ("blackjack", "author_clip", 0, "Reparto animado de carta"),
        ("poker", "author_clip", 0, "Reparto comunitario"),
        ("omaha", "author_clip", 0, "Reparto comunitario imperial"),
        ("hilo", "author_clip", 0, "Volteo de carta central"),
        ("red_dog", "author_clip", 0, "Atriles de límites"),
        ("andar_bahar", "author_clip", 0, "Reparto alterno Andar/Bahar"),
        ("stud", "author_clip", 0, "Carta pública del crupier"),
    )
    board, draw = canvas(
        (1400, 118 + 216 * len(cases)),
        "Grand Royale V3.2  /  Animaciones y Poses (17 Juegos · 58 Grupos)",
        "RENDER OFFLINE DE MODELOS JAVA V3.2 · Reposo vs. estado animado/resuelto · Sincronizado con GrandAssemblyRenderer V3.2",
    )
    f_h = load_font(15, bold=True)
    for i, (key, scenario, result, label) in enumerate(cases):
        y = 108 + i * 216
        doc = read(ROOT / MANIFEST / (key + ".json"))
        draw.text((30, y), f"{doc['name']}  ({key})", font=f_h, fill=INK)
        idle, action = assembly(ROOT, key), assembly(ROOT, key, scenario, result)
        framing = Mesh.join((idle, action))
        look, right = ((0, 0, -1), None) if key in ("slots", "coin_flip", "limbo") else VIEWS[0][1:]
        for x, mesh, tag in ((30, idle, "Reposo"), (713, action, label)):
            art = viewport(ROOT, mesh, (657, 180), look, right, framing=framing)
            render_pane(board, draw, (x, y + 24), (657, 180), art, tag)
    out_p = QA_ROOT / "05_animation/poses_v3.2.png"
    out_p.parent.mkdir(parents=True, exist_ok=True)
    board.save(out_p, format="PNG", optimize=True)
    print(f"Wrote 17-game poses sheet: {out_p}")

    # 2. 4-frame Blender Cycles 3D Crash Rocket Ascent Sequence!
    frames = [
        ("idle", "0", "1. Plataforma (×1,00 · +0,0 vox)"),
        ("result", "250", "2. Ascenso inicial (×2,50 · +5,8 vox)"),
        ("result", "1000", "3. Vuelo medio (×10,00 · +14,6 vox)"),
        ("result", "4500", "4. Altitud máxima (×45,00 · +24,1 vox)"),
    ]
    with TemporaryDirectory() as tmp:
        tmp_path = Path(tmp)
        imgs = []
        for idx, (scen, var, cap) in enumerate(frames):
            fdir = tmp_path / f"f{idx}"
            invoke_blender(
                "--worker-mode", "hero_shot",
                "--work-dir", fdir,
                "--samples", "16",
                "--scenario", scen,
                "--variant", var,
                "--keys", "crash",
            )
            imgs.append((Image.open(fdir / "crash/iso.png").convert("RGB"), cap))

    seq_board = Image.new("RGB", (1600, 1220), "#10161D")
    sdraw = ImageDraw.Draw(seq_board)
    sdraw.line((24, 18, 1576, 18), fill="#C9A25E", width=2)
    sdraw.text((26, 28), "Crash · Royale Launch — Secuencia 3D de Ascenso del Cohete V3.2", fill="#F4E7CC", font=load_font(28, serif=True))
    sdraw.text((26, 66), "RENDER OFFLINE BLENDER 5.3.0 CYCLES · Desplazamiento logarítmico 0–26 vóxeles coincidente con GrandVisualPose.rocketTravelVoxels()", fill="#B6BCC4", font=load_font(13))
    for i, (im, cap) in enumerate(imgs):
        r, c = divmod(i, 2)
        x, y = 26 + c * 782, 102 + r * 552
        fitted = im.resize((764, 520), Image.Resampling.LANCZOS)
        seq_board.paste(fitted, (x, y))
        sdraw.rounded_rectangle((x - 1, y - 1, x + 765, y + 521), radius=6, outline="#5C4D3E", width=2)
        sdraw.rectangle((x, y, x + 764, y + 28), fill="#0D1117")
        sdraw.text((x + 12, y + 6), cap, fill="#DFBE77", font=load_font(14, bold=True))
    out_seq = QA_ROOT / "05_animation/crash_flight_sequence_v3.2.png"
    seq_board.save(out_seq, format="PNG", optimize=True)
    print(f"Wrote Crash 3D flight sequence: {out_seq}")


if __name__ == "__main__":
    geo = layouts()
    build_ui_sheets(geo)
    build_animation_evidence()
