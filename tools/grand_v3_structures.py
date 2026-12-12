"""Compose the furnished Royale structures and export offline 1.21.1 templates."""

from argparse import ArgumentParser
from collections import Counter, deque
from hashlib import sha256
from itertools import product
from pathlib import Path
from shutil import copyfile
from tempfile import TemporaryDirectory

from generate_grand_v3 import ART, NS, ROOT, json_file
from grand_v3_nbt import BYTE, COMPOUND, INT, LIST, STRING, template, unpack_file

from grand_v4_architecture import palace as palace_overhaul, station as station_overhaul
from grand_v43_redesign import (
    audit_redesign,
    build_grand_royale_palace,
    build_salon_royale,
    render_topdown_blueprint,
)

HERE=ART / "structures"
ACTIVE=ROOT / "src/main/resources/data" / NS
DATA_VERSION=3955
SEGMENT=32
VENUE_TEMPLATES="grand_v3/venue_v2"
DIRECTIONS={"north":(0,-1),"east":(1,0),"south":(0,1),"west":(-1,0)}
QUARTZ="smooth_quartz"
DARK="polished_blackstone"
BASE="polished_deepslate"
BRASS="waxed_oxidized_cut_copper"
LIGHT="pearlescent_froglight"
VELVET="red_terracotta"
LAKE="cyan_terracotta"
JADE="green_terracotta"
WALNUT="spruce_planks"


def mc(block):
    return "minecraft:"+block


def state(name, **props):
    return name+"["+",".join(f"{key}={v}" for key,v in sorted(props.items()))+"]"


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


class Building:
    def __init__(self,name,size,manifests):
        self.name=name
        self.size=size  # X, Y, Z
        self.manifests=manifests
        self.blocks={}
        self.owners={}
        self.placements=[]
        self.entry=None
        self.passages=[]
        self.waypoints={}
        self.stairs=set()
        self.merchants=[]
        self.merchant_volume=set()
        self.exhibits=[]
        self.block_entities={}

    def set(self,x,y,z,block):
        pos=(x,y,z)
        assert all(0<=a<b for a,b in zip(pos,self.size)),(self.name,pos,block)
        assert pos not in self.owners,(self.name,pos,self.owners.get(pos),block)
        if block is None:
            self.blocks.pop(pos,None)
        else:
            self.blocks[pos]=block if ":" in block else mc(block)

    def fill(self,x0,y0,z0,x1,y1,z1,block):
        for x,y,z in product(range(x0,x1+1),range(y0,y1+1),range(z0,z1+1)):
            self.set(x,y,z,block)

    def ground(self, x0,z0,x1,z1,y=0,field="smooth_stone",border=BASE):
        for x,z in product(range(x0,x1+1),range(z0,z1+1)):
            edge=min(x-x0,x1-x,z-z0,z1-z)
            material=border if edge in (0,2) else field
            if edge==1 and ((x+z)%4 in (0,1)):
                material=BRASS
            self.set(x,y,z,material)

    def mosaic(self,cx,cz,r,y,finish):
        for x,z in product(range(cx-r,cx+r+1),range(cz-r,cz+r+1)):
            dist=abs(x-cx)+abs(z-cz)
            if dist<=r:
                self.set(x,y,z,BRASS if dist in (r,r-3) else
                         DARK if dist in (r-1,r-4) else finish if dist>2 else QUARTZ)

    def pier(self,x,z,bottom,top):
        for y in range(bottom,top+1):
            radius=1 if y in (bottom,bottom+1,top-1,top) else 0
            mat=BASE if y==bottom else BRASS if y in (bottom+1,top-1) else QUARTZ
            self.fill(x-radius,y,z-radius,x+radius,y,z+radius,mat)
        self.set(x,top-2,z-1,LIGHT)

    def wall_x(self,z,x0,x1,y0,y1,wall,windows=True):
        for x,y in product(range(x0,x1+1),range(y0,y1+1)):
            rim=y in (y0,y1) or (y-y0)%7==0
            glass=windows and (x-x0)%7 in (2,3,4) and (y-y0)%7 in (2,3,4,5)
            mat=(BRASS if rim else "cyan_stained_glass" if glass and (y-y0)%7==5 else
                 "light_blue_stained_glass" if glass else wall)
            self.set(x,y,z,mat)

    def wall_z(self,x,z0,z1,y0,y1,wall):
        for z,y in product(range(z0,z1+1),range(y0,y1+1)):
            i,k=z-z0,y-y0
            mat=BRASS if k%7==0 else "light_blue_stained_glass" if i%8 in (3,4,5) and k%7 in (2,3,4,5) else wall
            self.set(x,y,z,mat)

    def arch(self,cx,z,w,y0,rise):
        self.fill(cx-w,y0,z,cx+w,y0+rise,z,None)
        for x in (cx-w-1,cx+w+1):
            self.fill(x,y0,z-1,x,y0+rise,z+1,DARK)
            self.set(x,y0+2,z-2,LIGHT)
        for tier in range(3):
            self.fill(cx-w-1+tier,y0+rise+1+tier,z-1,cx+w+1-tier,y0+rise+1+tier,z+1,
                      (QUARTZ,BRASS,VELVET)[tier])

    def portico(self,cx,z,y,w):
        for dx in (-w,-w+3,w-3,w):
            self.pier(cx+dx,z,y,y+6)
        self.fill(cx-w-2,y+7,z-2,cx+w+2,y+7,z+2,BASE)
        self.fill(cx-w-1,y+8,z-2,cx+w+1,y+8,z+2,BRASS)
        self.fill(cx-w,y+9,z-1,cx+w,y+9,z+1,QUARTZ)
        self.fill(cx-w+3,y+10,z,cx+w-3,y+10,z,VELVET)
        for i in range(-3,4):
            self.set(cx+i*2,y+7,z-3,LIGHT)

    def doorway_z(self,x,cz,w=2):
        self.fill(x,1,cz-w,x,5,cz+w,None)
        for z in (cz-w-1,cz+w+1):
            self.set(x,2,z,LIGHT)
        self.fill(x,5,cz-w-1,x,5,cz+w+1,BRASS)

    def light_strip(self,x0,x1,z,y):
        for x in range(x0,x1+1):
            self.set(x,y,z,LIGHT if (x-x0)%3==0 else DARK)

    def staircase(self,x0,x1,start_z,count):
        for step in range(count):
            z=start_z+step
            y=1+step
            self.fill(x0,y,z,x1,y,z,state(mc("dark_oak_stairs"),facing="south",half="bottom",
                                         shape="straight",waterlogged="false"))
            if y>1:
                self.fill(x0,y-1,z,x1,y-1,z,WALNUT)
            for x in range(x0,x1+1):
                self.stairs.add((x,y,z))
            for x in (x0-1,x1+1):
                self.set(x,y,z,DARK)
                self.set(x,y+1,z,BRASS)

    def place(self,key,label,x,y,z,facing="north", *, with_seats=False):
        m=self.manifests[key]
        turn=m["rotation"][facing]
        minimum=tuple(min(values) for values in zip(*turn["offsets"].values()))
        anchor=tuple(coordinate-offset for coordinate,offset in zip((x,y,z),minimum))
        cells={}
        for part,offset in turn["offsets"].items():
            coord=tuple(a+b for a,b in zip(anchor,offset))
            if coord in self.blocks:
                raise ValueError(f"{self.name} {label} overlaps {self.blocks[coord]} at {coord}")
            cells[part]=coord
        for part,coord in cells.items():
            self.set(*coord,state(m["block_id"],facing=facing,part=part))
            self.owners[coord]=label
        entry={"id":key,"label":label,"root":anchor,"facing":facing,"parts":cells,"seats":[]}
        upper=max(pos[1] for pos in cells.values())
        entry["bounding_box"]=[(min(pos[0] for pos in cells.values()),y,min(pos[2] for pos in cells.values())),
                               (max(pos[0] for pos in cells.values()),upper,max(pos[2] for pos in cells.values()))]
        self.placements.append(entry)
        if with_seats:
            for i,seat in enumerate(turn["seats"]):
                sx,sy,sz=(a+b for a,b in zip(anchor,seat["offset"]))
                approach=(sx-DIRECTIONS[seat["facing"]][0],sy,sz-DIRECTIONS[seat["facing"]][1])
                perch=f"{label}/seat-{i+1}"
                self.place("royale_table_perch",perch,sx,sy,sz,seat["facing"])
                entry["seats"].append({"seat_index":i,"position":(sx,sy,sz),"perch":perch,
                                       "approach":approach})
        return entry

    def merchant(self, role, x, z, facing, zone):
        self.merchants.append({"role": role, "position": (x, 1, z), "facing": facing, "zone": zone})

    def pokemon_exhibit(self, species, x, z, facing):
        pedestal = (x, 1, z)
        case = (x, 2, z)
        assert pedestal not in self.blocks and case not in self.blocks, (self.name, species, case)
        self.set(*pedestal, "polished_deepslate")
        self.set(*case, state("cobblemon:display_case", facing=facing))
        self.owners[pedestal] = self.owners[case] = f"exhibit/{species}"
        self.exhibits.append({"species": species, "position": case, "facing": facing})
        self.block_entities[case] = {
            "id": (STRING, "cobblemon:display_case"),
            "Items": (LIST, (COMPOUND, [{
                "Slot": (BYTE, 0),
                "id": (STRING, "cobblemon:pokemon_model"),
                "count": (INT, 1),
                "components": (COMPOUND, {
                    "cobblemon:pokemon_item": (COMPOUND, {
                        "species": (STRING, f"cobblemon:{species}"),
                        "aspects": (LIST, (STRING, [])),
                    }),
                }),
            }])),
        }

    def attach_chandeliers(self):
        for placement in self.placements:
            if placement["id"] not in ("royale_chandelier", "royale_grand_chandelier"):
                continue
            x,y,z=placement["root"]
            for above in range(y+1,self.size[1]):
                if (x,above,z) in self.blocks:
                    break
                self.set(x,above,z,state(mc("chain"),axis="y",waterlogged="false"))
            else:
                raise ValueError(f"{self.name}: no ceiling at {placement['label']}")

    def path(self,x0,z0,x1,z1,y):
        self.passages.append((x0,z0,x1,z1,y))

    def carpet_inlay(self, x0, z0, x1, z1, y, field):
        """Flush stone and terracotta inlay. Leaves the full route above it clear."""
        for x,z in product(range(x0,x1+1),range(z0,z1+1)):
            edge=min(x-x0,x1-x,z-z0,z1-z)
            light=(x,z) in ((x0,z0),(x0,z1),(x1,z0),(x1,z1))
            self.set(x,y,z,LIGHT if light else BRASS if edge==0 else field)

    def skylight(self, x0, z0, x1, z1, sill, cap):
        self.fill(x0,sill,z0,x1,cap-1,z1,None)
        self.fill(x0-1,cap,z0-1,x1+1,cap,z1+1,BRASS)
        for x,z in product(range(x0,x1+1),range(z0,z1+1)):
            self.set(x,cap,z,BRASS if (z-z0)%4==1 else "cyan_stained_glass")


def league_front(b, center, frontage, top, span, door):
    """Stepped ceramic portico, seated window trim, and an original compass rose."""
    left = center - span // 2
    right = center + span // 2
    belt = top - 6
    b.fill(left, belt, frontage - 1, right, belt + 1, frontage,
           "red_concrete")
    b.fill(left + 1, belt + 2, frontage - 1, right - 1, belt + 2, frontage,
           QUARTZ)
    for x in range(left + 3, right - 4, 8):
        if x <= center + door + 2 and x + 4 >= center - door - 2:
            continue
        b.fill(x, 6, frontage, x + 4, belt - 1, frontage, "cyan_stained_glass")
        b.fill(x, 5, frontage - 1, x + 4, 5, frontage, QUARTZ)
        b.fill(x, belt - 1, frontage - 1, x + 4, belt - 1, frontage, QUARTZ)
    canopy = belt - 3
    for trim, y, depth, material in (
        (door + 4, canopy, 4, "polished_deepslate"),
        (door + 3, canopy + 1, 5, QUARTZ),
        (door + 2, canopy + 2, 4, "red_concrete"),
        (door, canopy + 3, 3, QUARTZ),
    ):
        b.fill(center-trim, y, frontage-depth, center+trim, y, frontage, material)
    for dx in (-door-1, 0, door+1):
        b.set(center+dx, canopy, frontage-4, LIGHT)
    if span > 60:
        palace_roof_and_gate(b, center, frontage)
        return
    for dy in range(-4, 5):
        half = 4 - abs(dy)
        for dx in range(-half, half+1):
            colour = "red_concrete" if abs(dx)+abs(dy) == 4 else QUARTZ
            if (dx, dy) == (0, 0):
                colour = "cyan_concrete"
            b.set(center+dx, top-4+dy, frontage-2, colour)
    station_roof(b)


def palace_roof_and_gate(b, center, frontage):
    """Layered league gate and two long research galleries with roof glazing."""
    for trim, bottom, top, reach, material in (
        (14, 10, 17, 4, QUARTZ), (12, 17, 20, 4, "red_concrete"),
        (10, 20, 23, 3, QUARTZ), (7, 23, 25, 2, "red_concrete"),
        (4, 25, 27, 1, QUARTZ),
    ):
        z0 = frontage - reach
        b.fill(center-trim, bottom, z0, center+trim, top, frontage, material)
        if bottom < 20:
            b.fill(center-trim+2, bottom+1, z0-1, center+trim-2, top-1, z0-1, "cyan_stained_glass")

    for x in (center-13, center+13):
        b.fill(x-1, 1, frontage-5, x+1, 16, frontage-3, QUARTZ)
        b.fill(x-2, 1, frontage-6, x+2, 2, frontage-3, BASE)
        b.fill(x-1, 9, frontage-6, x+1, 10, frontage-5, "red_concrete")
        b.set(x, 13, frontage-6, LIGHT)
    # Four-point league compass on the deep face of the gate.
    for dx, dy in product(range(-6, 7), range(-5, 6)):
        if abs(dx)+abs(dy) > 6:
            continue
        material = "red_concrete" if abs(dx)+abs(dy) == 6 else QUARTZ
        if (abs(dx) <= 1 or abs(dy) <= 1) and abs(dx)+abs(dy) < 5:
            material = "cyan_concrete"
        if dx == dy == 0:
            material = LIGHT
        b.set(center+dx, 20+dy, frontage-5, material)

    for x0, x1 in ((8, 28), (67, 87)):
        for z0, z1 in ((20, 35), (41, 56), (62, 78)):
            # A tall modern glazed bay on each long side, between the usual floor levels.
            side = 3 if x0 < center else 92
            b.fill(side, 11, z0, side, 17, z1, "light_blue_stained_glass")
            b.fill(side, 10, z0-1, side, 10, z1+1, QUARTZ)
            b.fill(side, 18, z0-1, side, 18, z1+1, QUARTZ)
            for z in range(z0+3, z1, 4):
                b.fill(side, 11, z, side, 17, z, QUARTZ)
        b.fill(x0+1, 19, 32, x1-1, 21, 65, None)
        for x in (x0, x1):
            b.fill(x, 19, 31, x, 22, 66, QUARTZ)
        for inset, y, finish in ((0, 22, QUARTZ), (2, 23, "cyan_stained_glass"), (4, 24, QUARTZ)):
            b.fill(x0+inset, y, 30+inset//2, x1-inset, y, 67-inset//2, finish)
        for z in range(34, 65, 5):
            b.fill(x0+2, 23, z, x1-2, 23, z, "red_concrete")


def station_roof(b):
    """Twin raised ceramic awnings and one long translucent station canopy."""
    for x0, x1 in ((6, 17), (30, 41)):
        b.fill(x0, 20, 11, x1, 20, 48, QUARTZ)
        b.fill(x0+1, 21, 12, x1-1, 21, 47, "red_concrete")
        b.fill(x0+2, 22, 13, x1-2, 22, 46, "red_concrete")
    b.fill(21, 19, 17, 27, 21, 42, None)
    b.fill(20, 22, 16, 28, 22, 43, QUARTZ)
    for z in range(17, 43):
        if z % 5:
            b.fill(21, 22, z, 27, 22, z, "cyan_stained_glass")


def regional_flooring(b):
    """Regional stone fields and parallel route stripes within the original circulation."""
    w, _, d = b.size
    wide = w > 48
    upper = 9 if wide else 8
    preserve = {mc(QUARTZ), mc(BASE), mc(DARK), mc(BRASS), mc(LIGHT)}
    for (x, y, z), block in list(b.blocks.items()):
        if (x, y, z) in b.owners or block in preserve or y not in (0, upper):
            continue
        if block not in {mc(WALNUT), mc("light_gray_terracotta"), mc("smooth_stone"),
                         mc(VELVET), mc(LAKE), mc(JADE)}:
            continue
        if not (4 <= x < w-4 and 9 <= z < d-4):
            continue
        if abs(x-w//2) <= 3:
            colour = "calcite" if abs(x-w//2) == 3 else "smooth_stone"
        elif y == upper:
            colour = "purple_terracotta" if x < w//2 else "light_gray_terracotta"
        elif z < (26 if wide else 18):
            colour = "light_gray_terracotta"
        elif x < w//2:
            colour = "gray_terracotta" if z < d*2//3 else "green_terracotta"
        else:
            colour = "cyan_terracotta" if z < d*2//3 else "brown_terracotta"
        if (x % 8 in (0, 1) and z % 8 == 0) or (x % 8 == 0 and z % 8 == 1):
            colour = "calcite"
        b.set(x, y, z, colour)


def furnish_groups(b, placements):
    for key,label,x,y,z,facing in placements:
        b.place(key,label,x,y,z,facing)


def palace(manifests):
    b=Building("grand_royale_palace",(96,28,96),manifests)
    b.entry=(48,1,0)
    b.ground(2,0,93,94)
    b.ground(3,10,92,91,field="light_gray_terracotta")
    b.ground(5,14,31,61,field=WALNUT)
    b.ground(65,14,90,61,field="cyan_terracotta")
    b.ground(6,69,89,88,field=WALNUT)
    b.ground(34,14,62,62,field="smooth_stone")
    for cx,cz,r,mat in ((48,17,10,VELVET),(19,37,10,JADE),(77,39,10,LAKE),(48,70,9,VELVET)):
        b.mosaic(cx,cz,r,0,mat)

    for x in (3,92): b.wall_z(x,9,91,1,19,QUARTZ)
    b.wall_x(9,3,92,1,19,QUARTZ)
    b.wall_x(91,3,92,1,19,QUARTZ)
    b.arch(48,9,4,1,6)
    b.portico(48,6,1,8)
    b.fill(40,1,0,56,1,2,None)
    for x in (17,78):
        b.ground(x-7,1,x+7,7,field="moss_block")
        for z in (2,6):
            b.fill(x-6,1,z,x+6,1,z,state("azalea_leaves", persistent="true"))
        b.fill(x-2,1,2,x+2,1,6,QUARTZ)
        b.fill(x-1,1,3,x+1,1,5,state(mc("water"),level=0))
        b.set(x,1,4,BRASS)
        b.set(x,2,4,LIGHT)
    for x in (5,13,22,31,65,74,83,90):
        b.pier(x,10,1,17)

    for x in (33,63):
        b.fill(x,1,14,x,8,65,DARK)
        for z in range(17,66,6):
            b.fill(x,2,z,x,7,z,QUARTZ)
            b.set(x,3,z,LIGHT)
        for z in (22,37,55,62):
            b.doorway_z(x,z)
    b.fill(5,1,66,90,7,66,QUARTZ)
    for cx in (17,38,48,58,78):
        b.arch(cx,66,2,1,3)

    # Elevated card gallery, bridges and visible balconies around the open center.
    b.ground(4,10,33,65,y=9,field=WALNUT)
    b.ground(63,10,91,65,y=9,field=WALNUT)
    b.ground(4,57,91,90,y=9,field=WALNUT)
    b.ground(34,35,38,56,y=9)
    b.ground(58,35,62,56,y=9)
    b.staircase(44,52,48,9)
    for x in (38,58):
        b.fill(x,10,35,x,10,55,"polished_blackstone_wall")
    for x0,x1 in ((34,42),(54,62)):
        b.fill(x0,10,57,x1,10,57,"polished_blackstone_wall")
    for z in (12,24,35,47,60,71,84):
        b.light_strip(6,29,z,8)
        b.light_strip(66,89,z,8)
    for x0,x1 in ((4,32),(64,91)):
        b.fill(x0,20,9,x1,20,91,BASE)
        b.fill(x0+1,21,12,x1-1,21,88,"deepslate_tiles")
        for z in range(14,89,6):
            b.fill(x0,20,z,x1,20,z,DARK)
    for inset,y in ((0,20),(2,21),(5,22),(8,23),(11,24)):
        b.fill(31+inset,y,9+inset,65-inset,y,91-inset,"deepslate_tiles" if inset%2==0 else DARK)
    b.fill(45,25,31,51,25,65,BRASS)
    b.fill(46,26,34,50,26,62,"light_blue_stained_glass")
    b.fill(47,27,42,49,27,55,BRASS)
    for x in (37,59):
        for z in (25,42,56,69,84):
            b.light_strip(x-2,x+2,z,19)
    # The central crest spans two reading rooms with roof glazing around the solid suspension spine.
    for x0,x1 in ((39,44),(52,57)):
        b.skylight(x0,26,x1,65,20,24)
    for x0,x1 in ((8,30),(66,88)):
        for y,inset,finish in ((21,0,BASE),(22,1,QUARTZ),(23,3,BRASS),(24,5,DARK)):
            b.fill(x0+inset,y,10,x1-inset,y,15-inset//2,finish)
        for x in (x0+4,x1-4):
            b.fill(x-1,4,8,x+1,18,8,QUARTZ)
            b.fill(x,6,7,x,16,7,BRASS)
            b.set(x,7,6,LIGHT)
    league_front(b, 48, 9, 19, 87, 6)
    b.carpet_inlay(46,26,50,45,0,VELVET)
    for x0,z0,x1,z1,finish in ((29,21,36,23,JADE),(61,36,67,38,LAKE),
                                (46,67,50,75,VELVET)):
        b.carpet_inlay(x0,z0,x1,z1,0,finish)
    b.carpet_inlay(42,60,54,62,9,"smooth_stone")

    games=[
        ("slots","classic/slots-west-1",8,1,18,"north"),("slots","classic/slots-west-2",13,1,18,"north"),
        ("slots","classic/slots-west-3",18,1,18,"north"),("blackjack","classic/emerald",24,1,26,"north"),
        ("european_roulette","classic/continental",8,1,31,"north"),
        ("american_roulette","classic/liberty",21,1,39,"north"),
        ("poker","classic/holdem",8,1,49,"north"),("boule","classic/crowns",22,1,54,"north"),
        ("coin_flip","mechanisms/mint",68,1,18,"north"),
        ("chuck_a_luck","mechanisms/cage",82,1,19,"north"),
        ("fan_tan","mechanisms/jade",68,1,31,"north"),("mines","mechanisms/vault",81,1,36,"north"),
        ("limbo","mechanisms/astral",69,1,47,"north"),("crash","mechanisms/launch",81,1,54,"north"),
        ("hilo","cards/duel",11,1,75,"north"),("red_dog","cards/hound",24,1,75,"north"),
        ("stud","cards/court",38,1,76,"north"),("andar_bahar","cards/wings",55,1,76,"north"),
        ("omaha","cards/imperial",72,1,75,"north"),
    ]
    for key,label,x,y,z,facing in games:
        b.place(key,label,x,y,z,facing,with_seats=True)

    furnish_groups(b,[
        ("royale_reception","lobby/west reception",38,1,22,"south"),
        ("royale_reception","lobby/east reception",55,1,22,"south"),
        ("royale_sign_royale","lobby/royale",47,1,10,"north"),
        ("royale_sign_classic","lobby/classics",34,1,29,"east"),
        ("royale_sign_mechanisms","lobby/mechanisms",60,1,29,"west"),
        ("royale_sign_cards","atrium/cards",55,1,62,"north"),
        ("royale_automaton_grand","lobby/west door attendant",38,1,12,"north"),
        ("royale_automaton_grand","lobby/east door attendant",56,1,12,"north"),
        ("royale_settee","lobby/west waiting",36,1,34,"east"),
        ("royale_settee","lobby/east waiting",58,1,34,"west"),
        ("royale_vitrine","lobby/west cabinet",39,1,41,"north"),
        ("royale_vitrine","lobby/east cabinet",55,1,41,"north"),
        ("royale_floor_lamp","lobby/west lamp",42,1,32,"north"),
        ("royale_floor_lamp","lobby/east lamp",54,1,32,"north"),
        ("royale_column","atrium/west near column",38,1,26,"north"),
        ("royale_column","atrium/east near column",55,1,26,"north"),
        ("royale_column","atrium/west far column",39,1,54,"north"),
        ("royale_column","atrium/east far column",56,1,54,"north"),
        ("royale_chandelier","atrium/entrance crown",47,16,19,"north"),
        ("royale_chandelier","atrium/central crown",47,17,36,"north"),
        ("royale_chandelier","atrium/stair crown",47,17,51,"north"),
        ("royale_carpet","lobby/west runner",40,1,16,"north"),
        ("royale_carpet","lobby/east runner",53,1,16,"north"),
        ("royale_carpet","classic/continental rug",16,1,31,"north"),
        ("royale_carpet","mechanisms/jade rug",75,1,31,"north"),
        ("royale_carpet","cards/central rug",46,1,77,"north"),
        ("royale_vitrine","classic/collection west",5,1,56,"east"),
        ("royale_vitrine","mechanisms/collection east",86,1,27,"west"),
        ("royale_screen","classic/holdem divider",16,1,47,"north"),
        ("royale_screen","mechanisms/launch divider",76,1,50,"south"),
        ("royale_chandelier","classic/lower chandelier",17,6,25,"north"),
        ("royale_chandelier","mechanisms/lower chandelier",76,6,25,"north"),
        ("royale_chandelier","cards/lower chandelier west",19,6,80,"north"),
        ("royale_chandelier","cards/lower chandelier east",64,6,80,"north"),
    ])
    for side,x1,x2 in (("west",9,26),("east",68,84)):
        for i,z in enumerate((19,35,50,69,82)):
            furnish_groups(b,[
                ("royale_settee",f"gallery/{side} conversation {i+1}",x1,10,z,"east"),
                ("royale_floor_lamp",f"gallery/{side} lobby light {i+1}",x1+4,10,z,"north"),
                ("royale_vitrine",f"gallery/{side} exhibit {i+1}",x2,10,z,"west"),
                ("royale_carpet",f"gallery/{side} runner {i+1}",(x1+x2)//2,10,z,"north"),
                ("royale_chandelier",f"gallery/{side} crown {i+1}",(x1+x2)//2,17,z,"north"),
            ])
    for x in (16,35,58,79):
        b.place("royale_floor_lamp",f"cards/wall light {x}",x,1,86,"north")
    for x in (8,24,56,76):
        b.place("royale_screen",f"cards/parlor divider {x}",x,1,87,"north")
    b.place("royale_reception","gallery/private service",46,10,84,"north")
    b.place("royale_carpet","gallery/private marquetry",47,10,77,"north")
    b.place("royale_settee","gallery/private settee",53,10,82,"west")
    b.place("royale_chandelier","gallery/private crown",47,17,79,"north")
    b.place("royale_sign_cards","gallery/private card foyer",52,10,72,"north")

    b.path(45,11,51,45,1)
    b.path(29,20,36,24,1)
    b.path(61,35,66,39,1)
    b.path(46,67,50,77,1)
    b.path(42,59,53,63,10)
    b.path(8,59,86,61,10)
    b.waypoints.update({"atrium":(48,1,39),"classics":(18,1,33),"mechanisms":(76,1,39),
                        "cards":(47,1,74),"gallery":(48,10,64),"private":(48,10,75)})
    b.attach_chandeliers()
    regional_flooring(b)
    original_routes = audit_routes(b, coordinates=True)
    palace_overhaul(b)
    assert original_routes == audit_routes(b, coordinates=True), (b.name, "walkable coordinates changed")
    return b


def medium(manifests):
    b=Building("salon_royale",(48,23,56),manifests)
    b.entry=(24,1,0)
    b.ground(1,0,46,54)
    b.ground(3,6,44,52,field=WALNUT)
    b.ground(19,5,28,48,field="light_gray_terracotta")
    for cx,cz,r,color in ((24,12,7,VELVET),(12,33,7,JADE),(36,36,7,LAKE)):
        b.mosaic(cx,cz,r,0,color)
    b.wall_x(8,2,45,1,20,VELVET)
    b.wall_x(53,2,45,1,19,QUARTZ)
    b.wall_z(2,8,53,1,20,QUARTZ)
    b.wall_z(45,8,53,1,20,QUARTZ)
    b.fill(20,1,6,28,6,10,None)
    b.arch(24,7,3,1,5)
    b.portico(24,3,1,6)
    for x in (5,14,33,42):
        b.pier(x,10,1,9)

    b.ground(4,10,17,52,y=8,field=WALNUT)
    b.ground(30,10,43,52,y=8,field=WALNUT)
    b.ground(18,44,29,52,y=8,field=WALNUT)
    b.staircase(21,27,36,8)
    for x in (17,30):
        b.fill(x,9,15,x,9,43,"polished_blackstone_wall")
    for z in (13,20,28,36,44,50):
        b.light_strip(4,16,z,7)
        b.light_strip(31,43,z,7)
    for inset,y in ((0,19),(1,20),(3,21),(5,22)):
        b.fill(2+inset,y,8+inset,45-inset,y,53-inset,DARK if inset%2==0 else "deepslate_tiles")
    b.light_strip(18,29,26,18)
    b.light_strip(18,29,40,18)
    b.skylight(21,29,26,34,19,22)
    for x0,x1 in ((4,17),(30,43)):
        b.fill(x0,21,8,x1,21,10,BRASS)
        b.fill(x0+1,22,9,x1-1,22,11,QUARTZ)
    for x in (6,41):
        b.fill(x,1,5,x,11,5,QUARTZ)
        b.fill(x-1,11,4,x+1,11,5,BRASS)
        b.set(x,10,4,LIGHT)
        b.fill(x-2,0,1,x+2,0,4,"moss_block")
        b.fill(x-1,1,2,x+1,1,3,state("azalea_leaves", persistent="true"))
    league_front(b, 24, 8, 20, 43, 5)
    b.carpet_inlay(22,18,25,33,0,VELVET)
    b.carpet_inlay(17,27,20,29,0,JADE)
    b.carpet_inlay(27,27,31,29,0,LAKE)
    b.carpet_inlay(19,46,27,47,8,"smooth_stone")

    for key,label,x,y,z,facing in (
        ("slots","floor/slots-1",7,1,20,"north"),("slots","floor/slots-2",13,1,20,"north"),
        ("blackjack","floor/blackjack",7,1,31,"north"),
        ("european_roulette","floor/continental",6,1,42,"north"),
        ("coin_flip","floor/mint",33,1,20,"north"),
        ("hilo","floor/duel",33,1,31,"north"),("mines","floor/vault",34,1,43,"north"),
        ("red_dog","gallery/hound",7,9,33,"north"),
        ("andar_bahar","gallery/wings",34,9,34,"north"),
    ):
        b.place(key,label,x,y,z,facing,with_seats=True)
    furnish_groups(b,[
        ("royale_reception","lobby/reception",11,1,14,"east"),
        ("royale_automaton_grand","lobby/doorman",31,1,12,"north"),
        ("royale_sign_royale","lobby/sign",26,1,10,"north"),
        ("royale_sign_classic","west/sign",16,1,24,"east"),
        ("royale_sign_mechanisms","east/sign",30,1,24,"west"),
        ("royale_sign_cards","gallery/sign",28,9,48,"west"),
        ("royale_carpet","lobby/inlaid carpet",22,1,15,"north"),
        ("royale_carpet","west/emerald runner",11,1,36,"north"),
        ("royale_carpet","east/jade runner",36,1,38,"north"),
        ("royale_carpet","gallery/marquetry",22,9,49,"north"),
        ("royale_chandelier","atrium/entry crown",22,16,16,"north"),
        ("royale_chandelier","atrium/stair crown",22,16,38,"north"),
        ("royale_chandelier","west/crown",7,5,26,"north"),
        ("royale_chandelier","east/crown",37,5,26,"north"),
        ("royale_chandelier","gallery/west crown",9,16,34,"north"),
        ("royale_chandelier","gallery/east crown",36,16,34,"north"),
        ("royale_floor_lamp","west/entrance uplight",6,1,16,"north"),
        ("royale_floor_lamp","east/entrance uplight",40,1,17,"north"),
        ("royale_floor_lamp","west/back uplight",9,1,49,"north"),
        ("royale_floor_lamp","east/back uplight",40,1,49,"north"),
        ("royale_vitrine","west/display",4,1,46,"east"),
        ("royale_vitrine","east/display",42,1,28,"west"),
        ("royale_settee","west/lounge",7,1,24,"north"),
        ("royale_settee","east/lounge",37,1,12,"south"),
        ("royale_screen","west/divider",4,1,35,"north"),
        ("royale_screen","east/divider",39,1,37,"north"),
        ("royale_column","atrium/west column",18,1,19,"north"),
        ("royale_column","atrium/east column",28,1,19,"north"),
        ("royale_settee","gallery/west lounge",7,9,45,"east"),
        ("royale_settee","gallery/east lounge",36,9,45,"west"),
        ("royale_vitrine","gallery/royal cabinet",13,9,40,"north"),
        ("royale_vitrine","gallery/jade cabinet",37,9,40,"north"),
        ("royale_floor_lamp","gallery/west lamp",10,9,46,"north"),
        ("royale_floor_lamp","gallery/east lamp",39,9,46,"north"),
    ])
    b.path(21,17,26,34,1)
    b.path(17,27,31,29,1)
    b.path(18,46,28,47,9)
    b.path(6,50,41,51,9)
    b.waypoints.update({"foyer":(24,1,18),"west":(13,1,26),"east":(36,1,27),
                        "gallery":(24,9,47),"west gallery":(11,9,42),"east gallery":(36,9,42)})
    b.attach_chandeliers()
    regional_flooring(b)
    original_routes = audit_routes(b, coordinates=True)
    station_overhaul(b)
    assert original_routes == audit_routes(b, coordinates=True), (b.name, "walkable coordinates changed")
    return b


def passable(b,p):
    value=b.blocks.get(p,"")
    return not value or value.startswith(f"{NS}:royale_carpet[") or mc("water") in value


def walkable(b,p):
    x,y,z=p
    # Three clear cells at the claimed walking height. Only the stair and floor support feet.
    return (0<=x<b.size[0] and 1<=y<b.size[1]-2 and 0<=z<b.size[2] and
            not passable(b,(x,y-1,z)) and all(passable(b,(x,y+dy,z)) for dy in range(3)))


def audit_routes(b, *, coordinates=False):
    assert walkable(b,b.entry)
    visited={b.entry}
    frontier=deque(visited)
    while frontier:
        x,y,z=frontier.popleft()
        for dx,dz in DIRECTIONS.values():
            for dy in (0,-1,1):
                nxt=(x+dx,y+dy,z+dz)
                if nxt in visited or not walkable(b,nxt):
                    continue
                # Restrict elevation transitions to the staircase and its upper/lower landings.
                if dy and (x,y-1,z) not in b.stairs and (nxt[0],nxt[1]-1,nxt[2]) not in b.stairs:
                    continue
                frontier.append(nxt)
                visited.add(nxt)
    for label,point in b.waypoints.items():
        assert point in visited,(b.name,label,point,"unreachable")
    for x0,z0,x1,z1,y in b.passages:
        for x,z in product(range(x0,x1+1),range(z0,z1+1)):
            assert (x,y,z) in visited,(b.name,(x,y,z),"passage obstructed or unreachable",b.blocks.get((x,y,z)))
    for placement in b.placements:
        for seat in placement["seats"]:
            x,y,z=seat["position"]
            assert (x,y-1,z) in b.blocks and b.owners[x,y,z]==seat["perch"],(b.name,placement["label"],seat)
            assert all(passable(b,(x,y+dy,z)) for dy in (1,2)),(b.name,placement["label"],seat)
            assert seat["approach"] in visited,(b.name,placement["label"],seat,"approach unavailable")
    return visited if coordinates else len(visited)


def export_building(b, check=False):
    w,h,d=b.size
    visited, p4_report = audit_redesign(b)
    route_count = len(visited)
    files=[]
    legacy_floor = set()
    for x0,z0 in product(range(0,w,SEGMENT),range(0,d,SEGMENT)):
        sx,sz=min(SEGMENT,w-x0),min(SEGMENT,d-z0)
        cells={(x-x0,y,z-z0):v for (x,y,z),v in b.blocks.items() if x0<=x<x0+sx and z0<=z<z0+sz}
        entities = {(x - x0, y, z - z0): nbt for (x, y, z), nbt in b.block_entities.items()
                    if x0 <= x < x0 + sx and z0 <= z < z0 + sz}
        key=f"segment_{x0//SEGMENT}_{z0//SEGMENT}"
        version = "grand_v3/venue_v3" if any(
            block.startswith(f"{NS}:iron_tail_display[") for block in cells.values()
        ) else VENUE_TEMPLATES
        path=HERE / "staging/data" / NS / "structure" / version / b.name / (key+".nbt")
        active=ACTIVE / "structure" / version / b.name / path.name
        legacy = ACTIVE / "structure/grand_v3" / b.name / path.name
        old_blocks = unpack_file(legacy)["blocks"]
        legacy_floor.update((x0 + x, z0 + z) for block in old_blocks for x, y, z in [block["pos"]] if y == 0)
        if check:
            with TemporaryDirectory() as temporary:
                regenerated = Path(temporary) / path.name
                template(regenerated,(sx,h,sz),cells,DATA_VERSION,block_entities=entities)
                assert regenerated.read_bytes() == active.read_bytes() == path.read_bytes(), active
        else:
            template(path,(sx,h,sz),cells,DATA_VERSION,block_entities=entities)
            active.parent.mkdir(parents=True, exist_ok=True)
            copyfile(path,active)
        files.append({"template":f"{NS}:{version}/{b.name}/{key}","origin":(x0,0,z0),
                      "size":(sx,h,sz),"blocks":len(cells),"sha256":digest(path)})
    assert legacy_floor == {(x, z) for x, y, z in b.blocks if y == 0}, (b.name, "legacy floor mask")
    inventory=Counter(item["id"] for item in b.placements)
    meta={"structure":b.name,"size_xyz":b.size,"data_version":DATA_VERSION,"entry":b.entry,
          "registered_in_base":False,"pieces":files,"placements":b.placements,
          "merchants": b.merchants, "exhibits": b.exhibits, "inventory":dict(sorted(inventory.items())),
          "palette":dict(sorted(Counter(b.blocks.values()).items())),
          "routes":{"checked_walkable_cells":route_count,"passages":b.passages,"waypoints":b.waypoints},
          "import":None}
    if check:
        import json
        as_json = json.loads(json.dumps(meta))
        for path in (HERE / f"{b.name}.json", ACTIVE / "grand_v3/structures" / f"{b.name}.json"):
            assert json.loads(path.read_text()) == as_json, path
    else:
        json_file(HERE / f"{b.name}.json",meta)
        json_file(ACTIVE / "grand_v3/structures" / f"{b.name}.json",meta)
        bp_name = "palace_blueprint_topdown.png" if b.name == "grand_royale_palace" else "salon_blueprint_topdown.png"
        render_topdown_blueprint(b, ROOT / "docs/evidence/venue-reconstruction/plans" / bp_name)
    print(f"{b.name}: {len(b.blocks):,} blocks / {len(files)} NBT / {len(b.placements)} furnished anchors "
          f"/ {route_count:,} walkable cells / phase4_outer={p4_report}")


def read_manifests():
    import json
    return {p.stem:json.loads(p.read_text()) for p in (ACTIVE / "grand_v3/manifests").glob("*.json")}


def main():
    parser=ArgumentParser(description=__doc__)
    kinds={
        "grand_royale_palace": lambda m: build_grand_royale_palace(Building, m),
        "salon_royale": lambda m: build_salon_royale(Building, m),
    }
    parser.add_argument("structure",nargs="?",choices=kinds)
    parser.add_argument("--check", action="store_true", help="verify committed manifests and NBT without writing them")
    args=parser.parse_args()
    manifests=read_manifests()
    for builder in ([kinds[args.structure]] if args.structure else kinds.values()):
        export_building(builder(manifests), check=args.check)


if __name__=="__main__":
    main()
