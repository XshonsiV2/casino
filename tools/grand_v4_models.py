"""V4 voxel construction over the V3.3 playfields and frozen assembly rigs."""

from dataclasses import replace

from grand_v3_geometry import raster_disc, terraces
from grand_v33_regional import (
    BRONZE, CERAMIC, CORAL, CYAN, FOAM, GRAPHITE, IRIS, MINERAL, MOSS, NIGHT,
    PATINA, STEEL, WOOD, remove, shell,
)


def slots(m):
    remove(m, "Cabinet/", "Prismatic hood/", "Marquee/")
    shell(m, "Porygon cabinet", (
        ("lower processor", "terminal_blue", 5, 4, 6, 27, 14.5, 27),
        ("return aperture", GRAPHITE, 10, 6, 4.5, 22, 9, 6.2),
        ("return lip", CERAMIC, 9, 5, 3.7, 23, 6.1, 7),
        ("vertical backplane", STEEL, 8, 14, 15, 24, 37, 29),
        ("rear service cassette", GRAPHITE, 11, 19, 28.8, 21, 34, 31.5),
        ("service pull", CYAN, 14, 25, 31.2, 18, 28, 32),
        ("forehead", CORAL, 5, 36, 8, 27, 41, 26),
        ("temple step", "rose_ceramic", 7, 41, 10, 25, 44, 24),
        ("upper prism", CORAL, 10, 44, 12, 22, 47, 22),
        ("diagnostic visor", GRAPHITE, 8, 35.5, 6.2, 23, 39.5, 8.5),
        ("diagnostic lens", CYAN, 9, 36.5, 5.9, 22, 38.5, 6.35),
        ("side actuator bearing", STEEL, 24, 18, 10, 30.5, 24, 17),
    ))
    for x, material in ((7, "terminal_blue"), (25, CORAL)):
        terraces(m, "Skid and stressed cheek", x, 16, (
            (0, 2, 5, 12, GRAPHITE), (2, 5, 4.5, 10, CERAMIC),
            (5, 16, 3.5, 8, material), (16, 33, 2.75, 7, material),
            (33, 37, 3.5, 8, STEEL),
        ))


def blackjack(m):
    remove(m, "Joinery/pier", "Joinery/dealer apron", "Salon/dealer plinth",
           "Salon/under stretcher", "Salon/stretcher inlay", "Canopy/structural",
           "Canopy/trunk", "Canopy/bloom", "Canopy/end-seat", "Playfield/wager rosette")
    for x, z, reach in ((16, 25, 9), (40, 29, 10), (64, 25, 9)):
        terraces(m, "Apricorn trunk", x, z, (
            (0, 2, reach, 5, MOSS), (2, 5, 6, 4.5, WOOD),
            (5, 12, 4, 3.5, WOOD), (12, 15.4, 6.5, 5.6, MOSS),
        ))
        m.box("Apricorn trunk/rear root", WOOD, x-3, 0, z+4, x+3, 3, z+9)
    for x, direction in ((15, -1), (65, 1)):
        for step in range(4):
            cx = x+direction*step*2.3
            y = 10+step*1.4
            wide = (5, 7, 6, 3)[step]
            m.box("Leaf counterbrace", MOSS, cx-2, y, 25-wide, cx+2, y+2, 25+wide)
    shell(m, "Bloom on rear apron", (
        ("rootstock", MOSS, 38, 14, 40, 42, 25, 44),
        ("outer sepals", MOSS, 34, 21, 39, 46, 24, 46),
        ("left petal", CORAL, 30, 23, 40, 38, 27, 45),
        ("right petal", CORAL, 42, 23, 40, 50, 27, 45),
        ("back petal", "rose_ceramic", 35, 24, 44, 45, 28, 47),
        ("front petal", "rose_ceramic", 36, 24, 37.5, 44, 27, 41),
        ("throat", "amber_enamel", 37, 24, 41, 43, 29.5, 45),
    ))


def crash(m):
    remove(m, "Joinery/pier", "Launch/terraced pad", "Launch/pad ring",
           "Launch/blast pit", "Flight tower/", "Flight monitor/", "Gantry/rail lining",
           "Gantry/rear lining", "Gantry/guide cantilever", "Gantry/crane trolley",
           "Gantry/launch cradle", "Gantry/dock collar", "Gantry/conduit",
           "Launch/deck marker")
    for y, x0, x1, z0, z1, material in (
        (14, 19, 55, 19, 51, GRAPHITE),
        (15.4, 21, 53, 21, 49, CORAL),
        (16.8, 23, 51, 23, 47, STEEL),
    ):
        m.box("Octagonal blast stage/centre", material, x0, y, z0+5, x1, y+1.4, z1-5)
        for end in (z0, z1-5):
            m.box("Octagonal blast stage/cut corner", material, x0+5, y, end, x1-5, y+1.4, end+5)
    for x, z in ((25, 26), (49, 42), (78, 40), (87, 20)):
        terraces(m, "Ground anchor", x, z, (
            (0, 2, 6, 5, GRAPHITE), (2, 8.5, 4, 3, "launch_blue"),
        ))
    for y in (16, 36, 56):
        for i in range(8):
            x, lift = 61+i*2.55, y+i*2.55
            m.box("Rotom tower/double stringer", CORAL, x, lift, 32.2, x+3.2, lift+3.1, 35.7)
            m.box("Rotom tower/double stringer", STEEL, x, lift, 48, x+3.2, lift+3.1, 51.2)
    shell(m, "Rotom telemetry", (
        ("equipment footing", GRAPHITE, 81, 14, 40, 102, 20, 47),
        ("monitor neck", STEEL, 90, 19, 41, 100, 34, 46),
        ("visor hood", CORAL, 85, 33, 39.9, 106, 53, 48),
        ("display gasket", GRAPHITE, 86.7, 34, 39, 104.3, 51, 40.1),
        ("display field", "terminal_blue", 88, 35.4, 38.8, 103, 49.6, 39.2),
        ("lightning bus", CYAN, 89, 50, 38.85, 102, 50.8, 39.1),
        ("dorsal radiator", CORAL, 62, 75.5, 35, 81, 78.5, 48),
    ))
    # Build broader, shorter Rotom-style control surfaces within the flight envelope.
    fins = {"Rocket/fin x", "Rocket/fin z", "Rocket/fin pod x", "Rocket/fin pod z"}
    m.boxes = [
        replace(c, material=CORAL if c.low[1] > 36 else CERAMIC)
        if c.bone == "rocket" and c.name == "Rocket/stepped fuselage" else c
        for c in m.boxes if c.bone != "rocket" or c.name not in fins
    ]
    m.bone = "rocket"
    try:
        for low, high, y0, y1, finish in (
            (5.5, 9.1, 18.6, 21, GRAPHITE),
            (4.5, 8.1, 21, 24, CORAL),
            (3.5, 6.4, 24, 27.4, CERAMIC),
        ):
            for side in (-1, 1):
                x0, x1 = sorted((37+side*low, 37+side*high))
                z0, z1 = sorted((34+side*low, 34+side*high))
                m.box("Rotom flight deck/wing", finish, x0, y0, 32.4, x1, y1, 35.6)
                m.box("Rotom flight deck/tailplane", finish, 35.4, y0, z0, 38.6, y1, z1)
    finally:
        m.bone = None


def reception(m):
    remove(m, "Reception/", "Expedition desk/")
    for x0, x1, z, end in ((2, 11, 9, 29), (11, 20, 5, 29),
                            (20, 44, 1, 19), (44, 53, 5, 29), (53, 62, 9, 29)):
        m.box("Expedition horseshoe/kick", GRAPHITE, x0, 0, z+1, x1, 2.5, end)
        m.box("Expedition horseshoe/front shell", CERAMIC, x0, 2.5, z+.5, x1, 15.5, end-1)
        m.box("Expedition horseshoe/fascia", CORAL, x0, 13, z, x1, 15, z+.6)
        m.box("Expedition horseshoe/recess", STEEL, x0, 15.5, z+.65, x1, 17.8, end-.5)
        m.box("Expedition horseshoe/counter", CERAMIC, x0, 17.8, z, x1, 19.8, end)
    shell(m, "Expedition check-in", (
        ("left cabinet", FOAM, 4, 2.5, 26.5, 16, 15.5, 30),
        ("right cabinet", FOAM, 48, 2.5, 26.5, 60, 15.5, 30),
        ("terminal foot", GRAPHITE, 36, 19.8, 11, 46, 22, 17),
        ("terminal cabinet", CORAL, 33.5, 22, 9, 48.5, 28, 18),
        ("terminal hood", CERAMIC, 33.5, 27.4, 8.5, 48.5, 29.4, 18.5),
        ("terminal recess", GRAPHITE, 35, 23, 8.5, 47, 27, 9.2),
        ("terminal screen", CYAN, 36, 24, 8.35, 46, 26, 8.7),
        ("trail plate", "mark_sign_royale", 23, 5.5, .7, 41, 12, 1.55),
        ("maps stand", WOOD, 15, 19.8, 11, 23, 22, 17),
        ("maps leaf", CERAMIC, 15.5, 22, 11.5, 22.5, 22.6, 16.5),
    ))


def poker(m):
    remove(m, "Joinery/pier", "Lunar/")
    for z in (25, 38):
        for x, direction in ((28, 1), (84, -1)):
            for step, (y0, y1, half) in enumerate(((0, 4, 8), (4, 8, 7), (8, 12, 7), (12, 16.4, 7))):
                cx = x+step*6*direction
                m.box("Umbreon arch/voussoir", NIGHT if step % 2 else GRAPHITE,
                      cx-half, y0, z-4, cx+half, y1, z+4)
        m.box("Umbreon arch/lintel", NIGHT, 40, 13.5, z-4, 72, 16.4, z+4)
        m.box("Umbreon arch/keystone", "amber_enamel", 52, 10, z-4.5, 60, 16.3, z-3.5)
    m.box("Umbreon arch/transom", GRAPHITE, 48, 14.4, 23, 64, 16.4, 42)


def omaha(m):
    remove(m, "Joinery/pier", "Psychic/pier", "Psychic/corbel bridge")
    for x in (27, 85):
        terraces(m, "Espeon prism/spread foot", x, 33, (
            (0, 2.5, 11, 10, NIGHT), (2.5, 5, 8, 7, CERAMIC),
            (5, 8, 5, 5, IRIS), (8, 11, 9, 6.5, "moon_enamel"),
            (11, 14, 11, 8, IRIS), (14, 16.5, 7, 6, CERAMIC),
        ))
        for z0, z1 in ((22.5, 26), (40, 43.5)):
            m.box("Espeon prism/side rib", CERAMIC, x-5, 2, z0, x+5, 5.1, z1)
    m.box("Espeon prism/suspended tie", IRIS, 27, 13.4, 30, 85, 16.5, 36)


def american_roulette(m):
    remove(m, "Joinery/pier", "Liberty/octagonal base", "Liberty/base medallion", "Voltaic case/")
    shell(m, "Voltorb switchgear", (
        ("flat steel cabinet shoe", GRAPHITE, 10, 0, 11, 38, 2, 37),
        ("lower ceramic module", CORAL, 12, 2, 13, 36, 8, 35),
        ("insulating joint", GRAPHITE, 11, 8, 12, 37, 9.5, 36),
        ("upper ceramic module", CERAMIC, 13, 9.5, 14, 35, 14.5, 34),
        ("contact tab", CYAN, 20, 7.4, 11.8, 28, 10.1, 13),
        ("pit stop gantry", STEEL, 31, 11, 20, 94, 14.5, 28),
        ("service stand", GRAPHITE, 88, 0, 18, 99, 14.5, 30),
    ))
    for x in (11, 37):
        for y in (3, 5, 7):
            m.box("Voltorb switchgear/coil rib", STEEL, x-1.6, y, 16, x+1.6, y+.85, 32)


def european_roulette(m):
    remove(m, "Joinery/pier", "Continental/skirt", "Energy cell/")
    for y0, y1, radius, material in ((0, 2, 11, GRAPHITE), (2, 6.5, 12, CORAL),
                                     (6.5, 8, 11, NIGHT), (8, 13, 10, CERAMIC),
                                     (13, 14.5, 8, STEEL)):
        raster_disc(m, "Electrode reaction vessel", 24, y0, 24, radius, 0, y1-y0,
                    material, step=2.2)
    for x in (15, 33):
        m.box("Electrode reaction vessel/insulator", CERAMIC, x-2, 0, 10, x+2, 4.5, 15)
    for x in (63, 92):
        terraces(m, "Coupled ceramic conductor", x, 24, (
            (0, 3, 6, 5, GRAPHITE), (3, 10, 3, 4, CERAMIC),
            (10, 14.5, 5, 6.5, STEEL),
        ))
    m.box("Coupled ceramic conductor/tie", CORAL, 63, 11, 22, 92, 13.6, 26)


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
    remove(m, "Gantry/foot", "Joinery/pier", "Magnetic fork/",
           "Suspension/bearing gear", "Suspension/bridge crest")
    for x, d, material in ((16, 1, CORAL), (64, -1, "magnet_blue")):
        terraces(m, "Magnemite magnet/stand", x, 27, (
            (0, 2.5, 8, 8, GRAPHITE), (2.5, 10.4, 5, 5, CERAMIC),
            (15, 24, 5, 5, STEEL), (24, 51.5, 4.8, 5, material),
        ))
        for y in (24, 46):
            u, v = sorted((x, x+d*9))
            m.box("Magnemite magnet/cast pole arm", material, u-2, y, 22, v+2, y+5, 31)
            m.box("Magnemite magnet/porcelain pole shoe", CERAMIC, v-2 if d > 0 else u-2,
                  y-.5, 21, v+2 if d > 0 else u+2, y+5.5, 29)
    m.box("Magnemite magnet/centre trestle", GRAPHITE, 35, 0, 27, 45, 10.4, 34)


def hilo(m):
    remove(m, "Joinery/pier", "Joinery/dealer apron", "Opposed terminal/")
    for x, z, material, height in ((17, 25, CORAL, 29), (47, 28, "terminal_blue", 27)):
        terraces(m, "Charge terminal/offset pedestal", x, z, (
            (0, 2.5, 7, 6, GRAPHITE), (2.5, 9, 4, 5, material),
            (9, 12.5, 7, 5.5, CERAMIC),
        ))
        m.box("Charge terminal/case", material, x-6, 18, 34, x+6, height, 40)
        m.box("Charge terminal/ceramic minus", CERAMIC, x-3.6, 23.5, 33.6, x+3.6, 25, 34.1)
    m.box("Charge terminal/ceramic plus stem", CERAMIC, 16.2, 20.8, 33.5, 17.8, 27.6, 34.1)
    m.box("Charge terminal/insulated display bridge", GRAPHITE, 17, 19, 38.5, 47, 22, 41)


def red_dog(m):
    remove(m, "Joinery/pier", "Scarlet/apron bridge", "Hearth/")
    for x in (19, 61):
        terraces(m, "Growlithe fired-clay hearth", x, 24, (
            (0, 2.25, 11, 8, MINERAL), (2.25, 5, 9, 7, "rose_ceramic"),
            (5, 9.5, 7, 6, CORAL), (9.5, 12.6, 10, 6, MINERAL),
        ))
        for x0 in (x-4, x+2):
            m.box("Growlithe fired-clay hearth/air intake", GRAPHITE, x0, 6, 17.7,
                  x0+2.5, 8.7, 18.2)
    m.box("Growlithe fired-clay hearth/flue", "rose_ceramic", 19, 10, 21, 61, 12.5, 26)
    m.box("Growlithe fired-clay hearth/ash drawer", STEEL, 34, 8, 19.7, 46, 11, 22)


def fan_tan(m):
    remove(m, "Joinery/pier", "Chamber/main plinth", "Thermal exchange/manifold",
           "Thermal exchange/heat shield", "Thermal exchange/air slot")
    for y0, y1, radius, material in ((0, 2, 12, MINERAL), (2, 6, 13, BRONZE),
                                     (6, 9, 12, CORAL), (9, 12.5, 10, "amber_enamel")):
        raster_disc(m, "Torkoal thermal carapace", 40, y0, 25, radius, 0, y1-y0,
                    material, step=2.5)
    for x in (18, 62):
        m.box("Torkoal thermal carapace/landing foot", MINERAL, x-4, 0, 19, x+4, 3.2, 29)
        m.box("Torkoal thermal carapace/rib", CORAL, x-3.5, 3.2, 21, x+3.5, 12.5, 27)
    shell(m, "Torkoal exhaust bank", (
        ("manifold", MINERAL, 22, 20, 37.5, 58, 23.5, 41),
        ("left vent", BRONZE, 24, 23.5, 37.5, 30, 27.5, 40.5),
        ("right vent", BRONZE, 50, 23.5, 37.5, 56, 27.5, 40.5),
        ("left vent cap", "amber_enamel", 23, 27.5, 37, 31, 29.5, 41),
        ("right vent cap", "amber_enamel", 49, 27.5, 37, 57, 29.5, 41),
    ))


def andar_bahar(m):
    remove(m, "Joinery/pier", "Joinery/dealer apron")
    for y, x0, x1, material in (
        (0, 14, 40, MINERAL), (3, 17, 37, BRONZE), (6, 13, 41, "amber_enamel"),
        (9, 19, 35, BRONZE), (12, 14, 40, MINERAL),
    ):
        m.box("Sun stone/stepped bearing", material, x0, y, 21, x1, min(13.5, y+3), 33)
    for y, x0, x1 in ((0, 59, 84), (2.5, 56, 77), (6, 54, 67), (9.5, 58, 72), (12, 61, 82)):
        m.box("Moon stone/open crescent", IRIS, x0, y, 20, x1, min(13.5, y+3.5), 34)
    for x, material in ((24, BRONZE), (71, NIGHT)):
        m.box("Split mineral platform/lip", material, x-16, 12.5, 27, x+16, 14.7, 36)


def boule(m):
    remove(m, "Joinery/pier", "Harbor compass/case fin", "Wheel crown/lantern")
    for y0, y1, radius, material in ((0, 2.5, 13, MINERAL), (2.5, 7, 10, PATINA),
                                     (7, 11, 8, BRONZE), (11, 14.5, 12, PATINA)):
        raster_disc(m, "Harbor compass/riveted quay", 28, y0, 37, radius, 0, y1-y0,
                    material, step=2.5)
    for x, z, x1, z1 in ((25, 11.5, 31, 24), (5, 28, 20, 35),
                         (36, 28, 51, 35), (12, 45, 24, 56), (32, 45, 44, 56)):
        m.box("Harbor compass/stepped point", BRONZE, x, 20, z, x1, 22.1, z1)
        m.box("Harbor compass/point enamel", FOAM, x+1, 22.1, z+1, x1-1, 22.8, z1-1)
    m.box("Harbor compass/board trestle", GRAPHITE, 65, 0, 32, 82, 14.5, 46)
    m.box("Harbor compass/navigation beacon", "amber", 24, 36.8, 59, 33, 42, 62)


def stud(m):
    remove(m, "Joinery/pier", "Aura/faceted lateral tip")
    for x, direction in ((19, 1), (77, -1)):
        for step in range(4):
            cx = x+step*2.4*direction
            m.box("Aura counterfort/pier", NIGHT if step % 2 == 0 else "terminal_blue",
                  cx-6, step*3, 20, cx+6, step*3+3.4, 31)
        m.box("Aura counterfort/crest", "mark_aura_field", x-4, 3, 19.6, x+4, 9, 20.25)
    m.box("Aura counterfort/centre span", NIGHT, 18, 10.7, 24, 78, 12.65, 29)


def mines(m):
    remove(m, "Joinery/pier", "Vault/safe plinth", "Vault/crown", "Vault/pediment",
           "Excavation/")
    for x in (17, 62):
        for y0, y1, half, material in ((0, 2.5, 9, MINERAL), (2.5, 6.5, 7, GRAPHITE),
                                       (6.5, 11.6, 5.5, IRIS)):
            m.box("Sableye excavation/skid", material, x-half, y0, 22, x+half, y1, 64)
        for i, height in enumerate((5.5, 9, 7)):
            x0 = x-5+i*3.2
            m.box("Sableye excavation/crystal seam", IRIS, x0, 18.4, 68,
                  x0+3.3, 18.4+height, 72.5)
            m.box("Sableye excavation/crystal tip", "ore_crystal", x0+.65, 18.3+height, 68.5,
                  x0+2.65, 20+height, 71.8)
    m.box("Sableye excavation/hinge deck", GRAPHITE, 10, 16.2, 67, 69, 19, 73.5)


def limbo(m):
    remove(m, "Joinery/pier", "Gantry/foot", "Bronze bell/dial cap", "Bronze bell/cap inscription")
    for x in (14, 66):
        terraces(m, "Bronzong founding stone", x, 31, (
            (0, 2, 8, 8, MINERAL), (2, 5.5, 7, 7, BRONZE),
            (5.5, 10.6, 5, 5.5, PATINA),
        ))
        m.box("Bronzong founding stone/insulated stand", CERAMIC, x-4, 15.5, 27.5, x+4, 20, 35)
    raster_disc(m, "Bronzong rear yoke", 40, 36, 37.2, 20, 16.8, 2.2, PATINA,
                axis="z", step=2)
    m.box("Bronzong rear yoke/riser", BRONZE, 35, 52, 29, 45, 60.3, 36)
    m.box("Bronzong rear yoke/crown", GRAPHITE, 30, 59.5, 27, 50, 62.5, 37)
    m.box("Bronzong founding stone/transom", MINERAL, 14, 8, 27, 66, 10.6, 36)


def automaton(m):
    remove(m, "Dispatch automaton/")
    shell(m, "Porygon expedition sculpture", (
        ("forward strut", STEEL, 7, 3.4, 13, 14, 22, 23),
        ("rear strut", STEEL, 18, 3.4, 16, 25, 20, 25),
        ("forward boot", "terminal_blue", 6.5, 3.4, 11, 14.5, 7.2, 24),
        ("rear boot", "terminal_blue", 17.5, 3.4, 14, 25.5, 7.2, 26),
        ("keel", CORAL, 6, 17, 11, 26, 24, 25),
        ("mid hull", "rose_ceramic", 5, 23, 11.5, 27, 31, 24),
        ("keel service plate", CYAN, 9, 20, 10.5, 23, 23, 12),
        ("tail root", "terminal_blue", 12, 22, 24, 20, 29, 29),
        ("tail", CYAN, 14, 25, 29, 18, 33, 31.5),
        ("right hinge", GRAPHITE, 22, 24, 12, 30, 29, 21),
        ("left hinge", GRAPHITE, 2, 24, 12, 10, 29, 21),
        ("neck", CORAL, 9, 29, 13, 23, 37, 23),
        ("head cheek", "rose_ceramic", 6, 36, 12, 26, 43, 24),
        ("crest", CORAL, 10, 43, 14, 22, 48, 23),
        ("beak", "terminal_blue", 10, 34, 5, 22, 38.5, 13),
        ("beak tip", CYAN, 13, 35, 2.5, 19, 38, 5.5),
        ("visor", GRAPHITE, 8, 39, 11, 24, 42, 12.5),
        ("viewport left", CYAN, 9.5, 39.7, 10.8, 13, 41.2, 11.2),
        ("viewport right", CYAN, 19, 39.7, 10.8, 22.5, 41.2, 11.2),
    ))


def carpet(m):
    remove(m, "Route atlas/")
    m.box("Expedition route/woven field", "mark_v4_route", 0, 0, 0, 48, .34, 48)


def chandelier(m):
    remove(m, "Star crown/", "Suspension/balanced collar", "Suspension/collar lip",
           "Crown/", "Ring/")
    shell(m, "Clefairy star", (
        ("central stem", STEEL, 22.4, 20, 22.4, 25.6, 28, 25.6),
        ("star heart", "rose_ceramic", 18, 16, 18, 30, 22, 30),
        ("axis arms", CERAMIC, 6, 16.5, 22, 42, 20, 26),
        ("cross arms", CERAMIC, 22, 16.5, 6, 26, 20, 42),
        ("centre diffuser", "amber", 21, 11, 21, 27, 16.4, 27),
        ("lower star tip", "rose_ceramic", 22.5, 8, 22.5, 25.5, 11, 25.5),
    ))
    for x, z in ((8, 24), (40, 24), (24, 8), (24, 40)):
        m.box("Clefairy star/corolla", "rose_ceramic", x-3, 16, z-3, x+3, 21.5, z+3)
        m.box("Clefairy star/opal pendant", "opal", x-2, 11.5, z-2, x+2, 16, z+2)
        m.box("Clefairy star/finial", CERAMIC, x-1.1, 9, z-1.1, x+1.1, 11.5, z+1.1)


def column(m):
    remove(m, "Column/", "League pillar/")
    terraces(m, "Liga column", 16, 16, (
        (0, 2.5, 14.6, 14.6, GRAPHITE), (2.5, 5, 12, 12, FOAM),
        (5, 8, 10.3, 10.3, CERAMIC), (8, 13, 8, 8, CERAMIC),
        (13, 40, 6.5, 6.5, "mark_v4_fluting"), (40, 43, 8, 8, CORAL),
        (43, 67, 6.5, 6.5, "mark_v4_fluting"), (67, 72, 8, 8, CERAMIC),
        (72, 75, 10.3, 10.3, CERAMIC), (75, 78, 12, 12, FOAM),
        (78, 80, 14.6, 14.6, CERAMIC),
    ))


def lamp(m):
    remove(m, "Lamp/", "Twin beacon/")
    terraces(m, "Chinchou beacon foot", 8, 8, (
        (0, 1.5, 6.5, 5.75, GRAPHITE), (1.5, 4.4, 4.6, 4.8, "terminal_blue"),
        (4.4, 8, 2.5, 2.5, CERAMIC), (8, 31, 1.4, 1.4, STEEL),
        (31, 33, 2.1, 2.1, "terminal_blue"),
    ))
    for x, lift, material in ((3.4, 35, "amber"), (12.6, 40, "opal")):
        m.box("Chinchou beacon/arm", STEEL, min(x, 8)-.7, 31.5, 7.25,
              max(x, 8)+.7, 33.2, 8.75)
        m.box("Chinchou beacon/upright", "terminal_blue", x-.85, 32.8, 7.1, x+.85, lift, 8.9)
        terraces(m, "Chinchou beacon/glazed pod", x, 8, (
            (lift, lift+1.2, 2.25, 2.25, GRAPHITE), (lift+1.2, lift+6, 2.65, 2.65, material),
            (lift+6, lift+7.5, 1.8, 1.8, CYAN),
        ))


def screen(m):
    remove(m, "Lattice/", "Gym partition/")
    for x in (3.5, 24, 44.5):
        terraces(m, "Gym partition/post", x, 8, (
            (0, 3, 3.3, 3.6, GRAPHITE), (3, 42, 1.8, 2, WOOD),
            (42, 45, 2.8, 2.8, CERAMIC), (45, 48, 2, 2, "amber"),
        ))
    for x in (3.5, 24):
        m.box("Gym partition/captive base", NIGHT, x, 6, 6, x+20.5, 16, 10)
        m.box("Gym partition/head rail", WOOD, x, 38, 6, x+20.5, 41.5, 10)
        for step in range(4):
            a = x+3+step*4.4
            m.box("Gym partition/vertical fret", FOAM, a, 16, 7, a+1, 38, 9)
        for y in (21, 34):
            m.box("Gym partition/cross rail", CERAMIC, x, y, 7.5, x+20.5, y+1, 8.5)
        m.box("Gym partition/gym crest", "mark_v4_crest", x+6, 21, 5.9, x+14, 30, 7.5)


def settee(m):
    remove(m, "Frame/", "Upholstery/", "Rest lounge/")
    shell(m, "Snorlax lounge", (
        ("left ski", WOOD, 3, 0, 3, 10, 3, 28),
        ("right ski", WOOD, 38, 0, 3, 45, 3, 28),
        ("base shell", FOAM, 2, 3, 4, 46, 9, 28),
        ("back support", FOAM, 3, 8, 24, 45, 22, 29),
        ("scalloped crown", MOSS, 8, 22, 24, 40, 26, 28.5),
        ("top left ear", FOAM, 8, 25, 24.5, 14, 29, 28),
        ("top right ear", FOAM, 34, 25, 24.5, 40, 29, 28),
    ))
    for x in (8, 19, 30):
        m.box("Snorlax lounge/seat cushion", "expedition_canvas", x, 9, 5.5, x+10, 12.6, 24)
        m.box("Snorlax lounge/back pillow", "expedition_canvas", x, 13, 22.8, x+10, 24.5, 25.5)
    for x in (2, 40):
        m.box("Snorlax lounge/arm bolster", FOAM, x, 8, 7, x+6, 17, 25)
        m.box("Snorlax lounge/rolled armrest", "expedition_canvas", x+.5, 17, 8,
              x+5.5, 19, 23.5)


def sign(m):
    remove(m, "Sign/", "Wayfinding/")
    key = m.key.removeprefix("royale_sign_")
    finish, x0, x1, y = {
        "cards": (IRIS, 2, 30, 17),
        "classic": (FOAM, 3, 29, 18),
        "mechanisms": (PATINA, 1.5, 30.5, 16),
        "royale": (CORAL, 2, 30, 17),
    }[key]
    for x in (6, 26):
        terraces(m, "Sign gantry/foot", x, 8, (
            (0, 2, 4.5, 4.5, GRAPHITE), (2, 5, 3.2, 3.5, finish),
            (5, 20, 1.5, 1.7, STEEL),
        ))
    m.box("Sign gantry/edge", finish, x0, y, 4.7, x1, 29, 11.5)
    m.box("Sign gantry/face", f"mark_sign_{key}", x0+1, y+1.05, 4.4, x1-1, 28, 4.75)
    m.box("Sign gantry/back", GRAPHITE, x0+1, y+1, 11.45, x1-1, 28, 12.2)
    if key == "classic":
        m.box("Terminal crown", CERAMIC, 10, 28.5, 6, 22, 32, 10)
    elif key == "cards":
        for x, rise in ((6, 2.2), (14, 3), (22, 1.8)):
            m.box("Fanned deck index", CERAMIC, x, 28.8, 6.5, x+4.5, 28.8+rise, 10)
    elif key == "mechanisms":
        for x in (5, 23):
            m.box("Laboratory isolator", CERAMIC, x, 28.6, 5.8, x+4, 31, 10.4)
    else:
        m.box("Liga gable", CERAMIC, 9, 28.5, 6, 23, 30.3, 10)
        m.box("Liga gable/cap", finish, 12, 30.3, 6.5, 20, 32, 9.5)


def perch(m):
    remove(m, "Perch/", "Apricorn stool/")
    for x in (3.5, 12.5):
        for z in (3.5, 12.5):
            terraces(m, "Apricorn split leg", x, z, (
                (0, 1.15, 1.7, 1.65, GRAPHITE), (1.15, 5.6, 1.15, 1.15, WOOD),
            ))
        m.box("Apricorn split leg/stretcher", WOOD, x-.65, 2.4, 3.5, x+.65, 3.6, 12.5)
    m.box("Apricorn split leg/crossmember", CERAMIC, 3.5, 2.55, 7.35, 12.5, 3.45, 8.65)
    m.box("Apricorn seat/ferrule", MOSS, 1.6, 5.6, 2.2, 14.4, 6.45, 13.8)
    m.box("Apricorn seat/grain", WOOD, 2, 6.45, 2.6, 14, 8, 13.4)
    for z in (2.1, 13.4):
        m.box("Apricorn seat/rolled edge", WOOD, 3.2, 6.45, z, 12.8, 7.5, z+.5)


def vitrine(m):
    remove(m, "Cabinet/plinth", "Cabinet/side", "Cabinet/drawer", "Cabinet/rear",
           "Cabinet/cornice", "Cabinet/canopy finial", "Museum specimens/")
    for x in (9, 39):
        terraces(m, "Fossil gallery/pier", x, 16, (
            (0, 2, 6, 9, MINERAL), (2, 6.5, 4, 6, PATINA),
            (6.5, 13, 5.4, 6.5, CERAMIC),
        ))
    m.box("Fossil gallery/display beam", PATINA, 9, 10.7, 13, 39, 13.2, 19)
    m.box("Fossil gallery/roof spine", STEEL, 4, 28.2, 10, 44, 29.8, 23)
    for x in (8, 39):
        m.box("Fossil gallery/roof tie", CERAMIC, x-1.3, 27.6, 5.3, x+1.3, 30.3, 26.9)
    for x, material in ((11, CERAMIC), (24, "amber_enamel"), (37, PATINA)):
        m.box("Fossil gallery/sample bed", MINERAL, x-3.8, 16.25, 13.4, x+3.8, 18, 21)
        for step in range(3):
            m.box("Fossil gallery/specimen strata", material,
                  x-3.5+step, 18+step*1.15, 14.3+step*.5,
                  x+3.5-step, 19.15+step*1.15, 20-step*.5)
    m.box("Fossil gallery/vertebra impression", CERAMIC, 22, 21.45, 16, 26, 22.3, 18.5)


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
