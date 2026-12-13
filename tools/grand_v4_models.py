"""V4 voxel construction over the V3.3 playfields and frozen assembly rigs."""

from dataclasses import replace

from grand_v3_geometry import raster_disc, terraces
from grand_v33_regional import (
    BRONZE, CERAMIC, CORAL, CYAN, FOAM, GRAPHITE, IRIS, MINERAL, MOSS, NIGHT,
    PATINA, STEEL, WOOD, remove, shell,
)


def slots(m):
    """Game 1: Pokédex Royale Slots — Crimson lacquer cabinet, brushed gold Art Déco trim & Poké Ball crest."""
    remove(m, "Cabinet/", "Prismatic hood/", "Marquee/")
    shell(m, "Pokedex cabinet", (
        ("lower base", "crimson_lacquer", 5, 4, 6, 27, 14.5, 27),
        ("return aperture", GRAPHITE, 10, 6, 4.5, 22, 9, 6.2),
        ("return lip", "gold_filigree", 9, 5, 3.7, 23, 6.1, 7),
        ("vertical backplane", "crimson_lacquer", 8, 14, 15, 24, 37, 29),
        ("rear service panel", GRAPHITE, 11, 19, 28.8, 21, 34, 31.5),
        ("gold pull", "gold_filigree", 14, 25, 31.2, 18, 28, 32),
        ("upper crown", "crimson_lacquer", 5, 36, 8, 27, 41, 26),
        ("gold cornice", "gold_filigree", 6.5, 41, 9.5, 25.5, 43.2, 24.5),
        ("crest red cap", CORAL, 11, 44.6, 13, 21, 47.4, 21),
        ("crest band", GRAPHITE, 11, 44.0, 12.6, 21, 44.7, 21.4),
        ("crest white lower", CERAMIC, 11, 43.2, 13, 21, 44.0, 21),
        ("crest button", "amber_enamel", 14.5, 43.6, 12.1, 17.5, 45.2, 13.2),
        ("marquee bezel", GRAPHITE, 7.5, 35.5, 6.2, 24.5, 39.8, 8.5),
        ("marquee glow", "amber", 9, 36.5, 5.9, 23, 38.8, 6.35),
        ("side lever hub", "gold_filigree", 24, 18, 10, 30.5, 24, 17),
    ))
    for x in (7, 25):
        m.box("Art deco cheek/lower housing", GRAPHITE, x-2.25, 13.8, 7.65, x+2.25, 16.5, 9.4)
        m.box("Art deco cheek/light channel", "gold_filigree", x-1.75, 16.5, 7.8, x+1.75, 32.6, 9.05)
        m.box("Art deco cheek/light pipe", "amber", x-.65, 18.2, 7.45, x+.65, 30.9, 7.8)
        m.box("Art deco cheek/crown bracket", GRAPHITE, x-2.25, 32.6, 7.3, x+2.25, 35.5, 9.0)
        terraces(m, "Art deco cheek", x, 16, (
            (0, 2, 5, 12, GRAPHITE), (2, 5, 4.5, 10, "gold_filigree"),
            (5, 16, 3.5, 8, "crimson_lacquer"), (16, 33, 2.75, 7, "crimson_lacquer"),
            (33, 37, 3.5, 8, "gold_filigree"),
        ))


def blackjack(m):
    """Game 2: Luxury Trainer Club Blackjack — Noble mahogany piers, brushed gold moldings & warm sconces."""
    remove(m, "Joinery/pier", "Joinery/dealer apron", "Salon/dealer plinth",
           "Salon/under stretcher", "Salon/stretcher inlay", "Canopy/structural",
           "Canopy/trunk", "Canopy/bloom", "Canopy/end-seat", "Playfield/wager rosette")
    for x, z, reach in ((16, 25, 9), (40, 29, 10), (64, 25, 9)):
        terraces(m, "Club pier", x, z, (
            (0, 2, reach, 5, GRAPHITE), (2, 4, 6.5, 4.8, "gold_filigree"),
            (4, 13, 4.2, 3.6, WOOD), (13, 15.4, 6.5, 5.6, "gold_filigree"),
        ))
        m.box("Club pier/rear brace", WOOD, x-3, 0, z+4, x+3, 3, z+9)
    for x, direction in ((15, -1), (65, 1)):
        for step in range(4):
            cx = x+direction*step*2.3
            y = 10+step*1.4
            wide = (5, 7, 6, 3)[step]
            m.box("Mahogany corbel", WOOD if step % 2 == 0 else "gold_filigree",
                  cx-2, y, 25-wide, cx+2, y+2, 25+wide)
    shell(m, "Trainer club crest", (
        ("dealer pedestal", WOOD, 36, 14, 40, 44, 24, 44.5),
        ("gold plinth", "gold_filigree", 34, 21, 39.2, 46, 23.5, 45.2),
        ("crest body", "crimson_lacquer", 35, 24, 40, 45, 27.5, 44.5),
        ("crest halo", "gold_filigree", 37, 25, 39.2, 43, 29.2, 45),
        ("lamp glow", "amber", 38, 25.5, 38.8, 42, 28.5, 40),
    ))


def crash(m):
    """Game 16: Celestial Flight Simulator — Starlit indigo stage, magenta-gold telemetry & Poké-Orb spacecraft."""
    remove(m, "Joinery/pier", "Launch/terraced pad", "Launch/pad ring",
           "Launch/blast pit", "Flight tower/", "Flight monitor/", "Gantry/rail lining",
           "Gantry/rear lining", "Gantry/guide cantilever", "Gantry/crane trolley",
           "Gantry/launch cradle", "Gantry/dock collar", "Gantry/conduit",
           "Launch/deck marker")
    for y, x0, x1, z0, z1, material in (
        (14, 19, 55, 19, 51, GRAPHITE),
        (15.4, 21, 53, 21, 49, "launch_blue"),
        (16.8, 23, 51, 23, 47, "gold_filigree"),
    ):
        m.box("Celestial pad/centre", material, x0, y, z0+5, x1, y+1.4, z1-5)
        for end in (z0, z1-5):
            m.box("Celestial pad/cut corner", material, x0+5, y, end, x1-5, y+1.4, end+5)
    for x, z in ((25, 26), (49, 42), (78, 40), (87, 20)):
        terraces(m, "Ground anchor", x, z, (
            (0, 2, 6, 5, GRAPHITE), (2, 8.5, 4, 3, "gold_filigree"),
        ))
    for y in (16, 36, 56):
        for i in range(8):
            x, lift = 61+i*2.55, y+i*2.55
            m.box("Celestial gantry/stringer", "gold_filigree", x, lift, 32.2, x+3.2, lift+3.1, 35.7)
            m.box("Celestial gantry/energy rail", "psychic_glow", x, lift, 48, x+3.2, lift+3.1, 51.2)
    shell(m, "Celestial telemetry", (
        ("equipment footing", GRAPHITE, 81, 14, 40, 102, 20, 47),
        ("monitor neck", "gold_filigree", 90, 19, 41, 100, 34, 46),
        ("visor hood", "launch_blue", 85, 33, 39.9, 106, 53, 48),
        ("display bezel", "gold_filigree", 86.7, 34, 39, 104.3, 51, 40.1),
        ("display field", GRAPHITE, 88, 35.4, 38.8, 103, 49.6, 39.2),
        ("curve glow", "magenta_glow", 89, 42, 38.65, 102, 44.5, 39.1),
        ("horizon bar", "amber", 89, 49.5, 38.75, 102, 50.8, 39.1),
        ("dorsal beacon", "magenta_glow", 62, 75.5, 35, 81, 78.5, 48),
    ))
    fins = {"Rocket/fin x", "Rocket/fin z", "Rocket/fin pod x", "Rocket/fin pod z"}
    m.boxes = [
        replace(c, material=CORAL if c.low[1] > 35 else (GRAPHITE if c.low[1] > 33 else CERAMIC))
        if c.bone == "rocket" and c.name == "Rocket/stepped fuselage" else c
        for c in m.boxes if c.bone != "rocket" or c.name not in fins
    ]
    m.bone = "rocket"
    try:
        for low, high, y0, y1, finish in (
            (5.5, 9.1, 18.6, 21, "gold_filigree"),
            (4.5, 8.1, 21, 24, CORAL),
            (3.5, 6.4, 24, 27.4, CERAMIC),
        ):
            for side in (-1, 1):
                x0, x1 = sorted((37+side*low, 37+side*high))
                z0, z1 = sorted((34+side*low, 34+side*high))
                m.box("Celestial craft/wing", finish, x0, y0, 32.4, x1, y1, 35.6)
                m.box("Celestial craft/tailplane", finish, 35.4, y0, z0, 38.6, y1, z1)
    finally:
        m.bone = None


def reception(m):
    """Grand Concierge Reception — Ivory marble, crimson velvet fascia, brushed gold trim & glowing terminal."""
    remove(m, "Reception/", "Expedition desk/")
    for x0, x1, z, end in ((2, 11, 9, 29), (11, 20, 5, 29),
                            (20, 44, 1, 19), (44, 53, 5, 29), (53, 62, 9, 29)):
        m.box("Royale horseshoe/kick", GRAPHITE, x0, 0, z+1, x1, 2.5, end)
        m.box("Royale horseshoe/front shell", CERAMIC, x0, 2.5, z+.5, x1, 15.5, end-1)
        m.box("Royale horseshoe/fascia", "crimson_lacquer", x0, 12.8, z, x1, 15.2, z+.6)
        m.box("Royale horseshoe/gold trim", "gold_filigree", x0, 15.5, z+.65, x1, 17.8, end-.5)
        m.box("Royale horseshoe/counter", CERAMIC, x0, 17.8, z, x1, 19.8, end)
    shell(m, "Royale concierge", (
        ("left cabinet", WOOD, 4, 2.5, 26.5, 16, 15.5, 30),
        ("right cabinet", WOOD, 48, 2.5, 26.5, 60, 15.5, 30),
        ("terminal foot", GRAPHITE, 36, 19.8, 11, 46, 22, 17),
        ("terminal cabinet", "gold_filigree", 33.5, 22, 9, 48.5, 28, 18),
        ("terminal hood", GRAPHITE, 33.5, 27.4, 8.5, 48.5, 29.4, 18.5),
        ("terminal recess", GRAPHITE, 35, 23, 8.5, 47, 27, 9.2),
        ("terminal screen", "ore_crystal", 36, 24, 8.35, 46, 26, 8.7),
        ("crest plate", "mark_sign_royale", 23, 5.5, .7, 41, 12, 1.55),
        ("guestbook stand", WOOD, 15, 19.8, 11, 23, 22, 17),
        ("guestbook leaf", CERAMIC, 15.5, 22, 11.5, 22.5, 22.6, 16.5),
    ))


def poker(m):
    """Game 5: Elite Four Poker Lounge — Midnight navy & obsidian twin arches with brushed gold keystones."""
    remove(m, "Joinery/pier", "Lunar/")
    for z in (25, 38):
        for x, direction in ((28, 1), (84, -1)):
            for step, (y0, y1, half) in enumerate(((0, 4, 8), (4, 8, 7), (8, 12, 7), (12, 16.4, 7))):
                cx = x+step*6*direction
                m.box("Elite arch/voussoir", NIGHT if step % 2 else GRAPHITE,
                      cx-half, y0, z-4, cx+half, y1, z+4)
        m.box("Elite arch/lintel", WOOD, 40, 13.5, z-4, 72, 16.4, z+4)
        m.box("Elite arch/keystone", "gold_filigree", 52, 10, z-4.5, 60, 16.3, z-3.5)
    m.box("Elite arch/transom", GRAPHITE, 48, 14.4, 23, 64, 16.4, 42)


def omaha(m):
    """Game 17: Champion's Royal Poker Table — Royal amethyst, ivory marble & radiant gold champion piers."""
    remove(m, "Joinery/pier", "Psychic/pier", "Psychic/corbel bridge")
    for x in (27, 85):
        terraces(m, "Champion prism/spread foot", x, 33, (
            (0, 2.5, 11, 10, GRAPHITE), (2.5, 5, 8, 7, "gold_filigree"),
            (5, 8, 5, 5, IRIS), (8, 11, 9, 6.5, "gold_filigree"),
            (11, 14, 11, 8, IRIS), (14, 16.5, 7, 6, CERAMIC),
        ))
        for z0, z1 in ((22.5, 26), (40, 43.5)):
            m.box("Champion prism/side rib", "gold_filigree", x-5, 2, z0, x+5, 5.1, z1)
    m.box("Champion prism/suspended tie", IRIS, 27, 13.4, 30, 85, 16.5, 36)


def american_roulette(m):
    """Game 4: Ultra Ball Royal Wheel — Obsidian black housing with bold golden Ultra Ball bands."""
    remove(m, "Joinery/pier", "Liberty/octagonal base", "Liberty/base medallion", "Voltaic case/")
    shell(m, "Ultra ball housing", (
        ("obsidian base shoe", "ultra_obsidian", 10, 0, 11, 38, 2, 37),
        ("lower obsidian drum", "ultra_obsidian", 12, 2, 13, 36, 8, 35),
        ("gold chevron belt", "amber_enamel", 11, 8, 12, 37, 9.8, 36),
        ("upper ivory shell", CERAMIC, 13, 9.8, 14, 35, 14.5, 34),
        ("gold contact crest", "gold_filigree", 20, 7.4, 11.8, 28, 10.2, 13),
        ("pit gantry", "gold_filigree", 31, 11, 20, 94, 14.5, 28),
        ("service stand", "ultra_obsidian", 88, 0, 18, 99, 14.5, 30),
    ))
    for x in (11, 37):
        for y in (3, 5, 7):
            m.box("Ultra ball housing/gold rib", "amber_enamel", x-1.6, y, 16, x+1.6, y+.85, 32)


def european_roulette(m):
    """Game 3: Poké Ball Royal Wheel — Crimson & ivory Poké Ball drum pedestal with gold & mahogany piers."""
    remove(m, "Joinery/pier", "Continental/skirt", "Energy cell/")
    for y0, y1, radius, material in ((0, 2, 11, GRAPHITE), (2, 6.5, 12, CERAMIC),
                                     (6.5, 8, 11, GRAPHITE), (8, 13, 10.5, CORAL),
                                     (13, 14.5, 8.5, "gold_filigree")):
        raster_disc(m, "Pokeball pedestal", 24, y0, 24, radius, 0, y1-y0,
                    material, step=2.2)
    for x in (15, 33):
        m.box("Pokeball pedestal/gold foot", "gold_filigree", x-2, 0, 10, x+2, 4.5, 15)
    for x in (63, 92):
        terraces(m, "Mahogany pier", x, 24, (
            (0, 3, 6, 5, GRAPHITE), (3, 10, 3.2, 4, WOOD),
            (10, 14.5, 5, 6.5, "gold_filigree"),
        ))
    m.box("Mahogany pier/gold tie", "gold_filigree", 63, 11, 22, 92, 13.6, 26)


def coin_flip(m):
    remove(m, "Gantry/foot", "Gantry/column", "Apricorn press/stepped",
           "Apricorn press/face liner", "Mint/bearing flange")
    for x, direction in ((13, 1), (51, -1)):
        terraces(m, "Meowth press/cast knee", x, 27, (
            (7.5, 14, 7, 6, GRAPHITE), (14, 29, 5, 5, WOOD),
            (29, 43, 4.4, 5, WOOD), (43, 52, 6, 5, "amber_enamel"),
        ))
        for step in range(4):
            cx = x + direction*step*4
            m.box("Meowth press/load path", WOOD, cx-3, 49+step*2, 24,
                  cx+3, 53+step*2, 32)
        m.box("Meowth press/pin cover", CERAMIC, x-3.5, 39, 20.8, x+3.5, 45, 24)
    m.box("Meowth press/tie rod", GRAPHITE, 14, 55, 28, 50, 57.5, 31)


def chuck_a_luck(m):
    """Game 8: Electric Dice Chamber — Voltaic sapphire & gold poles with glowing electric cyan bars."""
    remove(m, "Gantry/foot", "Joinery/pier", "Magnetic fork/",
           "Suspension/bearing gear", "Suspension/bridge crest")
    for x, d in ((16, 1), (64, -1)):
        terraces(m, "Electric coil/stand", x, 27, (
            (0, 2.5, 8, 8, GRAPHITE), (2.5, 10.4, 5, 5, "gold_filigree"),
            (15, 24, 5, 5, "magnet_blue"), (24, 51.5, 4.8, 5, "magnet_blue"),
        ))
        for y in (24, 46):
            u, v = sorted((x, x+d*9))
            m.box("Electric coil/pole arm", "gold_filigree", u-2, y, 22, v+2, y+5, 31)
            m.box("Electric coil/spark bar", "ore_crystal", v-2 if d > 0 else u-2,
                  y-.5, 21, v+2 if d > 0 else u+2, y+5.5, 29)
    m.box("Electric coil/centre trestle", GRAPHITE, 35, 0, 27, 45, 10.4, 34)


def hilo(m):
    """Game 7: Trainer Card Terminal — Crimson & royal navy gold-trimmed high/low pillars."""
    remove(m, "Joinery/pier", "Joinery/dealer apron", "Opposed terminal/")
    for x, z, material, height in ((17, 25, "crimson_lacquer", 29), (47, 28, "terminal_blue", 27)):
        terraces(m, "Trainer terminal/pedestal", x, z, (
            (0, 2.5, 7, 6, GRAPHITE), (2.5, 9, 4, 5, material),
            (9, 12.5, 7, 5.5, "gold_filigree"),
        ))
        m.box("Trainer terminal/case", material, x-6, 18, 34, x+6, height, 40)
        m.box("Trainer terminal/gold bar", "gold_filigree", x-3.6, 23.5, 33.6, x+3.6, 25, 34.1)
    m.box("Trainer terminal/plus stem", "gold_filigree", 16.2, 20.8, 33.5, 17.8, 27.6, 34.1)
    m.box("Trainer terminal/bridge", GRAPHITE, 17, 19, 38.5, 47, 22, 41)


def red_dog(m):
    """Game 9: Fire-Type Card Table — Volcanic crimson & mahogany piers with warm glowing fire-ember vents."""
    remove(m, "Joinery/pier", "Scarlet/apron bridge", "Hearth/")
    for x in (19, 61):
        terraces(m, "Fire hearth/pier", x, 24, (
            (0, 2.25, 11, 8, GRAPHITE), (2.25, 5, 9, 7, "gold_filigree"),
            (5, 9.5, 7, 6, "ember_clay"), (9.5, 12.6, 10, 6, WOOD),
        ))
        for x0 in (x-4, x+2):
            m.box("Fire hearth/ember glow", "fire_glow", x0, 6, 17.7,
                  x0+2.5, 8.7, 18.2)
    m.box("Fire hearth/flue", "gold_filigree", 19, 10, 21, 61, 12.5, 26)
    m.box("Fire hearth/ember drawer", "fire_glow", 34, 8, 19.7, 46, 11, 22)


def fan_tan(m):
    """Game 10: Johto Fortune Pavilion — Crimson lacquer & burnished gold pagoda drum with glowing lanterns."""
    remove(m, "Joinery/pier", "Chamber/main plinth", "Thermal exchange/manifold",
           "Thermal exchange/heat shield", "Thermal exchange/air slot")
    for y0, y1, radius, material in ((0, 2, 12, GRAPHITE), (2, 6, 13, "crimson_lacquer"),
                                     (6, 9, 12, "gold_filigree"), (9, 12.5, 10, "crimson_lacquer")):
        raster_disc(m, "Johto pavilion/plinth", 40, y0, 25, radius, 0, y1-y0,
                    material, step=2.5)
    for x in (18, 62):
        m.box("Johto pavilion/foot", GRAPHITE, x-4, 0, 19, x+4, 3.2, 29)
        m.box("Johto pavilion/rib", "gold_filigree", x-3.5, 3.2, 21, x+3.5, 12.5, 27)
    shell(m, "Johto pavilion lanterns", (
        ("manifold", "crimson_lacquer", 22, 20, 37.5, 58, 23.5, 41),
        ("left lantern glow", "amber", 24, 23.5, 37.5, 30, 27.5, 40.5),
        ("right lantern glow", "amber", 50, 23.5, 37.5, 56, 27.5, 40.5),
        ("left pagoda cap", "gold_filigree", 23, 27.5, 37, 31, 29.5, 41),
        ("right pagoda cap", "gold_filigree", 49, 27.5, 37, 57, 29.5, 41),
    ))


def andar_bahar(m):
    """Game 11: Hoenn Dual Card Shrine — Royal Amethyst vs Crimson-Gold twin shrine pedestals."""
    remove(m, "Joinery/pier", "Joinery/dealer apron")
    for y, x0, x1, material in (
        (0, 14, 40, GRAPHITE), (3, 17, 37, "crimson_lacquer"), (6, 13, 41, "gold_filigree"),
        (9, 19, 35, "crimson_lacquer"), (12, 14, 40, GRAPHITE),
    ):
        m.box("Bahar shrine/bearing", material, x0, y, 21, x1, min(13.5, y+3), 33)
    for y, x0, x1 in ((0, 59, 84), (2.5, 56, 77), (6, 54, 67), (9.5, 58, 72), (12, 61, 82)):
        m.box("Andar shrine/crescent", IRIS, x0, y, 20, x1, min(13.5, y+3.5), 34)
    for x, material in ((24, "gold_filigree"), (71, IRIS)):
        m.box("Split shrine/lip", material, x-16, 12.5, 27, x+16, 14.7, 36)


def boule(m):
    """Game 12: Elemental Sphere Arena — Obsidian & gold pedestal with glowing elemental compass beacons."""
    remove(m, "Joinery/pier", "Harbor compass/case fin", "Wheel crown/lantern")
    for y0, y1, radius, material in ((0, 2.5, 13, GRAPHITE), (2.5, 7, 10, NIGHT),
                                     (7, 11, 8, "gold_filigree"), (11, 14.5, 12, GRAPHITE)):
        raster_disc(m, "Sphere arena/pedestal", 28, y0, 37, radius, 0, y1-y0,
                    material, step=2.5)
    for x, z, x1, z1 in ((25, 11.5, 31, 24), (5, 28, 20, 35),
                         (36, 28, 51, 35), (12, 45, 24, 56), (32, 45, 44, 56)):
        m.box("Sphere arena/gold point", "gold_filigree", x, 20, z, x1, 22.1, z1)
        m.box("Sphere arena/crystal inlay", "ore_crystal", x+1, 22.1, z+1, x1-1, 22.8, z1-1)
    m.box("Sphere arena/board trestle", GRAPHITE, 65, 0, 32, 82, 14.5, 46)
    m.box("Sphere arena/crown beacon", "amber", 24, 36.8, 59, 33, 42, 62)


def stud(m):
    """Game 13: Alola Resort Table — Warm teak wood, brushed gold & tropical emerald piers."""
    remove(m, "Joinery/pier", "Aura/faceted lateral tip")
    for x, direction in ((19, 1), (77, -1)):
        for step in range(4):
            cx = x+step*2.4*direction
            m.box("Alola resort/pier", "teak_wood" if step % 2 == 0 else "gold_filigree",
                  cx-6, step*3, 20, cx+6, step*3+3.4, 31)
        m.box("Alola resort/crest", "mark_aura_field", x-4, 3, 19.6, x+4, 9, 20.25)
    m.box("Alola resort/centre span", "teak_wood", 18, 10.7, 24, 78, 12.65, 29)


def mines(m):
    """Game 14: Underground Crystal Vault — Obsidian plum vault with amethyst & glowing cyan crystal clusters."""
    remove(m, "Joinery/pier", "Vault/safe plinth", "Vault/crown", "Vault/pediment",
           "Excavation/")
    for x in (17, 62):
        for y0, y1, half, material in ((0, 2.5, 9, GRAPHITE), (2.5, 6.5, 7, "gold_filigree"),
                                       (6.5, 11.6, 5.5, IRIS)):
            m.box("Crystal vault/skid", material, x-half, y0, 22, x+half, y1, 64)
        for i, height in enumerate((5.5, 9, 7)):
            x0 = x-5+i*3.2
            m.box("Crystal vault/amethyst spire", IRIS, x0, 18.4, 68,
                  x0+3.3, 18.4+height, 72.5)
            m.box("Crystal vault/cyan tip", "ore_crystal", x0+.65, 18.3+height, 68.5,
                  x0+2.65, 20+height, 71.8)
    m.box("Crystal vault/hinge deck", GRAPHITE, 10, 16.2, 67, 69, 19, 73.5)


def limbo(m):
    """Game 15: Psychic Energy Reactor — Obsidian & gold archway framing a glowing psychic violet energy ring."""
    remove(m, "Joinery/pier", "Gantry/foot", "Bronze bell/dial cap", "Bronze bell/cap inscription")
    for x in (14, 66):
        terraces(m, "Psychic reactor/pier", x, 31, (
            (0, 2, 8, 8, GRAPHITE), (2, 5.5, 7, 7, "gold_filigree"),
            (5.5, 10.6, 5, 5.5, PATINA),
        ))
        m.box("Psychic reactor/gold cap", "gold_filigree", x-4, 15.5, 27.5, x+4, 20, 35)
    raster_disc(m, "Psychic reactor/energy halo", 40, 36, 37.2, 20, 16.5, 2.2, "psychic_glow",
                axis="z", step=2)
    m.box("Psychic reactor/riser", "gold_filigree", 35, 52, 29, 45, 60.3, 36)
    m.box("Psychic reactor/crown", "magenta_glow", 30, 59.5, 27, 50, 62.5, 37)
    m.box("Psychic reactor/transom", GRAPHITE, 14, 8, 27, 66, 10.6, 36)


def automaton(m):
    """Royal Concierge Automaton — Crimson lacquer, obsidian & brushed gold bellhop livery with cyan optics."""
    remove(m, "Dispatch automaton/")
    shell(m, "Royale concierge automaton", (
        ("forward strut", "gold_filigree", 7, 3.4, 13, 14, 22, 23),
        ("rear strut", "gold_filigree", 18, 3.4, 16, 25, 20, 25),
        ("forward boot", GRAPHITE, 6.5, 3.4, 11, 14.5, 7.2, 24),
        ("rear boot", GRAPHITE, 17.5, 3.4, 14, 25.5, 7.2, 26),
        ("keel", "crimson_lacquer", 6, 17, 11, 26, 24, 25),
        ("mid hull", "crimson_lacquer", 5, 23, 11.5, 27, 31, 24),
        ("gold lapel", "gold_filigree", 9, 20, 10.5, 23, 23, 12),
        ("tail root", GRAPHITE, 12, 22, 24, 20, 29, 29),
        ("tail trim", "gold_filigree", 14, 25, 29, 18, 33, 31.5),
        ("right hinge", GRAPHITE, 22, 24, 12, 30, 29, 21),
        ("left hinge", GRAPHITE, 2, 24, 12, 10, 29, 21),
        ("neck", "gold_filigree", 9, 29, 13, 23, 37, 23),
        ("head shell", CERAMIC, 6, 36, 12, 26, 43, 24),
        ("bellhop cap", "crimson_lacquer", 10, 43, 14, 22, 48, 23),
        ("beak", "gold_filigree", 10, 34, 5, 22, 38.5, 13),
        ("beak tip", "amber_enamel", 13, 35, 2.5, 19, 38, 5.5),
        ("visor", GRAPHITE, 8, 39, 11, 24, 42, 12.5),
        ("viewport left", "ore_crystal", 9.5, 39.7, 10.8, 13, 41.2, 11.2),
        ("viewport right", "ore_crystal", 19, 39.7, 10.8, 22.5, 41.2, 11.2),
    ))


def carpet(m):
    remove(m, "Route atlas/")
    m.box("Royale carpet/woven field", "mark_v4_route", 0, 0, 0, 48, .34, 48)


def chandelier(m):
    """Grand Art Déco Chandelier — Brushed gold star arms with glowing amber & opal crystal pendants."""
    remove(m, "Star crown/", "Suspension/balanced collar", "Suspension/collar lip",
           "Crown/", "Ring/")
    shell(m, "Art deco chandelier", (
        ("central stem", "gold_filigree", 22.4, 20, 22.4, 25.6, 28, 25.6),
        ("gold hub", "gold_filigree", 18, 16, 18, 30, 22, 30),
        ("axis arms", "amber_enamel", 6, 16.5, 22, 42, 20, 26),
        ("cross arms", "amber_enamel", 22, 16.5, 6, 26, 20, 42),
        ("centre diffuser", "amber", 21, 11, 21, 27, 16.4, 27),
        ("lower finial", "gold_filigree", 22.5, 8, 22.5, 25.5, 11, 25.5),
    ))
    for x, z in ((8, 24), (40, 24), (24, 8), (24, 40)):
        m.box("Art deco chandelier/corolla", "gold_filigree", x-3, 16, z-3, x+3, 21.5, z+3)
        m.box("Art deco chandelier/opal pendant", "opal", x-2, 11.5, z-2, x+2, 16, z+2)
        m.box("Art deco chandelier/finial", "amber_enamel", x-1.1, 9, z-1.1, x+1.1, 11.5, z+1.1)


def column(m):
    """Concept Sheet 2 Item 9: Ivory Marble Fluted Column with Obsidian Plinth & Brushed Gold Bands."""
    remove(m, "Column/", "League pillar/")
    terraces(m, "Royale column", 16, 16, (
        (0, 2.5, 14.6, 14.6, GRAPHITE), (2.5, 5, 12, 12, "gold_filigree"),
        (5, 8, 10.3, 10.3, CERAMIC), (8, 13, 8, 8, CERAMIC),
        (13, 40, 6.5, 6.5, "mark_v4_fluting"), (40, 43, 8, 8, "gold_filigree"),
        (43, 67, 6.5, 6.5, "mark_v4_fluting"), (67, 72, 8, 8, CERAMIC),
        (72, 75, 10.3, 10.3, CERAMIC), (75, 78, 12, 12, "gold_filigree"),
        (78, 80, 14.6, 14.6, CERAMIC),
    ))


def lamp(m):
    """Concept Sheet 2 Item 4: Art Déco Brushed Gold & Warm Amber Pedestal Floor Lamp."""
    remove(m, "Lamp/", "Twin beacon/")
    terraces(m, "Art deco lamp/foot", 8, 8, (
        (0, 1.5, 6.5, 5.75, GRAPHITE), (1.5, 4.4, 4.6, 4.8, "gold_filigree"),
        (4.4, 8, 2.5, 2.5, WOOD), (8, 31, 1.4, 1.4, "gold_filigree"),
        (31, 33, 2.1, 2.1, "amber_enamel"),
    ))
    for x, lift, material in ((3.4, 35, "amber"), (12.6, 40, "opal")):
        m.box("Art deco lamp/arm", "gold_filigree", min(x, 8)-.7, 31.5, 7.25,
              max(x, 8)+.7, 33.2, 8.75)
        m.box("Art deco lamp/upright", "gold_filigree", x-.85, 32.8, 7.1, x+.85, lift, 8.9)
        terraces(m, "Art deco lamp/lantern", x, 8, (
            (lift, lift+1.2, 2.25, 2.25, GRAPHITE), (lift+1.2, lift+6, 2.65, 2.65, material),
            (lift+6, lift+7.5, 1.8, 1.8, "gold_filigree"),
        ))


def screen(m):
    """Concept Sheet 2 Item 11: Mahogany & Brushed Gold Art Déco Partition Screen with Poké Emblem."""
    remove(m, "Lattice/", "Gym partition/")
    for x in (3.5, 24, 44.5):
        terraces(m, "Royale screen/post", x, 8, (
            (0, 3, 3.3, 3.6, GRAPHITE), (3, 42, 1.8, 2, WOOD),
            (42, 45, 2.8, 2.8, "gold_filigree"), (45, 48, 2, 2, "amber"),
        ))
    for x in (3.5, 24):
        m.box("Royale screen/base", FOAM, x, 6, 6, x+20.5, 16, 10)
        m.box("Royale screen/head rail", "gold_filigree", x, 38, 6, x+20.5, 41.5, 10)
        for step in range(4):
            a = x+3+step*4.4
            m.box("Royale screen/gold fret", "gold_filigree", a, 16, 7, a+1, 38, 9)
        for y in (21, 34):
            m.box("Royale screen/cross rail", WOOD, x, y, 7.5, x+20.5, y+1, 8.5)
        m.box("Royale screen/pokecrest", "mark_v4_crest", x+6, 21, 5.9, x+14, 30, 7.5)


def settee(m):
    """Concept Sheet 2 Item 1: Luxury Crimson Velvet, Mahogany & Brushed Gold Lounge Settee."""
    remove(m, "Frame/", "Upholstery/", "Rest lounge/")
    shell(m, "Royale settee", (
        ("left leg rail", WOOD, 3, 0, 3, 10, 3, 28),
        ("right leg rail", WOOD, 38, 0, 3, 45, 3, 28),
        ("gold apron", "gold_filigree", 2, 3, 4, 46, 5.5, 28),
        ("velvet base", FOAM, 2, 5.5, 4, 46, 9, 28),
        ("back shell", WOOD, 3, 8, 24, 45, 22, 29),
        ("gold backrest crest", "gold_filigree", 8, 22, 24, 40, 26, 28.5),
        ("left finial", "gold_filigree", 8, 25, 24.5, 14, 28.5, 28),
        ("right finial", "gold_filigree", 34, 25, 24.5, 40, 28.5, 28),
    ))
    for x in (8, 19, 30):
        m.box("Royale settee/seat cushion", FOAM, x, 9, 5.5, x+10, 12.6, 24)
        m.box("Royale settee/back cushion", FOAM, x, 13, 22.8, x+10, 24.5, 25.5)
    for x in (2, 40):
        m.box("Royale settee/arm bolster", FOAM, x, 8, 7, x+6, 17, 25)
        m.box("Royale settee/gold armrest", "gold_filigree", x+.5, 17, 8,
              x+5.5, 19, 23.5)


def sign(m):
    remove(m, "Sign/", "Wayfinding/")
    key = m.key.removeprefix("royale_sign_")
    finish, x0, x1, y = {
        "cards": (IRIS, 2, 30, 17),
        "classic": ("terminal_blue", 3, 29, 18),
        "mechanisms": (PATINA, 1.5, 30.5, 16),
        "royale": ("crimson_lacquer", 2, 30, 17),
    }[key]
    for x in (6, 26):
        terraces(m, "Sign gantry/foot", x, 8, (
            (0, 2, 4.5, 4.5, GRAPHITE), (2, 5, 3.2, 3.5, "gold_filigree"),
            (5, 20, 1.5, 1.7, "gold_filigree"),
        ))
    m.box("Sign gantry/edge", "gold_filigree", x0, y, 4.7, x1, 29, 11.5)
    m.box("Sign gantry/face", f"mark_sign_{key}", x0+1, y+1.05, 4.4, x1-1, 28, 4.75)
    m.box("Sign gantry/back", GRAPHITE, x0+1, y+1, 11.45, x1-1, 28, 12.2)
    if key == "classic":
        m.box("Terminal crown", "gold_filigree", 10, 28.5, 6, 22, 32, 10)
    elif key == "cards":
        for x, rise in ((6, 2.2), (14, 3), (22, 1.8)):
            m.box("Fanned deck index", CERAMIC, x, 28.8, 6.5, x+4.5, 28.8+rise, 10)
    elif key == "mechanisms":
        for x in (5, 23):
            m.box("Arcade beacon", "ore_crystal", x, 28.6, 5.8, x+4, 31, 10.4)
    else:
        m.box("Royale gable", "gold_filigree", 9, 28.5, 6, 23, 30.3, 10)
        m.box("Royale gable/cap", finish, 12, 30.3, 6.5, 20, 32, 9.5)


def perch(m):
    """Luxury Mahogany, Brushed Gold & Crimson Velvet Casino Stool."""
    remove(m, "Perch/", "Apricorn stool/")
    for x in (3.5, 12.5):
        for z in (3.5, 12.5):
            terraces(m, "Royale stool/leg", x, z, (
                (0, 1.15, 1.7, 1.65, "gold_filigree"), (1.15, 5.6, 1.15, 1.15, WOOD),
            ))
        m.box("Royale stool/stretcher", WOOD, x-.65, 2.4, 3.5, x+.65, 3.6, 12.5)
    m.box("Royale stool/gold footrest", "gold_filigree", 3.5, 2.55, 7.35, 12.5, 3.45, 8.65)
    m.box("Royale stool/gold rim", "gold_filigree", 1.6, 5.6, 2.2, 14.4, 6.45, 13.8)
    m.box("Royale stool/velvet seat", FOAM, 2, 6.45, 2.6, 14, 8, 13.4)
    for z in (2.1, 13.4):
        m.box("Royale stool/edge", FOAM, 3.2, 6.45, z, 12.8, 7.5, z+.5)


def vitrine(m):
    """Concept Sheet 2 Item 6: Mahogany & Gold Collector's Vitrine showcasing Poké, Ultra & Master Balls."""
    remove(m, "Cabinet/plinth", "Cabinet/side", "Cabinet/drawer", "Cabinet/rear",
           "Cabinet/cornice", "Cabinet/canopy finial", "Museum specimens/")
    for x in (9, 39):
        terraces(m, "Trophy vitrine/pier", x, 16, (
            (0, 2, 6, 9, GRAPHITE), (2, 6.5, 4, 6, WOOD),
            (6.5, 13, 5.4, 6.5, "gold_filigree"),
        ))
    m.box("Trophy vitrine/display beam", WOOD, 9, 10.7, 13, 39, 13.2, 19)
    m.box("Trophy vitrine/roof spine", "gold_filigree", 4, 28.2, 10, 44, 29.8, 23)
    for x in (8, 39):
        m.box("Trophy vitrine/roof tie", "gold_filigree", x-1.3, 27.6, 5.3, x+1.3, 30.3, 26.9)
    # Three collector's Poké Balls on velvet cushions: Poké Ball, Ultra Ball, Master Ball!
    for x, top_mat, accent_mat in ((11, CORAL, CERAMIC), (24, "ultra_obsidian", "amber_enamel"), (37, IRIS, "magenta_glow")):
        m.box("Trophy vitrine/velvet plinth", FOAM, x-3.8, 16.25, 13.4, x+3.8, 18, 21)
        m.box("Trophy vitrine/orb bottom", CERAMIC, x-2.2, 18.0, 15.0, x+2.2, 19.6, 19.4)
        m.box("Trophy vitrine/orb band", GRAPHITE, x-2.4, 19.6, 14.8, x+2.4, 20.3, 19.6)
        m.box("Trophy vitrine/orb top", top_mat, x-2.2, 20.3, 15.0, x+2.2, 22.0, 19.4)
        m.box("Trophy vitrine/orb button", accent_mat, x-.7, 19.4, 14.5, x+.7, 20.5, 15.1)


DESIGNS = {
    "slots": slots, "blackjack": blackjack, "poker": poker, "omaha": omaha,
    "american_roulette": american_roulette, "european_roulette": european_roulette,
    "coin_flip": coin_flip, "chuck_a_luck": chuck_a_luck, "hilo": hilo, "red_dog": red_dog,
    "fan_tan": fan_tan, "andar_bahar": andar_bahar, "boule": boule, "stud": stud,
    "mines": mines, "limbo": limbo, "crash": crash, "royale_reception": reception,
    "royale_automaton_grand": automaton, "royale_carpet": carpet, "royale_chandelier": chandelier,
    "royale_column": column, "royale_floor_lamp": lamp, "royale_screen": screen,
    "royale_settee": settee, "royale_sign_royale": sign, "royale_sign_cards": sign,
    "royale_sign_classic": sign, "royale_sign_mechanisms": sign,
    "royale_table_perch": perch, "royale_vitrine": vitrine,
}


def overhaul(model):
    DESIGNS[model.key](model)
    return model
