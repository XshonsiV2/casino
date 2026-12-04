"""Grand V3 voxel assemblies, mechanical pivots, and shared Art Déco joinery."""

from contextlib import contextmanager
from dataclasses import dataclass
from math import atan2, ceil, cos, floor, pi, sin

FACING = {"north": 0, "east": 90, "south": 180, "west": 270}
DIRECTIONS = (
    ("west", 0, -1), ("east", 0, 1), ("down", 1, -1),
    ("up", 1, 1), ("north", 2, -1), ("south", 2, 1),
)
MATERIALS = {
    "ebony": ("1f1c23", "wood"), "walnut": ("4d2f24", "wood"),
    "walnut_end": ("643f2d", "wood"), "amberwood": ("8a593a", "wood"),
    "brass_dark": ("7f5e38", "metal"), "brass": ("ba9458", "metal"),
    "gold": ("e1c17a", "metal"), "nickel": ("a4aeac", "metal"),
    "ivory": ("e8dcb9", "porcelain"), "ash": ("a6a7a1", "stone"),
    "marble": ("cfc7b9", "stone"), "porphyry": ("60424f", "stone"),
    "obsidian": ("1b2128", "stone"), "felt": ("1d5645", "cloth"),
    "jade": ("31826f", "stone"), "lake": ("1e4755", "cloth"),
    "lapis": ("2e6580", "stone"), "burgundy": ("732c43", "cloth"),
    "ruby": ("a43342", "stone"), "copper": ("b06c4c", "metal"),
    "amber": ("ffd088", "light"), "mint": ("9ee2bc", "light"),
    "opal": ("f5e4bf", "light"), "oxblood": ("4b2033", "cloth"),
    "card_back": ("6b2941", "card"), "glass": ("8cbab6", "glass"),
}


def rotate(x, z, facing):
    return {"north": (x, z), "east": (-z, x), "south": (-x, -z), "west": (z, -x)}[facing]


def snap(x):
    value = round(x, 4)
    return int(value) if value == int(value) else value


@dataclass(frozen=True)
class Cuboid:
    name: str
    low: tuple
    high: tuple
    material: str
    bone: str | None = None
    solid: bool = False


@dataclass(frozen=True)
class Motion:
    pivot: tuple
    gate: str
    channel: str
    keys: tuple
    transform: str
    preview: bool
    translation: tuple


class Assembly:
    def __init__(self, key, title, dims, root, *, legacy=(), category="game", registry=None):
        self.key = key
        self.title = title
        self.dims = dims  # X, Z, Y in blocks
        self.root = root  # X, Y, Z in blocks
        self.legacy = legacy
        self.category = category
        self.registry = registry or f"{key}_grand"
        self.boxes = []
        self.motions = {}
        self.anchors = {}
        self.seats = []
        self.bone = None

    def box(self, name, material, x0, y0, z0, x1, y1, z1, *, solid=False):
        low, high = tuple(map(snap, (x0, y0, z0))), tuple(map(snap, (x1, y1, z1)))
        w, d, h = self.dims
        assert all(0 <= a < b <= limit for a, b, limit in zip(low, high, (w*16, h*16, d*16))), (
            self.key, name, low, high)
        assert material in MATERIALS or material.startswith("mark_"), material
        self.boxes.append(Cuboid(name, low, high, material, self.bone, solid))

    def anchor(self, name, x, y, z):
        assert name not in self.anchors, (self.key, name)
        self.anchors[name] = (x, y, z)

    def seat(self, x, z, facing="south", mount_y=8):
        self.seats.append({"cell": [x, 0, z], "facing": facing, "mount": [x*16+8, mount_y, z*16+8]})

    @contextmanager
    def moving(self, name, pivot, gate, channel, keys, *, transform="rotation", preview=True, translation=()):
        assert self.bone is None and name not in self.motions
        self.motions[name] = Motion(pivot, gate, channel, tuple(keys), transform, preview, tuple(translation))
        self.bone = name
        try:
            yield
        finally:
            self.bone = None


def frame(m, name, material, x0, y, z0, x1, z1, width, height):
    m.box(name+"/north", material, x0, y, z0, x1, y+height, z0+width)
    m.box(name+"/south", material, x0, y, z1-width, x1, y+height, z1)
    m.box(name+"/west", material, x0, y, z0+width, x0+width, y+height, z1-width)
    m.box(name+"/east", material, x1-width, y, z0+width, x1, y+height, z1-width)


def panel(m, name, x0, x1, y0, y1, z, finish="walnut", trim="brass", *, back=False):
    sign = 1 if back else -1
    def layer(part, mat, left, right, bottom, top, depth):
        face = z+sign*depth
        m.box(f"{name}/{part}", mat, left, bottom, min(z, face), right, top, max(z, face))
    layer("inset", "ebony", x0, x1, y0, y1, .75)
    layer("lining", trim, x0+.75, x1-.75, y0+.75, y1-.75, 1.25)
    layer("raised panel", finish, x0+1.5, x1-1.5, y0+1.5, y1-1.5, 1.75)
    layer("triple flutes", "amberwood" if finish == "walnut" else "brass_dark",
          (x0+x1)/2-.5, (x0+x1)/2+.5, y0+2, y1-2, 2.1)


def pedestal(m, name, x, z, h, foot=5, top=4, metal="brass"):
    for label, y0, y1, radius, mat in (
        ("shoe", 0, 1, foot+.5, "ebony"), ("plinth", 1, 2, foot, metal),
        ("chamfer", 2, 3.5, foot-.65, "walnut"), ("stem", 3.5, h-3, top-1, "walnut"),
        ("collar", h-3, h-2, top+.25, "brass_dark"), ("capital", h-2, h, top+.8, "ebony"),
    ):
        m.box(f"{name}/{label}", mat, x-radius, y0, z-radius, x+radius, y1, z+radius, solid=True)
    for i in (-1, 0, 1):
        m.box(name+"/reed", metal, x+i*1.05-.21, 4, z-top+0.78,
              x+i*1.05+.21, h-3.5, z-top+1.025)


def profile(m, name, outline, y0, y1, material, *, solid=False):
    """The outline is a list of (z, inset) stair-steps, in front-to-back order."""
    left, right, steps = outline
    for (z0, inset), (z1, _) in zip(steps, steps[1:]):
        m.box(name, material, left+inset, y0, z0, right-inset, y1, z1, solid=solid)


def scaled_outline(w, d, margin, cuts):
    return margin, w-margin, [(d*z, w*inset) for z, inset in cuts]


OVAL = ((.06,.15),(.10,.10),(.16,.06),(.24,.03125),(.34,0),(.66,.03125),(.76,.06),
        (.84,.10),(.90,.15),(.94,0))
SEMICIRCLE = ((.05,.15),(.10,.10),(.17,.06),(.25,.025),(.4,0),(.92,0))
SHIP = ((.05,.2),(.10,.13),(.17,.06),(.30,0),(.77,.02),(.87,.06),(.94,0))


def desk(m, finish, cuts, *, width=None, depth=None, y=18, stations=(), trim="brass"):
    w, d = width or m.dims[0]*16, depth or m.dims[1]*16
    outline = scaled_outline(w, d, 1.4, cuts)
    for x, z in stations:
        pedestal(m, "Joinery/pier", x, z, y-4.4, 4.5, 3.6, trim)
    profile(m, "Joinery/stepped apron", scaled_outline(w, d, 2.5, cuts),
            y-4.7, y-2.8, "ebony", solid=True)
    profile(m, "Joinery/walnut rail", outline, y-2.8, y-1.15, "walnut", solid=True)
    profile(m, "Joinery/inlaid rim", outline, y-1.15, y-.5, trim)
    profile(m, "Joinery/cushion edge", scaled_outline(w, d, 2.1, cuts), y-.5, y+.55, "ebony")
    inner = scaled_outline(w, d, 3.35, cuts)
    left, right, steps = inner
    profile(m, "Playfield/baize", (left, right, steps), y+.55, y+1, finish, solid=True)
    if cuts == SEMICIRCLE:
        m.box("Joinery/dealer backing","ebony",w*.20,y-9.3,d*.92-3.4,w*.88,y-3.8,d*.92-2.4,solid=True)
        for x in (w*.24, w*.46, w*.68):
            panel(m, "Joinery/dealer apron", x, x+w*.16, y-9, y-4, d*.92-2.4, trim=trim, back=True)


def tray(m, name, x0, x1, z0, z1, y, *, mat="ebony", trim="brass", inlay="walnut"):
    m.box(name+"/well", mat, x0, y, z0, x1, y+.6, z1)
    frame(m, name+"/inlay", trim, x0, y+.6, z0, x1, z1, .7, .55)
    if x1-x0 > 10 and z1-z0 > 3:
        m.box(name+"/inset", inlay, x0+1, y+.6, z0+1, x1-1, y+.85, z1-1)


def fan(m, name, cx, y, z, width, rise, finish="brass"):
    for i in range(-4, 5):
        offset = width*i/9
        narrow = width/24
        reach = rise*(1-abs(i)*.12)
        m.box(name+"/ray", finish, cx+offset-narrow, y, z,
              cx+offset+narrow, y+reach, z+.6)
    m.box(name+"/crown", "gold", cx-width/2, y-.8, z-.25, cx+width/2, y, z+.85)


def raster_disc(m, name, cx, cy, cz, outer, inner, height, mat, *, axis="y", step=1,
                sectors=None, solid=False, coverage=None):
    """Voxel bands and pockets with real relief. Merge adjacent runs of identical width."""
    bounds = range(floor(-outer/step), ceil(outer/step))
    rectangles = []
    active = {}
    for v in (*bounds, bounds.stop):
        runs = []
        for u in bounds if v < bounds.stop else ():
            x, r = (u+.5)*step, (v+.5)*step
            distance = x*x+r*r
            if distance > outer**2 or distance < inner**2 or (coverage and not coverage(x, r)):
                continue
            material = mat
            if sectors:
                angle = (atan2(x, -r)+pi/len(sectors)) % (2*pi)
                material = sectors[floor(angle/(2*pi)*len(sectors))]
            if runs and runs[-1][1] == u and runs[-1][2] == material:
                runs[-1] = (runs[-1][0], u+1, material)
            else:
                runs.append((u, u+1, material))
        continuations = {run: active.pop(run, v) for run in runs}
        rectangles.extend((run, start, v) for run,start in active.items())
        active = continuations
    for (start, end, material), first, last in rectangles:
        if axis == "y":
            m.box(name, material, cx+start*step, cy, cz+first*step,
                  cx+end*step, cy+height, cz+last*step, solid=solid)
        else:
            m.box(name, material, cx+start*step, cy+first*step, cz,
                  cx+end*step, cy+last*step, cz+height, solid=solid)


def lantern(m, name, x, y, z, width, height, finish="amber"):
    r = width/2
    for h0, h1, half, mat in (
        (0, 1, r*.6, "brass_dark"), (1, 2, r*.85, "brass"), (2, height-2, r, finish),
        (height-2, height-1, r*.85, "brass"), (height-1, height, r*.6, "ebony"),
    ):
        m.box(name, mat, x-half, y+h0, z-half, x+half, y+h1, z+half, solid=True)
    for dx in (-r, r-.6):
        for dz in (-r, r-.6):
            m.box(name+"/glazing bars", "brass_dark", x+dx, y+2, z+dz,
                  x+dx+.6, y+height-2, z+dz+.6)


def stud_line(m, name, x, y, z, count, spacing, *, finish="brass", r=.35):
    for i in range(count):
        a = x+i*spacing
        m.box(name, finish, a-r, y, z-r, a+r, y+.55, z+r)


def terraces(m, name, x, z, sections):
    """A stack of rectangular stone or joinery profiles, specified from the ground up."""
    for y0,y1,half_x,half_z,material in sections:
        m.box(name,material,x-half_x,y0,z-half_z,x+half_x,y1,z+half_z,solid=True)


def radial_points(x, z, radius, count):
    for i in range(count):
        a = 2*pi*i/count
        yield x+radius*sin(a), z-radius*cos(a)
