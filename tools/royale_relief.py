"""Art Déco reliefs on authored Grand and interior model surfaces."""

from grand_v3_geometry import frame

# Each entry selects the cabinet, cast body, apron, or trim that receives the detail.
# The fourth field supplies the face of a jewel or the material between raised ribs.
ASSEMBLY_DETAILS = {
    "slots": ("Pokedex cabinet/lower base", "north", "ribs", "amber_enamel"),
    "blackjack": ("Joinery/stepped apron", "north", "rail", "emerald_baize"),
    "poker": ("Joinery/stepped apron", "north", "rail", "royal_navy_baize"),
    "european_roulette": ("Joinery/stepped apron", "north", "rail", "crimson_lacquer"),
    "american_roulette": ("Joinery/stepped apron", "north", "rail", "amber_enamel"),
    "coin_flip": ("Mint/terraced plinth", "north", "badge", "amber_enamel"),
    "hilo": ("Trainer terminal/case", "south", "ribs", "terminal_blue"),
    "chuck_a_luck": ("Electric coil/stand", "north", "ribs", "magnet_blue"),
    "red_dog": ("Fire hearth/pier", "north", "badge", "fire_glow"),
    "fan_tan": ("Johto pavilion/plinth", "north", "rail", "crimson_lacquer"),
    "andar_bahar": ("Palaces/stepped foundations", "south", "rail", "psychic_violet"),
    "boule": ("Joinery/stepped apron", "north", "rail", "league_ceramic"),
    "stud": ("Court/dais wall", "south", "rail", "emerald_baize"),
    "mines": ("Crystal vault/skid", "north", "rail", "ore_crystal"),
    "limbo": ("Psychic reactor/transom", "south", "badge", "psychic_glow"),
    "crash": ("Console/cast body", "south", "ribs", "magenta_glow"),
    "omaha": ("Joinery/stepped apron", "north", "rail", "psychic_violet"),
    "royale_reception": ("Royale horseshoe/front shell", "north", "badge", "crimson_lacquer"),
    "royale_chandelier": ("Art deco chandelier/lower finial", "down", "badge", "opal"),
    "royale_automaton_grand": ("Royale concierge automaton/mid hull", "west", "badge", "league_ceramic"),
    "royale_settee": ("Royale settee/back shell", "south", "rail", "lounge_teal"),
    "royale_screen": ("Royale screen/base", "north", "rail", "crimson_lacquer"),
    "royale_column": ("Royale column", "north", "ribs", "league_ceramic"),
    "royale_floor_lamp": ("Art deco lamp/lantern", "north", "ribs", "amber"),
    "royale_vitrine": ("Cabinet/sill", "north", "rail", "crimson_lacquer"),
    "royale_sign_royale": ("Sign gantry/back", "south", "badge", "crimson_lacquer"),
    "royale_sign_classic": ("Sign gantry/back", "south", "badge", "terminal_blue"),
    "royale_sign_cards": ("Sign gantry/back", "south", "badge", "psychic_violet"),
    "royale_sign_mechanisms": ("Sign gantry/back", "south", "badge", "ore_crystal"),
    "royale_table_perch": ("Royale stool/velvet seat", "north", "rail", "lounge_teal"),
    "royale_lounge_armchair": ("Frame/apron", "north", "badge", "crimson_velvet"),
    "royale_loveseat": ("Frame/back casing", "south", "rail", "crimson_velvet"),
    "royale_ottoman_bench": ("Frame/apron", "north", "rail", "royal_violet"),
    "royale_coffee_table": ("Top/apron", "north", "rail", "league_ceramic"),
    "royale_bistro_table": ("Pedestal/stem", "north", "ribs", "mahogany_rich"),
    "royale_velvet_stanchion": ("Post/shaft", "north", "ribs", "brass_dark"),
    "royale_zone_directory": ("Base/cabinet", "north", "badge", "royal_violet"),
    "royale_lectern_welcome": ("Lectern/drape", "north", "badge", "crimson_lacquer"),
    "royale_vip_booth": ("Back/rear shell", "south", "rail", "royal_violet"),
    "royale_vip_table": ("Pedestal/core", "north", "badge", "royal_violet"),
    "royale_vip_standard": ("Standard/plinth", "north", "badge", "royal_violet"),
    "royale_trophy_vitrine": ("Canopy/cornice", "north", "rail", "crimson_velvet"),
    "royale_trophy_shelf": ("Crown/cornice", "north", "rail", "crimson_velvet"),
    "royale_medal_display": ("Base/body", "north", "badge", "league_ceramic"),
    "royale_sculpture_flame": ("Pedestal/plinth", "north", "badge", "fire_glow"),
    "royale_sculpture_tide": ("Pedestal/plinth", "north", "badge", "lapis"),
    "royale_sculpture_astral": ("Pedestal/plinth", "north", "badge", "psychic_glow"),
    "royale_sculpture_nature": ("Pedestal/plinth", "north", "badge", "emerald_baize"),
    "royale_blossom_tree": ("Planter/body", "north", "badge", "blossom_pink"),
    "royale_planter_bench": ("Bench/frame", "north", "rail", "crimson_velvet"),
    "royale_planter_divider": ("Trough/body", "north", "rail", "foliage_emerald"),
    "royale_grand_chandelier": ("Tier/lower crystals", "down", "badge", "amber"),
    "royale_wall_sconce": ("Lantern/housing", "north", "ribs", "amber"),
    "royale_elemental_lamp": ("Pillar/banner f", "north", "badge", "psychic_glow"),
    "royale_bar_backbar": ("Crown/entablature", "north", "rail", "amber_enamel"),
    "royale_bar_high_table": ("Stand/pedestal", "north", "badge", "league_ceramic"),
    "royale_wall_banner": ("Mount/rod", "north", "rail", "crimson_velvet"),
    "royale_accent_fountain": ("Basin/curb marble/north", "north", "rail", "ore_crystal"),
    "royale_grand_clock": ("Clock/base", "north", "badge", "amber_enamel"),
    "royale_crown_monument": ("Monument/dais", "north", "rail", "crimson_velvet"),
}


def profile(style, tint):
    # Face coordinates are fractions of the selected panel. The third axis is relief depth.
    if style == "rail":
        return [
            ("shadow bed", "brass_dark", (-1, -.75, 0), (1, .75, .22)),
            ("inlaid band", tint, (-.87, -.32, .22), (.87, .32, .43)),
            ("lower bead", "gold_filigree", (-.94, -.69, .22), (.94, -.41, .52)),
            ("upper bead", "gold_filigree", (-.94, .41, .22), (.94, .69, .52)),
        ]
    if style == "ribs":
        return [
            ("recess", tint, (-1, -1, 0), (1, 1, .24)),
            *[(f"flute {i}", "gold_filigree", (x-.09, -h, .24), (x+.09, h, .62))
              for i, (x, h) in enumerate(((-.64, .64), (-.32, .8), (0, .9), (.32, .8), (.64, .64)), 1)],
        ]
    return [
        ("shadow frame", "brass_dark", (-1, -.69, 0), (1, .69, .27)),
        ("cast bezel", "gold_filigree", (-.72, -1, .27), (.72, 1, .42)),
        ("enamel center", tint, (-.51, -.77, .42), (.51, .77, .64)),
        ("polished crest", "opal", (-.19, -.45, .64), (.19, .45, .76)),
    ]


def fit_detail(patch, dimensions, style, tint):
    _, _, axis, sign, lo, hi = patch
    first, second = (i for i in range(3) if i != axis)
    size = (min((hi[first]-lo[first])*.44, 7 if style == "rail" else 3.1),
            min((hi[second]-lo[second])*.40, 1.1 if style == "rail" else 3.3))
    if min(size) < .17 or (style != "rail" and min(size) < .4):
        return []
    center = [(a+b)/2 for a, b in zip(lo, hi)]
    plane = (lo, hi)[sign > 0][axis]
    # Keep the detail inside the original face's cell along its outward normal.
    space = (16 - plane % 16 if sign > 0 else plane % 16) if plane % 16 else 0
    if space < .24:
        return []

    def point(u, v, depth):
        pos = center.copy()
        pos[first] += u*size[0]
        pos[second] += v*size[1]
        pos[axis] = plane + depth*sign*min(1, space)
        return pos

    result = []
    for label, material, start, end in profile(style, tint):
        a, b = point(*start), point(*end)
        low = tuple(map(min, zip(a, b)))
        high = tuple(map(max, zip(a, b)))
        if not all(0 <= x < y <= cap for x, y, cap in zip(low, high, dimensions)):
            return []
        result.append((label, material, low, high))
    return result


def add_assembly_relief(model, visible_faces):
    if model.key == "royale_carpet":
        frame(model, "Raised woven binding", "gold_filigree", 1.25, .34, 1.25,
              46.75, 46.75, .52, .14)
        return model

    name, side, style, tint = ASSEMBLY_DETAILS[model.key]
    width, depth, height = model.dims
    dimensions = (width*16, height*16, depth*16)
    static = [cube for cube in model.boxes if cube.bone is None]
    patches = [patch for patch in visible_faces(static)
               if patch[0].name == name and patch[1] == side]

    def area(patch):
        _, _, axis, _, low, high = patch
        edges = [high[i]-low[i] for i in range(3) if i != axis]
        return min(edges[0], 16)*min(edges[1], 8)

    for patch in sorted(patches, key=area, reverse=True):
        details = fit_detail(patch, dimensions, style, tint)
        if not details:
            continue
        # Ignore adjacent faces. A positive volume intersection means the ornament
        # would cut into existing geometry or an animation's resting position.
        if any(all(max(a, x) < min(b, y) for a, b, x, y in zip(low, high, cube.low, cube.high))
               for _, _, low, high in details for cube in model.boxes):
            continue
        for label, material, low, high in details:
            model.box("Cast relief/"+label, material, *low, *high)
        return model
    raise ValueError(f"{model.key}: no room for {style} on the {side} of {name}")
