"""Original regional equipment and furnishings fitted to the Grand assembly contracts."""

from dataclasses import replace

from PIL import Image, ImageDraw

from grand_v3_geometry import MATERIALS, profile, raster_disc, terraces

CERAMIC = "league_ceramic"
GRAPHITE = "league_graphite"
STEEL = "league_steel"
CORAL = "league_coral"
CYAN = "league_cyan"
WOOD = "apricorn"
MOSS = "canopy"
NIGHT = "night_blue"
IRIS = "psychic_violet"
MINERAL = "excavation_slate"
BRONZE = "observatory_bronze"
PATINA = "observatory_patina"
FOAM = "lounge_teal"
SAND = "expedition_canvas"
MATERIALS.update({
    # Phase 7 Master Art Déco Pokémon Luxury Material Palette
    CERAMIC: ("f4ede0", "porcelain"),        # Warm Luxury Ivory Marble
    GRAPHITE: ("13162a", "metal"),           # Midnight Obsidian Steel
    STEEL: ("d9ab4c", "metal"),              # Brushed Art Déco Gold
    CORAL: ("c9283b", "porcelain"),          # Poké Ball Royal Crimson
    CYAN: ("48c8eb", "light"),               # Electric Cyan Crystal
    WOOD: ("5b2d22", "wood"),                # Noble Mahogany
    MOSS: ("165c3e", "cloth"),               # Emerald Club Baize
    NIGHT: ("172046", "cloth"),              # Midnight Royal Navy
    IRIS: ("4b2575", "cloth"),               # Royal Amethyst Velvet
    MINERAL: ("1e1834", "stone"),            # Obsidian Plum Slate
    BRONZE: ("e8be5a", "metal"),             # Polished Burnished Gold
    PATINA: ("281a4e", "metal"),             # Deep Psychic Indigo
    FOAM: ("821d33", "cloth"),               # Crimson Royal Velvet
    SAND: ("f2e5cb", "cloth"),               # Champagne Ivory Velvet
    "rose_ceramic": ("e6be5c", "metal"),     # Brushed Royal Gold Trim
    "moss_ceramic": ("175e40", "porcelain"), # Deep Emerald Enamel
    "ember_clay": ("a82432", "porcelain"),   # Volcanic Fire Crimson
    "amber_enamel": ("f7d168", "metal"),     # Bright Radiant Gold
    "moon_enamel": ("9ec5ff", "light"),      # Starlight Crystal Glow
    "sun_enamel": ("f2be52", "metal"),       # Solar Burnished Gold
    "aura_ceramic": ("14524a", "porcelain"), # Alola Resort Emerald
    "launch_blue": ("1e1640", "porcelain"),  # Celestial Midnight Indigo
    "terminal_blue": ("1a244c", "porcelain"),# Royal Navy Lacquer
    "ore_crystal": ("4be8ff", "light"),      # Underground Radiant Cyan Gem
    "magnet_blue": ("1e4a8c", "porcelain"),  # Voltaic Sapphire
    "museum_plaster": ("4f241f", "wood"),    # Polished Mahogany Cabinet
    # Dedicated Phase 7 Pokémon Art Déco accents
    "gold_filigree": ("f5cf68", "metal"),
    "crimson_lacquer": ("a81d31", "porcelain"),
    "ultra_obsidian": ("14131d", "stone"),
    "psychic_glow": ("d06cff", "light"),
    "magenta_glow": ("f058c8", "light"),
    "teak_wood": ("7a4528", "wood"),
    "emerald_baize": ("156241", "cloth"),
    "royal_navy_baize": ("18244e", "cloth"),
    "jade_lacquer": ("17644b", "porcelain"),
    "fire_glow": ("ff8a3d", "light"),
})

# Base, shell, rim, and playing surface. Saturated paints used for game outcomes keep their IDs.
REGIONAL_SURFACES = {
    "slots": (GRAPHITE, "crimson_lacquer", "gold_filigree", "crimson_lacquer"),
    "blackjack": (GRAPHITE, WOOD, "gold_filigree", "emerald_baize"),
    "poker": (GRAPHITE, WOOD, "gold_filigree", "royal_navy_baize"),
    "omaha": (GRAPHITE, IRIS, "gold_filigree", IRIS),
    "american_roulette": ("ultra_obsidian", "ultra_obsidian", "amber_enamel", "ultra_obsidian"),
    "european_roulette": (GRAPHITE, WOOD, "gold_filigree", "emerald_baize"),
    "coin_flip": (GRAPHITE, WOOD, "amber_enamel", FOAM),
    "chuck_a_luck": (GRAPHITE, "magnet_blue", "gold_filigree", NIGHT),
    "hilo": (GRAPHITE, "crimson_lacquer", "gold_filigree", FOAM),
    "red_dog": (GRAPHITE, "ember_clay", "amber_enamel", "emerald_baize"),
    "fan_tan": (GRAPHITE, "crimson_lacquer", "amber_enamel", "emerald_baize"),
    "andar_bahar": (MINERAL, IRIS, "gold_filigree", FOAM),
    "boule": (GRAPHITE, WOOD, "amber_enamel", "royal_navy_baize"),
    "stud": (GRAPHITE, "teak_wood", "gold_filigree", "emerald_baize"),
    "mines": (GRAPHITE, MINERAL, "ore_crystal", MINERAL),
    "limbo": (GRAPHITE, PATINA, "gold_filigree", IRIS),
    "crash": (GRAPHITE, "launch_blue", "gold_filigree", "launch_blue"),
    "royale_reception": (GRAPHITE, CERAMIC, "gold_filigree", FOAM),
    "royale_chandelier": (GRAPHITE, "gold_filigree", "amber_enamel", "opal"),
    "royale_automaton_grand": (GRAPHITE, "crimson_lacquer", "gold_filigree", CERAMIC),
    "royale_settee": (WOOD, FOAM, "gold_filigree", FOAM),
    "royale_screen": (GRAPHITE, WOOD, "gold_filigree", FOAM),
    "royale_column": (GRAPHITE, CERAMIC, "gold_filigree", NIGHT),
    "royale_floor_lamp": (GRAPHITE, "gold_filigree", "amber_enamel", "opal"),
    "royale_vitrine": (GRAPHITE, WOOD, "gold_filigree", FOAM),
    "royale_carpet": (GRAPHITE, FOAM, "amber_enamel", FOAM),
    "royale_sign_royale": (GRAPHITE, "crimson_lacquer", "gold_filigree", FOAM),
    "royale_sign_classic": (GRAPHITE, "terminal_blue", "gold_filigree", NIGHT),
    "royale_sign_cards": (GRAPHITE, IRIS, "gold_filigree", NIGHT),
    "royale_sign_mechanisms": (GRAPHITE, PATINA, "gold_filigree", NIGHT),
    "royale_table_perch": (GRAPHITE, WOOD, "gold_filigree", FOAM),
}


def regional_surfaces(model):
    base, shell, rim, field = REGIONAL_SURFACES[model.key]
    finishes = {
        "ebony": base, "walnut": shell, "walnut_end": shell, "amberwood": WOOD,
        "porphyry": shell, "marble": CERAMIC, "ash": STEEL, "ivory": CERAMIC,
        "brass": rim, "brass_dark": STEEL, "nickel": STEEL, "copper": shell,
        "oxblood": field, "lake": field, "felt": field, "burgundy": field,
    }
    # Do not recolor encoded outcomes, exposed wheel tracks, dice pips or playing-card faces.
    protected = ("Baize/", "Wheel/", "Select/", "Deck/face selection", "Deck/selection pips")
    model.boxes = [
        replace(part, material=finishes.get(part.material, part.material))
        if not part.name.startswith(protected) and not (
            part.bone and not part.name.startswith(("Rocket/", "Lever/", "Reel", "Observatory/"))
        ) else part
        for part in model.boxes
    ]


def remove(model, *prefixes):
    model.boxes = [part for part in model.boxes if part.bone or not part.name.startswith(prefixes)]


def shell(model, name, parts):
    for label, material, *bounds in parts:
        model.box(f"{name}/{label}", material, *bounds)


def diamond(model, name, cx, cy, z, radius, material):
    for step in range(-radius + 1, radius):
        width = radius - abs(step)
        model.box(name, material, cx-width, cy+step-.5, z, cx+width, cy+step+.5, z+.6)


def slots(model):
    remove(model, "Cabinet/crown scroll", "Cabinet/scroll trim", "Cabinet/crown jewel", "Marquee/sunburst")
    shell(model, "Prismatic hood", (
        ("face panel", CYAN, 6.5, 40.5, 7.3, 24, 42.3, 11),
        ("coral top", "rose_ceramic", 5.5, 42.3, 8.4, 25, 44.1, 19),
        ("forward step", "terminal_blue", 8.5, 44.1, 10.5, 22, 46.1, 24.5),
        ("rear heat sink", GRAPHITE, 9.5, 27, 30, 22.5, 34, 31.8),
        ("cyan access plate", CYAN, 4, 7.6, 1.3, 12, 12.5, 3.2),
        ("coral access plate", CORAL, 20.6, 7.6, 1.3, 27.5, 12.5, 3.2),
    ))
    for y, left, right in ((33, 3.1, 5.8), (36.5, 2.7, 6.8), (39.2, 1.8, 7.4)):
        model.box("Prismatic hood/left cheek", CYAN, left, y, 7, right, y+2.7, 17)
        model.box("Prismatic hood/right cheek", "rose_ceramic", 30-right, y, 7.4, 30-left, y+2.7, 17)


def blackjack(model):
    remove(model, "Salon/plinth relief")
    for x, sign in ((15, -1), (65, 1)):
        for j in range(5):
            cx = x + sign*j*2
            model.box("Canopy/structural leaf", "moss_ceramic", cx-2.2, 10+j, 23-j,
                      cx+2.2, 13+j, 29+j)
        model.box("Canopy/trunk grain", WOOD, x-2.5, 3, 20.1, x+2.5, 13, 24)
    for x in (8, 72):
        raster_disc(model, "Canopy/end-seat marker", x, 21, 27.8, 2.3, 1.3, .22,
                    "rose_ceramic", step=.55)
    shell(model, "Canopy/bloom", (
        ("dealer stem", "moss_ceramic", 38, 21, 40, 42, 27, 43.5),
        ("east petal", "rose_ceramic", 42, 24, 39.5, 46.5, 28.5, 44),
        ("west petal", "rose_ceramic", 33.5, 24, 39.5, 38, 28.5, 44),
        ("raised core", CORAL, 37, 25, 39, 43, 29.7, 44.4),
        ("pollen", "amber_enamel", 38, 26.1, 38.8, 42, 28.2, 39.2),
    ))


def poker(model):
    remove(model, "Crown/drum pedestal", "Crown/pedestal reed", "Crown/central escutcheon",
           "Crown/pedestal span", "Crown/span filet")
    for x in (33, 79):
        terraces(model, "Lunar/foot", x, 33, (
            (0, 2.0, 12, 9.5, GRAPHITE), (2, 4, 10.5, 8, NIGHT),
            (4, 12.7, 8.7, 6.2, GRAPHITE), (12.7, 16.8, 13.7, 9, NIGHT),
        ))
        for z in (26.15, 39.25):
            raster_disc(model, "Lunar/crescent socket", x, 8.0, z, 4.8, 3.65,
                        .8, "amber_enamel", axis="z", step=1.0)
    model.box("Lunar/underbeam", NIGHT, 32, 14.5, 29, 80, 17, 37)


def omaha(model):
    remove(model, "Imperial/tower sconce", "Imperial/piers inlaid plaque")
    model.boxes = [
        replace(part, material=CERAMIC)
        if part.name.startswith(("Joinery/inlaid rim", "Imperial/copper rail")) else part
        for part in model.boxes
    ]
    for x in (28, 84):
        model.box("Psychic/pier gem socket", GRAPHITE, x-4.3, 3.8, 22.5, x+4.3, 12.2, 25.2)
        diamond(model, "Psychic/pier gemstone", x, 8, 22.1, 4, "rose_ceramic")
        diamond(model, "Psychic/pier gemstone facet", x, 8, 21.8, 2, "moon_enamel")
        diamond(model, "Psychic/pod crystal", x-15 if x < 50 else x+15,
                28, 39.2, 3, "moon_enamel")
    for x in (13, 99):
        model.box("Psychic/corbel bridge", CERAMIC, x-4, 26.7, 25.5, x+4, 28.15, 39.1)


def american_roulette(model):
    remove(model, "Liberty/turret crest", "Liberty/brass crown")
    shell(model, "Voltaic case", (
        ("upper ceramic face", CERAMIC, 11.3, 10, 13.7, 36.7, 14.5, 34.1),
        ("lower ceramic red", CORAL, 12.2, 5.25, 13.9, 35.8, 10, 34.25),
        ("joint shadow", GRAPHITE, 11.8, 9.75, 13.4, 36.2, 10.25, 34),
        ("upper rear console", CERAMIC, 18, 29.9, 39.9, 30.2, 31.5, 43.6),
    ))
    diamond(model, "Voltaic case/terminal", 24, 9, 13.08, 3, CYAN)


def european_roulette(model):
    remove(model, "Continental/cabinet", "Continental/case lock")
    for y, radius, height, material in (
        (0, 10.2, 2.2, GRAPHITE), (2.2, 10, 3.8, CORAL), (6, 9.1, 6.3, CERAMIC),
        (12.3, 10.3, 2.4, STEEL),
    ):
        raster_disc(model, "Energy cell/cylindrical pedestal", 24, y, 24,
                    radius, 0, height, material, step=1.7)
    for z in (16, 31.8):
        model.box("Energy cell/diagnostic port", CYAN, 20, 7.6, z, 28, 9.55, z+1.4)


def coin_flip(model):
    remove(model, "Mint/crown turret", "Mint/crown collar", "Mint/crown spire", "Mint/crest",
           "Mint/bearing gear tooth", "Mint/gear tooth")
    shell(model, "Apricorn press", (
        ("left knee", WOOD, 10, 42.5, 21.1, 18, 54.5, 31.3),
        ("right knee", WOOD, 46, 42.5, 21.1, 54, 54.5, 31.3),
        ("press head", "amber_enamel", 21.5, 54.8, 18.6, 42.5, 60.3, 24),
        ("serial plate", GRAPHITE, 26, 56.2, 18.4, 38, 58.7, 18.8),
    ))
    for sign in (-1, 1):
        for i in range(5):
            cx = 32 + sign*(19.75 - i*2.9)
            top = 47.5+i*2.9
            model.box("Apricorn press/stepped arch rib", WOOD, cx-2.6, top-4.2, 21.1,
                      cx+2.6, min(59.9, top+2.1), 31.7)
            model.box("Apricorn press/face liner", "amber_enamel", cx-2.4, top-3.2, 20.8,
                      cx+2.4, top-1.95, 21.2)
    model.box("Apricorn press/chuck housing", GRAPHITE, 27.9, 51.7, 23.1, 36.1, 55.6, 30)
    model.box("Apricorn press/chuck collar", STEEL, 29.1, 51.15, 24, 34.9, 52.2, 29)
    for x in (12, 52):
        model.box("Apricorn press/inspection latch", CYAN, x-1.1, 33, 20.2, x+1.1, 35, 21.4)


def chuck_a_luck(model):
    remove(model, "Suspension/finial", "Suspension/crest")
    cage_surfaces = {"copper": "magnet_blue", "gold": CERAMIC, "brass": STEEL, "brass_dark": GRAPHITE}
    model.boxes = [replace(part, material=cage_surfaces[part.material]) if part.bone == "cage" else part
                   for part in model.boxes]
    for x, sign, field in ((16, -1, CORAL), (64, 1, "magnet_blue")):
        outer = x + sign*3
        inner = x - sign*5
        model.box("Magnetic fork/insulated spine", STEEL, outer-2.6, 25.5, 24, outer+2.6, 56, 32)
        for y, material in ((26, CERAMIC), (45.5, field)):
            model.box("Magnetic fork/return arm", STEEL, min(inner, outer)-1.5, y, 24,
                      max(inner, outer)+1.5, y+5.1, 32)
            model.box("Magnetic fork/pole shoe", material, inner-2.2, y-.6, 23.2, inner+2.2, y+5.7, 32)
        model.box("Magnetic fork/name plate", GRAPHITE, outer-2.1, 34.9, 23.4, outer+2.1, 39, 24.3)
        model.box("Magnetic fork/name insert", field, outer-1.3, 36.3, 23.1, outer+1.3, 37.35, 23.5)


def hilo(model):
    remove(model, "Duel/backplate finial", "Duel/rear relief")
    for cx, field, high in ((16.5, CORAL, True), (47.5, "magnet_blue", False)):
        model.box("Opposed terminal/backshell", field, cx-4, 24, 36, cx+4, 29.9, 38.8)
        model.box("Opposed terminal/back polarity", CERAMIC, cx-2.4, 26.3, 38.8, cx+2.4, 27.5, 39.2)
        if high:
            model.box("Opposed terminal/back plus", CERAMIC, cx-.6, 24.7, 38.8, cx+.6, 29.1, 39.2)
            model.box("Opposed terminal/stepped cap", field, cx-3, 31.3, 32, cx+3, 32, 36.2)
    model.box("Opposed terminal/middle status panel", GRAPHITE, 28.5, 18, 24.1, 35.5, 19.4, 27.2)


def red_dog(model):
    remove(model, "Crest/hound relief")
    for x, sign in ((15, -1), (65, 1)):
        for j in range(3):
            cx = x + sign*j*2.5
            model.box("Hearth/mane baffle", "amber_enamel" if j == 0 else "ember_clay",
                      cx-1.65, 17.6, 14.3+j, cx+1.65, 23.5-j*1.65, 24.1+j)
    diamond(model, "Hearth/hot enamel", 40, 9, 21.4, 3, "amber_enamel")


def fan_tan(model):
    remove(model, "Screen/lattice", "Screen/rear lattice", "Screen/post lantern", "Screen/pagoda")
    model.boxes = [
        replace(part, material="ember_clay" if part.material == "jade" else BRONZE)
        if part.name.startswith(("Counting/jade bowl", "Chamber/main plinth")) and
        part.material in ("jade", "gold") else part
        for part in model.boxes if part.bone != "bowl_cover"
    ]
    model.bone = "bowl_cover"
    for index, (y, radius, height) in enumerate(((22, 7.8, .75), (22.75, 7.15, 1.35),
                                                 (24.1, 5.9, 1.1), (25.2, 4.3, .8))):
        raster_disc(model, "Thermal exchange/shell course", 40, y, 27, radius, 0, height,
                    WOOD if index % 2 else "ember_clay", step=.75)
    for x in (36.3, 40, 43.7):
        model.box("Thermal exchange/shell seam", "amber_enamel", x-.34, 25.18, 24.6,
                  x+.34, 26.2, 29.4)
    for x in (34.6, 45.4):
        model.box("Thermal exchange/lift shoe", BRONZE, x-.85, 22.1, 31.5, x+.85, 23.55, 34.6)
        model.box("Thermal exchange/lift sleeve", STEEL, x-.95, 22.45, 33.2, x+.95, 23.34, 34.75)
    model.bone = None
    for x in (34.6, 45.4):
        model.box("Thermal exchange/lift frame shoe", GRAPHITE, x-1.05, 18, 33.3, x+1.05, 19.3, 35.25)
        model.box("Thermal exchange/lift guide", STEEL, x-.37, 19.3, 33.85, x+.37, 29.4, 34.4)
        model.box("Thermal exchange/lift stop", "amber_enamel", x-.57, 29.4, 33.6, x+.57, 30.12, 34.65)

    model.box("Thermal exchange/manifold", "ember_clay", 19, 22.3, 37.8, 60, 27.8, 40.2)
    for x in range(23, 60, 5):
        model.box("Thermal exchange/air slot", GRAPHITE, x, 24, 37.4, x+2.3, 26.1, 38.05)
    for x in (19.2, 59.8):
        model.box("Thermal exchange/heat shield", "amber_enamel", x-1.25, 27.8, 36.7, x+1.25, 30.4, 40.4)


def andar_bahar(model):
    remove(model, "Andar/crest", "Bahar/stepped diamond")
    for x, material, radial in ((26, "sun_enamel", True), (70, "moon_enamel", False)):
        model.box("Eclipse/support", BRONZE, x-3.2, 19, 31, x+3.2, 26.5, 35.2)
        raster_disc(model, "Eclipse/disc" if radial else "Eclipse/lunar arc",
                    x, 25.5, 30.4, 5.8, 0 if radial else 3.8, 1.2, material, axis="z", step=1.3,
                    coverage=None if radial else lambda dx, dy: dx < .5 or abs(dy) > 4)
    model.box("Eclipse/mineral spine", MINERAL, 38.5, 15.5, 21, 57.5, 18.4, 40)


def boule(model):
    remove(model, "Wheel crown/crest")
    for x, z, width, depth in ((28, 14.5, 4.5, 3), (28, 59, 4.5, 2),
                               (6.5, 37, 2, 4.5), (49.5, 37, 2, 4.5),
                               (12.5, 21.5, 3.8, 2.5), (43.5, 21.5, 3.8, 2.5),
                               (12.5, 52.5, 3.8, 2.5), (43.5, 52.5, 3.8, 2.5)):
        model.box("Harbor compass/case fin", "amber_enamel", x-width, 21.35, z-depth,
                  x+width, 23.5, z+depth)
    model.box("Harbor compass/jewel mount", GRAPHITE, 21, 20, 58.5, 35, 34.5, 61.2)
    diamond(model, "Harbor compass/sea glass", 28, 29, 57.95, 4, CYAN)


def stud(model):
    remove(model, "Dealer/sovereign fan", "Court/inlaid front panel")
    for x in (10.5, 85.5):
        model.box("Aura/primary wing", GRAPHITE, x-4, 14.8, 19.5, x+4, 17.4, 34)
        model.box("Aura/upper wing", "aura_ceramic", x-3, 17.3, 21.5, x+3, 19.1, 32.3)
        model.box("Aura/wing badge socket", GRAPHITE, x-2.75, 18.9, 26.2, x+2.75, 19.5, 32.4)
        model.box("Aura/wing badge enamel", "mark_aura_field", x-2.65, 19.5, 26.35,
                  x+2.65, 19.68, 32.25)
    for start, sign in ((6.1, 1), (89.9, -1)):
        for j in range(4):
            tip = start + sign*j*1.25
            model.box("Aura/faceted lateral tip", "aura_ceramic", tip-1.25, 16.2+j*.55,
                      26.5-j*1.4, tip+1.25, 17.6+j*.58, 26.5+j*1.7+1.25)
    model.box("Aura/dealer panel", "aura_ceramic", 38, 24.1, 40.25, 58, 29.1, 41.6)
    diamond(model, "Aura/research insignia", 48, 26.6, 39.72, 2, CYAN)


def mines(model):
    remove(model, "Vault/sunburst crest", "Vault/guard lamp", "Vault/pier rib")
    for x in (11.8, 67.2):
        for offset, height, material in ((-1.7, 4.7, IRIS), (0, 6.2, "ore_crystal"), (1.7, 5.1, IRIS)):
            cx = x + offset
            model.box("Excavation/crystal foot", MINERAL, cx-1.25, 24.5, 66.9, cx+1.25, 26, 70.2)
            model.box("Excavation/crystal prism", material, cx-.92, 25.8, 67.35,
                      cx+.92, 24.5+height, 69.7)
            model.box("Excavation/crystal facet", material, cx-.59, 24.4+height, 67.8,
                      cx+.59, 25.65+height, 69.25)
    model.box("Excavation/survey beam", GRAPHITE, 10, 26.2, 69.4, 69, 27.4, 71.1)


def limbo(model):
    remove(model, "Observatory/zenith crest", "Observatory/finial orb", "Observatory/finial tip")
    for x in (14, 66):
        model.box("Bronze bell/counterweight carrier", GRAPHITE, x-1.1, 39, 25.3, x+1.1, 52, 28.8)
        model.box("Bronze bell/counterweight", BRONZE, x-2.25, 39.5, 23.5, x+2.25, 44, 26.8)
        model.box("Bronze bell/patina band", PATINA, x-2.35, 41.1, 23.3, x+2.35, 42.15, 26.8)
    for x in (14, 66):
        model.box("Bronze bell/weight hook", STEEL, x-1.1, 43.25, 24.4, x+1.1, 48.5, 26.95)
        model.box("Bronze bell/weight title plate", CERAMIC, x-1.65, 40.6, 23.18,
                  x+1.65, 42.15, 23.65)
    model.box("Bronze bell/dial cap", PATINA, 30, 56.4, 25.1, 50, 61.2, 28.2)
    diamond(model, "Bronze bell/cap inscription", 40, 58.85, 24.65, 2, CERAMIC)


def crash(model):
    remove(model, "Gantry/winch cap", "Countdown/dial mounting", "Countdown/tier bar",
           "Countdown/status rail", "Gantry/diagonal brace")
    for y in (23, 35, 47, 59, 71):
        for z in (33.7, 49.2):
            for i in range(7):
                for lower, x in ((y-i*1.6, 61+i*1.5), (y-i*1.6, 82-i*1.5-1.7)):
                    model.box("Flight tower/triangulated brace", "launch_blue", x, lower, z,
                              x+1.75, lower+1.85, z+1.1)
    shell(model, "Flight monitor", (
        ("ceramic surround", CERAMIC, 86.7, 27, 40.2, 104.3, 55.1, 42.2),
        ("recessed display", GRAPHITE, 88.2, 29.4, 39.72, 102.8, 53, 40.3),
        ("horizontal status bar", CYAN, 89.1, 28.1, 39.82, 101.9, 28.8, 40.35),
        ("flight cover", "launch_blue", 63.3, 78.45, 35.4, 79.8, 79.3, 47.65),
    ))


def automaton(model):
    remove(model, "Figure/", "Head/")
    shell(model, "Dispatch automaton", (
        ("left plinth strut", GRAPHITE, 10, 3.8, 13, 14.2, 16.8, 20.5),
        ("right plinth strut", GRAPHITE, 17.8, 3.8, 13, 22, 16.8, 20.5),
        ("hip bearing", STEEL, 10.6, 15, 13.2, 21.4, 19.1, 21.8),
        ("torso shell", "terminal_blue", 8.5, 18.3, 13, 23.5, 29.5, 22.5),
        ("chest panel", CYAN, 11.2, 20.4, 12.2, 20.8, 27.8, 13.2),
        ("collar", GRAPHITE, 11.4, 28.6, 13.3, 20.6, 34.6, 22.7),
        ("head lower facet", "terminal_blue", 9.4, 33, 11, 22.6, 37.2, 23),
        ("head outer shell", "rose_ceramic", 7.5, 36, 12.5, 24.5, 43.5, 23.5),
        ("head upper facet", CORAL, 9, 43.3, 14.4, 23, 46.4, 23.9),
        ("rear top facet", "rose_ceramic", 11, 46.3, 15.7, 21, 48, 22.8),
        ("display recess", GRAPHITE, 9, 37.2, 10.9, 23, 41.35, 13),
        ("display left", CYAN, 10.8, 38.75, 10.7, 13.5, 40, 11),
        ("display right", CYAN, 18.5, 38.75, 10.7, 21.2, 40, 11),
        ("dispatch tray", CERAMIC, 8.4, 20.1, 7.8, 23.6, 21.25, 13.2),
        ("dispatch tray insert", "terminal_blue", 9.3, 21.25, 8.6, 22.7, 21.6, 12.6),
    ))
    for x in (6.6, 25.4):
        model.box("Dispatch automaton/shoulder pin", STEEL, x-2.6, 25.4, 15, x+2.6, 29, 20)
        model.box("Dispatch automaton/shoulder shell", CORAL, x-2.5, 24.8, 14.1, x+2.5, 30.1, 20.5)
        model.box("Dispatch automaton/arm", "terminal_blue", x-1.95, 19.6, 14.1, x+1.95, 25, 18.6)
        reach = 2.9 if x < 16 else -2.9
        model.box("Dispatch automaton/tray support", STEEL, min(x, x+reach)-1.1, 19.4, 9.2,
                  max(x, x+reach)+1.1, 21, 15.2)


def carpet(model):
    remove(model, "Carpet/")
    model.box("Route atlas/woven backing", FOAM, 0, 0, 0, 48, .23, 48)
    model.box("Route atlas/field", "mark_route_map", 0, .23, 0, 48, .34, 48)


def chandelier(model):
    remove(model, "Crown/scroll volute", "Crown/shade umbrella", "Crown/shade finial drop")
    for x, z in ((8, 24), (24, 8), (40, 24), (24, 40)):
        model.box("Star crown/hanger", CERAMIC, x-.7, 18.55, z-.7, x+.7, 25, z+.7)
        ix, iz = (x+24)/2, (z+24)/2
        model.box("Star crown/cantilever", "rose_ceramic", min(x, ix)-.9, 24.15, min(z, iz)-.9,
                  max(x, ix)+.9, 25.25, max(z, iz)+.9)
        model.box("Star crown/socket", "rose_ceramic", x-2, 15.5, z-2, x+2, 18.9, z+2)
        model.box("Star crown/socket arm", "rose_ceramic", x-4.15, 16.35, z-1.1, x+4.15, 18.65, z+1.1)
        model.box("Star crown/socket arm", "rose_ceramic", x-1.1, 16.35, z-4.15, x+1.1, 18.65, z+4.15)
        model.box("Star crown/crossbar", CERAMIC, x-3.65, 9.5, z-1.28, x+3.65, 16.5, z+1.28)
        model.box("Star crown/crossbar", CERAMIC, x-1.28, 9.5, z-3.65, x+1.28, 16.5, z+3.65)
        model.box("Star crown/drop", "amber", x-1.4, 6.7, z-1.4, x+1.4, 12.2, z+1.4)


def column(model):
    model.box("League pillar/elemental collar", CORAL, 8, 38, 8, 24, 40.5, 24)
    for z in (7.6, 23.85):
        model.box("League pillar/ceramic inset", CERAMIC, 14.1, 38.5, z, 17.9, 40.15, z+.55)


def lamp(model):
    remove(model, "Lamp/opal core", "Lamp/crown and skirt", "Lamp/window mullion")
    shell(model, "Twin beacon", (
        ("branch junction", STEEL, 3.8, 32.35, 6.3, 12.3, 35.2, 9.7),
        ("low branch", "terminal_blue", 2.25, 34.25, 6.3, 5.4, 39.1, 9.7),
        ("high branch", "terminal_blue", 10.6, 34.25, 6.3, 13.75, 43.3, 9.7),
        ("left collar", STEEL, 1.15, 38.6, 4.9, 7.1, 40.3, 11.1),
        ("right collar", STEEL, 8.9, 42.8, 4.9, 14.85, 44.25, 11.1),
        ("left diffuser", "amber", 1.4, 40.15, 5.15, 6.85, 43.95, 10.85),
        ("right diffuser", "amber", 9.15, 44.1, 5.15, 14.6, 47.35, 10.85),
        ("left cap", CYAN, 2.15, 43.95, 5.8, 6.1, 44.8, 10.2),
        ("right cap", CYAN, 9.9, 47.35, 5.8, 13.85, 48, 10.2),
    ))


def reception(model):
    remove(model, "Reception/grille", "Reception/medallion", "Reception/inkwell", "Reception/service bell")
    model.boxes = [
        replace(part, low=(part.low[0], part.low[1], 29.45))
        if part.name.startswith("Reception/service drawer") and part.low[2] == 29.6 else part
        for part in model.boxes
    ]
    shell(model, "Expedition desk", (
        ("left painted facade", CORAL, 4.9, 6, 1.7, 19, 11.1, 3.1),
        ("right painted facade", CORAL, 45, 6, 1.7, 59.1, 11.1, 3.1),
        ("ticket terminal riser", GRAPHITE, 34.5, 19.8, 10, 43.5, 22.1, 14.5),
        ("ticket terminal shell", CORAL, 32.25, 22.0, 8.9, 45.75, 27.2, 15.55),
        ("ticket terminal screen", GRAPHITE, 33.7, 23.15, 8.6, 44.2, 26.15, 9.1),
        ("registration line", CYAN, 35.15, 24.1, 8.41, 42.6, 24.9, 8.72),
    ))
    diamond(model, "Expedition desk/centre emblem", 32, 9.5, .35, 3, CORAL)


def screen(model):
    remove(model, "Lattice/reed", "Lattice/terraced lozenge", "Lattice/fan crest")
    for left, right in ((5.2, 22.65), (25.35, 42.94)):
        for y in (24, 34.5):
            model.box("Gym partition/crossbeam", "moss_ceramic", left, y, 6.9, right, y+1.2, 9.1)
        model.box("Gym partition/opaque type panel", CYAN, (left+right)/2-3.5, 24.8, 7.2,
                  (left+right)/2+3.5, 34.7, 8.8)
        diamond(model, "Gym partition/type inset", (left+right)/2, 29.5, 6.8, 3, GRAPHITE)


def settee(model):
    remove(model, "Frame/back finial", "Frame/crown crest", "Frame/royale crest",
           "Upholstery/tuft shadow", "Upholstery/button")
    shell(model, "Rest lounge", (
        ("back surround", FOAM, 5, 12.2, 22.5, 43, 24.6, 28.1),
        ("back upper scallop", FOAM, 9, 24.6, 23.1, 39, 27.2, 27.8),
        ("left upper scallop", FOAM, 5.1, 22.2, 23, 13.8, 25.6, 28),
        ("right upper scallop", FOAM, 34.2, 22.2, 23, 42.9, 25.6, 28),
    ))
    for x in (12.5, 24, 35.5):
        model.box("Rest lounge/cream back cushion", SAND, x-4.7, 14.25, 21.55, x+4.7, 24.15, 23.15)
        model.box("Rest lounge/cream seat crown", SAND, x-4.1, 12.46, 6.35, x+4.1, 12.68, 21.8)
    for x in (4.5, 43.5):
        model.box("Rest lounge/rolled arm cap", FOAM, x-2.35, 19.1, 7.4, x+2.35, 20.35, 25)


def sign(model):
    # All four face plates share the readable double-post mount.
    remove(model, "Sign/cast finial relief", "Sign/top stair", "Sign/crown")
    _, shell_material, finish, _ = REGIONAL_SURFACES[model.key]
    positions = {
        "royale_sign_royale": (9, 23), "royale_sign_cards": (7, 24),
        "royale_sign_classic": (12, 20), "royale_sign_mechanisms": (11, 21),
    }
    left, right = positions[model.key]
    model.box("Wayfinding/colour cap", shell_material, left, 29.55, 5.3, right, 31, 10.7)
    for x in (5.9, 25.1):
        model.box("Wayfinding/post collar", finish, x-1.35, 12.8, 6.2, x+1.35, 14.4, 9.7)


def perch(model):
    remove(model, "Perch/center button", "Perch/recessed welt", "Perch/inset pad")
    profile(model, "Apricorn stool/rounded grain cap", (1.65, 14.35, (
        (1.75, 1.8), (2.65, .65), (4.0, 0), (12.1, .65), (13.35, 1.8), (14.3, 0),
    )), 7.55, 8, WOOD)


def vitrine(model):
    remove(model, "Curio/faceted emerald", "Curio/orrery", "Curio/distillation vessel", "Cabinet/front crest")
    model.boxes = [
        replace(part, high=(part.high[0], 27.1, part.high[2]))
        if part.name == "Cabinet/frame stanchion" else part for part in model.boxes
    ]
    shell(model, "Museum specimens", (
        ("fossil host rock", MINERAL, 7.65, 16.25, 13.65, 15.3, 18.1, 20),
        ("fossil ridge", CERAMIC, 8.4, 17.8, 14.1, 14.4, 20.1, 19.15),
        ("matrix inset", SAND, 9.5, 20.02, 15.25, 13.6, 20.65, 18.15),
        ("diagonal bone", CERAMIC, 19, 17, 15.4, 29, 18.8, 17.65),
        ("bone plinth", MINERAL, 19.4, 16.25, 14.1, 28.6, 17.35, 19.8),
        ("bone end", CERAMIC, 19, 17.35, 14.25, 21.6, 19.7, 18.7),
        ("bone end", CERAMIC, 26.4, 17.35, 14.25, 29, 19.2, 18.7),
        ("seed tray", SAND, 33.5, 16.25, 13.5, 40.5, 17.5, 20.5),
    ))
    for x, z in ((35.15, 16), (38.75, 17.8)):
        raster_disc(model, "Museum specimens/seed cast", x, 17.5, z, 1.45, 0, 2.45, CORAL, step=.55)
        model.box("Museum specimens/seed stem", "moss_ceramic", x-.35, 19.7, z-.35, x+.35, 20.65, z+.35)


SCULPT = {
    "slots": slots, "blackjack": blackjack, "poker": poker, "omaha": omaha,
    "american_roulette": american_roulette, "european_roulette": european_roulette,
    "coin_flip": coin_flip, "chuck_a_luck": chuck_a_luck, "hilo": hilo, "red_dog": red_dog,
    "fan_tan": fan_tan, "andar_bahar": andar_bahar, "boule": boule, "stud": stud,
    "mines": mines, "limbo": limbo, "crash": crash,
    "royale_automaton_grand": automaton, "royale_carpet": carpet, "royale_chandelier": chandelier,
    "royale_column": column, "royale_floor_lamp": lamp, "royale_reception": reception,
    "royale_screen": screen, "royale_settee": settee,
    "royale_sign_cards": sign, "royale_sign_classic": sign, "royale_sign_mechanisms": sign,
    "royale_sign_royale": sign, "royale_table_perch": perch, "royale_vitrine": vitrine,
}


def regional_assembly(model):
    regional_surfaces(model)
    SCULPT[model.key](model)
    return model


def aura_texture():
    image = Image.new("RGB", (16, 16), "#14524a")
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 15, 15), outline="#f5cf68", width=2)
    draw.polygon(((8, 2), (12, 8), (8, 13), (4, 8)), fill="#0e2638", outline="#f5cf68")
    draw.line(((8, 4), (8, 11)), fill="#4be8ff")
    draw.point((8, 8), fill="#f8f2e4")
    return image


def route_texture():
    """Phase 7 Crimson Royal Velvet & Brushed Gold Poké Ball Emblem Carpet."""
    image = Image.new("RGB", (48, 48), "#7c182c")
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 47, 47), outline="#260912", width=2)
    draw.rectangle((2, 2, 45, 45), outline="#e6be5c", width=2)
    draw.rectangle((5, 5, 42, 42), outline="#b58330", width=1)
    # Art Déco corner gold ornaments
    for cx, cy in ((7, 7), (38, 7), (7, 38), (38, 38)):
        draw.rectangle((cx, cy, cx + 2, cy + 2), fill="#f5cf68")
    # Subtle diamond damask weave
    for y in range(8, 40, 4):
        for x in range(8, 40, 4):
            draw.point((x, y), fill="#651223")
    # Central gold-rimmed Poké Ball medallion
    draw.ellipse((11, 11, 36, 36), fill="#e6be5c", outline="#260912")
    draw.ellipse((13, 13, 34, 34), fill="#13162a")
    draw.pieslice((14, 14, 33, 33), 180, 360, fill="#d62c3e")
    draw.pieslice((14, 14, 33, 33), 0, 180, fill="#f4ede0")
    draw.rectangle((14, 22, 33, 25), fill="#13162a")
    draw.ellipse((20, 20, 27, 27), fill="#13162a", outline="#f5cf68")
    draw.ellipse((22, 22, 25, 25), fill="#f8f2e4")
    return image


def regional_enamel(key, pixel_word):
    designs = {
        "mark_sign_royale": ("ROYALE", "#5e1426", "#f5cf68", "pokeball"),
        "mark_sign_classic": ("CLASSICS", "#141f46", "#f5cf68", "pokeball"),
        "mark_sign_cards": ("CARDS", "#371958", "#f5cf68", "cards"),
        "mark_sign_mechanisms": ("ARCADE", "#1b143b", "#5ce1ff", "bolt"),
        "mark_marquee": ("ROYALE", "#6b1528", "#f5cf68", "pokeball"),
        "mark_higher": ("HIGH", "#135238", "#4ee08a", "plus"),
        "mark_lower": ("LOW", "#70182a", "#ff6b7c", "minus"),
    }
    if key not in designs:
        return None
    word, background, accent, icon = designs[key]
    image = Image.new("RGB", (96, 32), background)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 95, 31), outline="#0b0d1a")
    draw.rectangle((1, 1, 94, 30), outline="#c9973a")
    draw.rectangle((3, 3, 92, 28), outline=accent)
    draw.rectangle((6, 6, 25, 25), fill="#0e1022", outline="#c9973a")
    if icon == "pokeball":
        draw.ellipse((8, 8, 23, 23), fill="#13162a", outline="#f5cf68")
        draw.pieslice((9, 9, 22, 22), 180, 360, fill="#d62c3e")
        draw.pieslice((9, 9, 22, 22), 0, 180, fill="#f4ede0")
        draw.line((9, 15, 22, 15), fill="#13162a", width=2)
        draw.ellipse((14, 14, 17, 17), fill="#f5cf68")
    elif icon == "cards":
        draw.rectangle((9, 9, 17, 20), fill="#f8f2e4", outline="#f5cf68")
        draw.rectangle((14, 11, 22, 22), fill="#d62c3e", outline="#f5cf68")
        draw.polygon(((18, 14), (20, 16), (18, 19), (16, 16)), fill="#f8f2e4")
    elif icon == "bolt":
        draw.polygon(((17, 8), (11, 16), (16, 16), (14, 23), (21, 14), (16, 14)), fill=accent)
    else:
        draw.rectangle((10, 14, 21, 17), fill=accent)
        if icon == "plus":
            draw.rectangle((14, 9, 17, 22), fill=accent)
    label_width = len(word)*8-2
    pixel_word(draw, word, 28 + (62-label_width)//2, 11, "#f8f2e4", 2)
    return image
