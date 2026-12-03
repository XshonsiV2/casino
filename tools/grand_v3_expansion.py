"""The twelve Grand V3 games. Motion channels describe approved presentation inputs."""

import re
from math import cos, radians, sin

from grand_v3_classics import ROOT, card_station, live_wheel, omaha, reference_card, shoe
from grand_v3_geometry import (
    Assembly, OVAL, SEMICIRCLE, SHIP, desk, fan, frame, lantern, panel, pedestal,
    radial_points, raster_disc, stud_line, terraces, tray,
)

FLIP = [(0,0,0,0),(.42,-75,0,0),(1,-180,0,0)]
DEAL = [(0,0,0,0),(.57,-8,0,13),(1,0,0,0)]


def console(m, x0, x1, z0, z1, *, finish="walnut", display="obsidian"):
    m.box("Console/footing","ebony",x0-.55,0,z0-.55,x1+.55,1.15,z1+.55,solid=True)
    m.box("Console/plinth brass","brass_dark",x0-.3,1.15,z0-.3,x1+.3,2.0,z1+.3)
    m.box("Console/cast body",finish,x0,2.0,z0,x1,14.8,z1,solid=True)
    for cx in (x0+.35, x1-.95):
        m.box("Console/corner pilaster","brass_dark",cx,2.0,z0-.25,cx+.6,14.8,z0+.35)
    m.box("Console/edge","brass",x0-.4,14.8,z0-.4,x1+.4,15.6,z1+.4)
    m.box("Console/top","ebony",x0,15.6,z0,x1,16.5,z1)
    # Recessed hooded Art Déco instrument deck & glowing gauge bar
    m.box("Console/hood back","brass_dark",x0+1.1,16.5,z1-2.2,x1-1.1,18.4,z1-.4)
    m.box("Console/hood cap","brass",x0+.9,18.4,z1-2.5,x1-.9,18.9,z1-.2)
    for hx in (x0+1.1, x1-2.0):
        m.box("Console/hood cheek","brass_dark",hx,16.5,z0+1.6,hx+.9,17.8,z1-2.2)
    m.box("Console/bezel","copper",x0+2.0,16.5,z0+1.8,x1-2.0,16.95,z1-2.5)
    m.box("Console/readout",display,x0+2.6,16.95,z0+2.3,x1-2.6,17.35,z1-3.1)
    span = (x1 - x0) - 6.8
    if span > 4:
        m.box("Console/gauge amber","amber",x0+3.4,17.35,z1-4.3,x0+3.4+span*.46,17.55,z1-3.6)
        m.box("Console/gauge mint","mint",x0+3.4+span*.54,17.35,z1-4.3,x1-3.4,17.55,z1-3.6)
    # Mini brass control lever on the right deck cheek
    m.box("Console/lever slot","obsidian",x1-2.6,16.5,z0+2.8,x1-1.5,17.05,z0+5.6)
    m.box("Console/lever stem","nickel",x1-2.22,17.05,z0+3.9,x1-1.88,18.45,z0+4.3)
    m.box("Console/lever knob","ruby",x1-2.45,18.35,z0+3.65,x1-1.65,19.05,z0+4.55)
    panel(m,"Console/front",x0+1.1,x1-1.1,3.1,13.3,z0,finish)
    for x,mat in ((x0+3.6,"ivory"),((x0+x1)/2-1.2,"amber"),((x0+x1)/2+1.2,"mint"),(x1-3.8,"ruby")):
        raster_disc(m,"Console/key",x,16.5,z0+1.15,.85,0,.55,mat,step=.42)
    m.anchor("console",(x0+x1)/2,17,z0+3)


def pair_pillars(m, left, right, z, height, *, shade="walnut", rib="brass"):
    for x in (left,right):
        pedestal(m,"Gantry/foot",x,z,12,5,4.1,rib)
        m.box("Gantry/column",shade,x-3.3,12,z-3.8,x+3.3,height,z+3.8,solid=True)
        for dx in (-2.3,0,2.3):
            m.box("Gantry/reed",rib,x+dx-.38,13,z-4.1,x+dx+.38,height-1,z-3.75)
        for y,w in ((height-2,4.4),(height,5.2)):
            m.box("Gantry/capital","brass_dark",x-w,y,z-w,x+w,y+1.2,z+w,solid=True)


def coin_flip():
    m=Assembly("coin_flip","Royal Mint",(4,3,4),(2,0,1))
    for y0,y1,x0,x1,z0,z1,mat in (
        (0,1.5,3,61,6,43,"ebony"),(1.5,2.7,4,60,7,42,"brass"),
        (2.7,7,8,56,12,39,"walnut"),(7,8.5,12,52,15,36,"copper"),
    ):
        m.box("Mint/terraced plinth",mat,x0,y0,z0,x1,y1,z1,solid=True)
    pair_pillars(m,12,52,26,54,rib="copper")
    for y0,y1,w,mat in ((54.8,56.6,25,"ebony"),(56.6,58.1,24.2,"copper"),
                         (58.1,60.2,18.5,"walnut"),(60.2,61.6,13.5,"brass"),
                         (61.6,63.0,8.2,"ebony"),(63.0,64.0,4.2,"gold")):
        m.box("Mint/spandrel",mat,32-w,y0,19.5,32+w,y1,33.5,solid=True)
    # Flanking copper Art Déco crown finials & arch corbels
    for x in (11.5, 52.5):
        m.box("Mint/crown turret","ebony",x-2.6,58.1,23.5,x+2.6,60.6,29.5)
        m.box("Mint/crown collar","copper",x-2.1,60.6,24.0,x+2.1,61.8,29.0)
        m.box("Mint/crown spire","gold",x-1.0,61.8,25.0,x+1.0,63.7,28.0)
    for x0, x1 in ((15.5, 20.5), (43.5, 48.5)):
        m.box("Mint/arch corbel","brass_dark",x0,50.5,22.5,x1,54.8,29.5)
        m.box("Mint/corbel rib","copper",x0+.6,48.5,23.2,x1-.6,50.5,28.8)
    fan(m,"Mint/crest",32,58.3,19.0,22,4.2,"gold")
    for x in (12,52):
        lantern(m,"Mint/post lantern",x,41,20,4.1,7.5)
    for x0,x1 in ((15.3,19.5),(44.5,48.7)):
        m.box("Mint/axle bearings","brass_dark",x0,30.6,23.6,x1,37.4,29.4,solid=True)
        m.box("Mint/axle cap","copper",x0+.5,37.4,24.4,x1-.5,38.4,28.6)
    for x in (12,52):
        raster_disc(m,"Mint/bearing inspection dial",x,34,21.4,5.5,0,1.2,"brass_dark",axis="z",step=.6)
        raster_disc(m,"Mint/inspection dial ring",x,34,20.85,4.3,3.15,.56,"nickel",axis="z",step=.5)
        raster_disc(m,"Mint/dial hub",x,34,20.55,1.75,0,.85,"copper",axis="z",step=.5)
        # Exposed clockwork spur gear teeth around the bearing rim
        for gx, gy in radial_points(x, 34, 5.55, 12):
            m.box("Mint/gear tooth","brass",gx-.52,gy-.52,21.55,gx+.52,gy+.52,22.5)
        m.box("Mint/counterweight guide","obsidian",x-2,8.5,27.5,x+2,31.0,31.4)
        m.box("Mint/counterweight","brass",x-2.3,13.5,27.2,x+2.3,19.5,31.6)
        m.box("Mint/counterweight band","copper",x-2.45,15.8,27.0,x+2.45,17.2,31.7)
        raster_disc(m,"Mint/guide pulley",x,26.8,27.2,2.4,0,.85,"nickel",axis="z",step=.5)
    # Continuous vertical Art Déco Mint Spindle mechanically supporting the Y-axis spinning coin!
    m.box("Mint/spindle lower socket","ebony",29.4,8.5,23.9,34.6,10.6,29.1,solid=True)
    m.box("Mint/spindle lower collar","copper",30.2,10.6,24.7,33.8,12.2,28.3)
    m.box("Mint/spindle lower shaft","nickel",31.3,12.0,25.8,32.7,21.4,27.2)
    m.box("Mint/spindle upper shaft","nickel",31.3,46.6,25.8,32.7,53.2,27.2)
    m.box("Mint/spindle upper chuck","copper",29.8,52.6,24.3,34.2,55.0,28.7)
    # Horizontal flywheel tie-rods connecting side gear heads cleanly to the upper mint gearbox
    m.box("Mint/drive rod l","brass",15.3,51.2,25.4,30.2,52.6,27.6)
    m.box("Mint/drive rod r","brass",33.8,51.2,25.4,48.7,52.6,27.6)
    with m.moving("coin",(32,34,26.5),"confirmed flip","authorized front/back face",
                  [(0,0,0,0),(.46,0,230,0),(1,0,360,0)]):
        # Top and bottom coin spindle bushings connecting solidly to the vertical mint spindle
        m.box("Coin/bottom bushing","gold",30.9,20.8,25.4,33.1,22.2,27.6)
        m.box("Coin/top bushing","gold",30.9,45.8,25.4,33.1,47.2,27.6)
        raster_disc(m,"Coin/milled edge",32,34,24.4,13.1,0,4.2,"brass_dark",axis="z",step=1)
        raster_disc(m,"Coin/reeding rim",32,34,25.2,13.35,12.6,2.6,"gold",axis="z",step=1)
        raster_disc(m,"Coin/crown face",32,34,23.9,12,0,.5,"gold",axis="z",step=1)
        raster_disc(m,"Coin/crown bezel",32,34,23.35,12.2,10.2,.56,"copper",axis="z",step=1)
        raster_disc(m,"Coin/sun face",32,34,28.6,12,0,.5,"copper",axis="z",step=1)
        raster_disc(m,"Coin/sun bezel",32,34,29.1,12.2,10.2,.56,"gold",axis="z",step=1)
        fan(m,"Coin/raised crown",32,30.8,23.0,15,7.2,"brass_dark")
        raster_disc(m,"Coin/raised sun",32,34,29.1,5.2,0,.74,"gold",axis="z",step=1)
        for x,z in radial_points(32,34,8.2,12):
            m.box("Coin/sun rays","gold",x-.48,z-.48,29.1,x+.48,z+.48,29.78)
    console(m,21,43,3.5,14,finish="walnut")
    tray(m,"Mint/struck coin return",24,40,16.2,21,8.5,trim="copper",inlay="ebony")
    m.seat(1,-1)
    return m


def hilo():
    m=Assembly("hilo","Crown Duel",(4,3,2),(2,0,1))
    desk(m,"lake",SEMICIRCLE,y=17,stations=((15,28),(34,24),(50,29)),trim="gold")
    for x in (15,50):
        terraces(m,"Duel/marble pier",x,29,((0,1.5,6.3,5.7,"ebony"),(1.5,3.5,5.6,5.1,"nickel"),
                  (3.5,11.4,4.4,4.2,"marble"),(11.4,12.6,5.2,4.7,"brass")))
    m.box("Duel/keyhole stretcher","walnut",15,6.5,28,50,10.2,30.75,solid=True)
    shoe(m,32,35,18,"gold")
    for i,x in enumerate((16.5,47.5)):
        m.box("Duel/lectern post","walnut",x-5,18,25,x+5,23,38,solid=True)
        m.box("Duel/escutcheon","brass_dark",x-6.1,22,24,x+6.1,24,37)
        m.box("Duel/backplate","lake",x-5.8,24,32,x+5.8,31.0,36.6,solid=True)
        m.box("Duel/backplate cap","gold",x-6.2,30.6,31.6,x+6.2,31.4,37.0)
        m.box("Duel/backplate finial","amber",x-1.2,31.2,33.0,x+1.2,31.95,35.4)
        panel(m,"Duel/frame",x-5.1,x+5.1,25,30.6,32,"lake","gold")
        panel(m,"Duel/rear relief",x-4.6,x+4.6,25,30.2,36.6,"walnut_end","brass_dark",back=True)
        mark = "mark_higher" if i == 0 else "mark_lower"
        m.box("Duel/enamel escutcheon",mark,x-4.7,26.25,29.75,x+4.7,30.2,30.2)
        for dz in (27,35):
            m.box("Duel/inlaid keys","brass",x-2,24,dz,x+2,24.5,dz+.9)
        tray(m,"Duel/selection well",x-4.8,x+4.8,16,20,18,trim="gold")
        m.anchor("higher" if i==0 else "lower",x,18.8,18)
    pivot=(32,20.1,22)
    m.box("Duel/center saddle","brass_dark",27.6,18,20,36.4,20.1,24,solid=True)
    with m.moving("center_card",pivot,"authorized next card","recipient-visible current card",FLIP):
        reference_card(m,"Duel/current card",pivot,vertical=True)
    m.anchor("card",32,24,22)
    m.seat(1,-1)
    m.seat(2,-1)
    return m


def die(m,name,cx,cy,cz,r):
    """The neutral mesh has all six physical faces. Settling is supplied by the renderer."""
    m.box(name+"/ivory blank","ivory",cx-r,cy-r,cz-r,cx+r,cy+r,cz+r)
    faces = (((0,0),),((-1,-1),(1,1)),((-1,-1),(0,0),(1,1)),
             ((-1,-1),(-1,1),(1,-1),(1,1)),
             ((-1,-1),(-1,1),(0,0),(1,-1),(1,1)),
             ((-1,-1),(-1,0),(-1,1),(1,-1),(1,0),(1,1)))
    for (axis,sign),dots in zip(((1,1),(0,1),(2,-1),(2,1),(0,-1),(1,-1)),faces):
        others = [a for a in range(3) if a != axis]
        for u,v in dots:
            lo,hi=[cx,cy,cz],[cx,cy,cz]
            lo[axis] += sign*r + min(0,sign*.15)
            hi[axis] += sign*r + max(0,sign*.15)
            for a,k in zip(others,(u,v)):
                lo[a] += r*.49*k-r*.16
                hi[a] += r*.49*k+r*.16
            m.box(name+"/pip","ruby" if len(dots)==1 else "obsidian",*lo,*hi)


def chuck():
    m=Assembly("chuck_a_luck","Golden Cage",(5,3,4),(2,0,1))
    desk(m,"burgundy",SHIP,y=15,stations=((16,25),(40,24),(64,25)))
    pair_pillars(m,16,64,28,53,rib="gold")
    # Stepped Art Déco suspension bridge pediment & corner finials
    m.box("Suspension/bridge","ebony",10.5,53.8,23,69.5,55.8,33,solid=True)
    m.box("Suspension/bridge inlay","brass",9.8,55.8,22.2,70.2,57.0,33.8)
    m.box("Suspension/bridge crest","walnut",22,57.0,23.5,58,59.8,32.5,solid=True)
    m.box("Suspension/crest step","ebony",28,59.8,24.5,52,61.8,31.5,solid=True)
    m.box("Suspension/crest apex","gold",34,61.8,25.5,46,63.6,30.5)
    for x in (14.5, 65.5):
        m.box("Suspension/finial base","ebony",x-2.4,57.0,25.6,x+2.4,59.2,30.4)
        m.box("Suspension/finial urn","copper",x-1.7,59.2,26.3,x+1.7,61.2,29.7)
        m.box("Suspension/finial cap","gold",x-.9,61.2,27.1,x+.9,63.2,28.9)
    for x0, x1 in ((19.3, 24.5), (55.5, 60.7)):
        m.box("Suspension/arch bracket","brass_dark",x0,49.5,25,x1,53.8,31)
    fan(m,"Suspension/crest",40,58.2,23.0,20,5.2,"gold")
    for x0,x1 in ((19,26),(54,61)):
        m.box("Suspension/bearing","brass_dark",x0,32.8,24,x1,37.2,31,solid=True)
        m.box("Suspension/bearing cap","copper",x0+.5,37.2,24.8,x1-.5,38.2,30.2)
    for x in (22,58):
        raster_disc(m,"Suspension/bearing flange",x,35,23.2,4.1,2.4,.8,"copper",axis="z",step=.5)
        raster_disc(m,"Suspension/axle head",x,35,22.8,1.75,0,1.2,"nickel",axis="z",step=.5)
        for gx, gy in radial_points(x, 35, 4.35, 10):
            m.box("Suspension/bearing gear","gold",gx-.42,gy-.42,23.35,gx+.42,gy+.42,24.05)
    # Continuous horizontal nickel axle trunnions connecting pillars/bearings directly to the cage!
    m.box("Suspension/axle shaft l","nickel",25.2,34.1,27.1,28.6,35.9,28.9)
    m.box("Suspension/axle shaft r","nickel",51.4,34.1,27.1,54.8,35.9,28.9)
    pivot=(40,35,28)
    with m.moving("cage",pivot,"confirmed dice roll","cage rotation",
                  [(0,0,0,0),(.3,-27,0,0),(.62,33,0,0),(1,0,0,0)]):
        # Equatorial brass band & axle trunnion bosses uniting all 16 cage bars solidly to the bearings!
        raster_disc(m,"Cage/equator band",40,34.0,28,12.5,11.0,2.0,"copper",step=.75)
        m.box("Cage/trunnion boss l","gold",27.4,33.6,26.6,29.2,36.4,29.4)
        m.box("Cage/trunnion boss r","gold",50.8,33.6,26.6,52.6,36.4,29.4)
        for y,out in ((20,9.8),(25,12.4),(47,12.4),(50,9.8)):
            raster_disc(m,"Cage/forged hoops",40,y,28,out,out-1.35,1.35,"gold",step=.75)
        inner = list(radial_points(40,28,9.0,16))
        for i,(x,z) in enumerate(radial_points(40,28,11.75,16)):
            m.box("Cage/upright","brass",x-.42,25,z-.42,x+.42,47.5,z+.42)
            xx,zz=inner[i]
            m.box("Cage/foot strut","brass_dark",min(x,xx)-.5,20.8,min(z,zz)-.5,max(x,xx)+.5,25.5,max(z,zz)+.5)
            m.box("Cage/top strut","brass_dark",min(x,xx)-.5,47.5,min(z,zz)-.5,max(x,xx)+.5,51.2,max(z,zz)+.5)
            if i % 2 == 0:
                m.box("Cage/laminated splint","copper",x-.66,31,z-.66,x+.66,39,z+.66)
        raster_disc(m,"Cage/collection pan",40,20.1,28,9.4,0,1.4,"brass_dark",step=1)
        raster_disc(m,"Cage/top crown cap",40,50.1,28,9.4,0,1.2,"brass_dark",step=1)
    for i,(x,y,z) in enumerate(((35.4,25,25.4),(44,25,24.5),(40,28.8,31.2)),1):
        with m.moving(f"die_{i}",(x,y,z),"authorized die result","individual confirmed die face",
                      [(0,0,0,0),(.48,120+15*i,90,55),(1,180,90,90)],
                      translation=[(0,0,0,0),(.27,0,7+i*.6,0),(.76,0,0,0),(.89,0,.85,0),(1,0,0,0)]):
            die(m,f"Die {i}",x,y,z,2.2)
        m.anchor(f"die_{i}_rest",x,y,z)
    for x in (26,54):
        lantern(m,"Deck/status lamp",x,16,34,3.6,6.5)
    for i in range(6):
        x=24+i*6.4
        tray(m,"Deck/face selection",x-2.7,x+2.7,7.5,12,16,trim="gold",inlay="burgundy")
        stud_line(m,"Deck/selection pips",x-1.45,16.94,9.3,i+1,.58,r=.19)
        m.anchor(f"selection_{i+1}",x,17,9.7)
    m.seat(2,-1)
    return m


def red_dog():
    m=Assembly("red_dog","Scarlet Hound",(5,3,2),(2,0,1))
    desk(m,"burgundy",SHIP,y=17,stations=((17,22),(40,25),(64,22)),trim="copper")
    m.box("Scarlet/apron bridge","porphyry",11,9,21,69,12.4,25.7,solid=True)
    for x in (18,62):
        panel(m,"Scarlet/beveled corbel",x-6,x+6,4,12.1,20,"oxblood","copper")
    m.box("Scarlet/shared stepped dais","ebony",16.5,18,14.3,63.5,19,28,solid=True)
    m.box("Scarlet/dais copper stringer","copper",17,18.82,14,63,19.26,14.6)
    shoe(m,66,31,18,"copper")
    for i,x in enumerate((23,40,57)):
        m.box("Range/lectern base","ebony",x-5.2,18,16,x+5.2,19.4,27,solid=True)
        m.box("Range/lectern shell","walnut",x-4.4,19.4,17.2,x+4.4,23.2,26.4)
        m.box("Range/lectern cheek l","copper",x-4.75,19.4,19.0,x-4.35,23.6,26.2)
        m.box("Range/lectern cheek r","copper",x+4.35,19.4,19.0,x+4.75,23.6,26.2)
        for j in range(4):
            m.box("Range/terraces","copper",x-4.5,20+j*.85,17.8+j*1.45,
                  x+4.5,20.25+j*.85,19.3+j*1.45)
        m.box("Range/card pocket","burgundy",x-3.8,23.1,22,x+3.8,24.1,27.6)
        m.box("Range/pocket trim","gold",x-4.1,23.8,26.8,x+4.1,24.5,27.8)
        bone=f"range_card_{i+1}"
        pivot=(x,24,25.5)
        with m.moving(bone,pivot,"authorized public deal",("lower limit","comparison card","upper limit")[i],DEAL):
            reference_card(m,"Range/card",pivot,vertical=True)
        m.anchor(bone+"_slot",x,24,25.5)
    # The stepped hound crest is a relief cut in a copper medallion.
    raster_disc(m,"Crest/medallion",40,18,8.3,4.25,0,.45,"brass_dark",step=.5)
    for x0,z0,x1,z1 in ((-2.3,-.8,1.2,1.55),(.3,-1.7,2.1,.45),(1.6,-1.2,2.75,.24),
                        (-.4,-2.2,.5,-.3),(-2.5,.5,-1.5,2.25),(.15,.8,.9,2.25)):
        m.box("Crest/hound relief","gold",40+x0,18.45,8.3+z0,40+x1,18.7,8.3+z1)
    tray(m,"Deck/pot",16,32,33,36,18,trim="copper")
    for i in (1,2,3):
        m.seat(i,-1)
    return m


def fan_tan():
    m=Assembly("fan_tan","Jade Chamber",(5,3,2),(2,0,1))
    desk(m,"felt",OVAL,y=17,stations=((16,24),(40,23),(64,24)),trim="gold")
    terraces(m,"Chamber/main plinth",40,25,((0,1.5,12,7.3,"ebony"),(1.5,3,10.3,6.9,"brass_dark"),
             (3,12.4,8.8,6,"jade"),(12.4,13.25,10,7,"gold")))
    panel(m,"Chamber/floating panel",32.2,47.8,4.25,11.8,19,"jade","brass")
    for i,x in enumerate((23.5,34.5,45.5,56.5),1):
        tray(m,"Counting/four partitions",x-4.8,x+4.8,10,18,18,trim="gold",inlay="jade")
        stud_line(m,"Counting/engraved selector",x-1.25,18.75,13,i,.83,r=.3)
        m.anchor(f"sector_{i}",x,19.22,14)
    for dx in (-12,12):
        tray(m,"Counting/bead sluice",39.5+dx-5,39.5+dx+5,23,34,18,trim="gold",inlay="lake")
        for i in range(1,4):
            m.box("Counting/channel divider","brass_dark",39.5+dx-4.3+i*2.15,18.6,24,
                  39.5+dx-4+i*2.15,19.2,33)
    for y0,r1,r2,mat in ((18,5,0,"brass_dark"),(19,6.75,5,"jade"),(20,7.75,6.25,"jade"),
                         (21,8.25,7.15,"gold")):
        raster_disc(m,"Counting/jade bowl",40,y0,27,r1,r2,1,mat,step=.75,solid=True)
    with m.moving("bowl_cover",(40,21.95,27),"authorized reveal","cover lifts before authorized count",
                  [(0,0,0,0),(.45,0,4.4,0),(1,0,5.5,0)], transform="position"):
        raster_disc(m,"Counting/bowl cover",40,22,27,7.8,0,.65,"jade",step=.75)
        raster_disc(m,"Counting/cover pedestal",40,22.65,27,3.3,0,.54,"brass_dark",step=.75)
        raster_disc(m,"Counting/finial",40,23.19,27,2,0,1.1,"gold",step=.5)
    for i,(x,z) in enumerate(((34,29),(38,26),(44,27),(46,32)),1):
        with m.moving(f"counter_group_{i}",(x,19.3,z),"authorized reveal","visible count/remainder only",
                      [(0,0,0,0),(.55,(-1)**i*5.2,.7,-1.8),(1,(-1)**i*8,0,0)],
                      transform="position", preview=False):
            for j in range(4):
                raster_disc(m,"Counting/bead",x+(j%2)*.95,19.3,z+(j//2)*.95,.44,0,.7,"ivory",step=.25)
    for x in (20,59):
        m.box("Screen/lacquered post","ebony",x-1.6,18,37,x+1.6,29,40,solid=True)
        m.box("Screen/post collar","gold",x-1.95,27.4,36.6,x+1.95,28.4,40.4)
        m.box("Screen/post lantern","mint",x-1.0,29.8,37.5,x+1.0,31.6,39.5)
    m.box("Screen/jade panel","jade",21.6,22,37.9,57.4,27,39.1,solid=True)
    m.box("Screen/lattice cap","gold",19,29,36.5,60,30,40.5)
    m.box("Screen/pagoda eave","ebony",26,30,37.0,53,31.1,40.0)
    m.box("Screen/pagoda crest","gold",34,31.1,37.6,45,31.9,39.4)
    for x in range(24,59,5):
        m.box("Screen/lattice","brass_dark",x,20,37.45,x+.65,29,38)
        m.box("Screen/rear lattice","brass_dark",x,20,39.0,x+.65,29,39.55)
    for i in (1,2,3):
        m.seat(i,-1)
    return m


def andar_bahar():
    m=Assembly("andar_bahar","Twin Palaces",(6,3,2),(3,0,1))
    desk(m,"felt",SEMICIRCLE,y=18,stations=((18,25),(51,28),(78,25)),trim="gold")
    for x in (23,73):
        terraces(m,"Palaces/stepped foundations",x,26,((0,1.6,10.5,7,"ebony"),(1.6,3.4,9.65,6.15,"marble"),
                 (3.4,12.4,7,5.6,"walnut"),(12.4,13.3,8.8,6.3,"brass")))
    for side,x,finish in (("andar",26,"jade"),("bahar",70,"ruby")):
        for idx in range(5):
            xx=x+idx*5.0-10
            tray(m,f"{side}/dealing lane",xx-2.2,xx+2.2,15,25,19,trim="brass",inlay=finish)
            m.anchor(f"{side}_{idx+1}",xx,19.98,20)
        for dx in (-13,13):
            xx=x+dx
            m.box(f"{side}/pier","walnut",xx-1.2,19,31,xx+1.2,28,35,solid=True)
            m.box(f"{side}/capital","gold",xx-2,27.8,30,xx+2,29,36)
        m.box(f"{side}/lintel",finish,x-13,29,31.5,x+13,30.6,34.6)
        m.box(f"{side}/cornice","brass",x-14,30.6,31,x+14,31.4,35)
        m.box(f"{side}/crown jewel","mint" if side=="andar" else "amber",x-2.0,31.0,31.8,x+2.0,31.95,34.2)
        if side == "andar":
            fan(m,"Andar/crest",x,25,31,12,4.6,"gold")
            m.box("Andar/lanes keystone","jade",x-1.1,19.2,25.6,x+1.1,20.65,30.2)
        else:
            for span,y in ((11,24.5),(7.8,25.9),(4.6,27.3),(1.5,28.7)):
                m.box("Bahar/stepped diamond","copper",x-span/2,y,30.6,x+span/2,y+1.4,31.35)
            for dx in (-3,3):
                m.box("Bahar/double keystone","ruby",x+dx-.75,19.2,25.6,x+dx+.75,20.65,30.2)
        with m.moving(f"{side}_deal",(48,21,26),"authorized alternating deal","recipient-visible history only",DEAL):
            reference_card(m,f"{side}/deal",(48,19.2,26))
    shoe(m,48,33.2,19,"gold")
    card_station(m,"central",48,17,19,1,depth=8,bw=5.6)
    for x in (1,2,3,4):
        m.seat(x,-1)
    return m


def stud():
    m=Assembly("stud","Sovereign Court",(6,3,2),(3,0,1))
    tribunal = ((.049,.24),(.13,.12),(.25,.056),(.35,.017),(.45,0),(.85,.055),(.93,0))
    desk(m,"lake",tribunal,y=17,stations=((17,22),(49,27),(79,22)),trim="gold")
    m.box("Court/dais wall","walnut",18,6.2,24,78,12.4,28,solid=True)
    for x in (25,40,55,70):
        panel(m,"Court/inlaid front panel",x-6,x+6,7,12.1,24,"porphyry","gold")
    m.box("Dealer/lectern plinth","ebony",30,18,29,66,19.5,42,solid=True)
    for i in range(5):
        m.box("Dealer/terraced lectern","walnut",33+i*.8,19.5+i,31+i*1.3,
              63-i*.8,20.5+i,41.8-i*.15,solid=True)
    # Sovereign Court lectern rear crest & padded tribunal front accents
    m.box("Dealer/court backing","ebony",35,24.5,39.4,61,27.6,41.2)
    m.box("Dealer/court crest rim","gold",34.5,27.6,39.1,61.5,28.4,41.5)
    fan(m,"Dealer/sovereign fan",48,25.2,39.0,14,3.4,"gold")
    for x0,x1,z0,z1 in ((28,68,2.6,5.0),(16,28,4.6,7.4),(68,80,4.6,7.4)):
        m.box("Court/tribunal bolster","oxblood",x0,17.8,z0,x1,19.3,z1)
        m.box("Court/bolster piping","gold",x0+.4,19.3,z0+.3,x1-.4,19.6,z1-.3)
    card_station(m,"dealer_public",48,28,20.2,1,bw=5.6,depth=7)
    shoe(m,48,37,24.5,"gold")
    for i,x in enumerate((20,37.5,58.5,76)):
        z = 16 if i in (1,2) else 22
        tray(m,"Court/individual card mat",x-8,x+8,z-3.65,z+3.65,17.95,trim="brass",inlay="porphyry")
        card_station(m,f"seat_{i+1}_hand",x,16 if i in (1,2) else 22,18,5,
                     step=3,bw=2.7,depth=5.6)
        tray(m,"Playfield/chip pocket",x-5,x+5,23.5 if i in (1,2) else 27,
             26.7 if i in (1,2) else 30.2,18,trim="gold",inlay="lake")
        m.seat(i+1,-1)
    with m.moving("dealer_reveal",(48,20.9,29),"authorized reveal","public dealer cards only",FLIP):
        reference_card(m,"Dealer/public card",(48,20.32,29))
    for x in (24,72):
        lantern(m,"Dealer/court lamp",x,18,35,3.5,7)
    return m


def boule_pockets():
    enum = ROOT / "src/main/java/com/xshonsi/cobbleroyale/game/v3/boule/BouleSector.java"
    source = enum.read_text()
    colors = {"RED": "ruby", "BLACK": "obsidian", "GOLD": "gold"}
    pockets = sorted((int(i), int(n), colors[color]) for n,color,i in
                     re.findall(r'\((\d), Color\.(RED|BLACK|GOLD), (\d)\)', source))
    assert [index for index,_,_ in pockets] == list(range(9))
    return {number: color for _,number,color in pockets}


def boule():
    m=Assembly("boule","Nine Crowns",(6,5,3),(1,0,2))
    desk(m,"burgundy",SHIP,y=19,stations=((22,39),(48,39),(75,39)),trim="copper")
    terraces(m,"Boule/bowl foundation",28,37,((0,1.1,13,13.5,"ebony"),(1.1,3.6,12.4,12.7,"porphyry"),
        (3.6,4.8,11.2,11.4,"copper"),(4.8,11,7.9,8,"marble"),(11,14.7,10.8,10.7,"ebony")))
    pockets = boule_pockets()
    live_wheel(m,28,37,20,20,list(pockets.values()),"copper","marble","porphyry")
    raster_disc(m,"Boule/faceted outer buttress",28,21.4,37,21.5,19.75,2.05,"copper",step=1.5)
    for i,(x,z) in enumerate(radial_points(28,37,18,9),1):
        # Nine visible fixed pedestals make the French bowl read distinctly at a distance.
        m.box("Wheel/crown shoe","brass_dark",x-.95,24.9,z-.95,x+.95,25.45,z+.95)
        m.box("Wheel/crown rivet","gold",x-.55,25.45,z-.55,x+.55,26.2,z+.55)
        m.anchor(f"sector_{i}",x,24.4,z)
    frame(m,"Select/grid border","gold",55.5,20.0,24.5,85.2,52.0,.75,.45)
    for row in range(3):
        for col in range(3):
            i=1+row*3+col
            x,z=57+9.2*col,26+9*row
            tray(m,"Select/raised tile",x,x+8.2,z,z+7.6,20,trim="copper",inlay=pockets[i])
            m.anchor(f"selection_{i}",x+4.1,21.3,z+3.8)
            m.box("Select/numeral",f"mark_boule_{i}",x+2,20.6,z+1.75,x+6.2,20.98,z+5.85)
    for x in (18,39):
        m.box("Wheel crown/newel","walnut",x-2,20,58,x+2,39,63,solid=True)
        m.box("Wheel crown/newel collar","copper",x-2.4,37.4,57.6,x+2.4,38.8,63.4)
        lantern(m,"Wheel crown/lantern",x,39,61,4.8,9)
    m.box("Wheel crown/lintel","brass_dark",16,35,58,41,37,63,solid=True)
    m.box("Wheel crown/lintel rail","gold",15.6,37.0,57.6,41.4,38.0,63.4)
    fan(m,"Wheel crown/crest",28.5,37.6,57.8,19,7.2,"copper")
    m.box("Boule/under stretcher","ebony",28,8.5,35.5,75,11.5,40.5,solid=True)
    m.box("Boule/stretcher copper","copper",29,9.6,35.1,74,10.3,40.9)
    for x in (1,2,3,4):
        m.seat(x,-1)
    return m


def mines():
    m=Assembly("mines","Emerald Vault",(5,5,2),(2,0,2))
    desk(m,"felt",OVAL,y=16,stations=((14,24),(39,38),(65,24),(25,59),(55,59)),trim="gold")
    frame(m,"Vault/bezel","gold",10.6,17,13.3,69.4,69.4,1.3,1.45)
    for x in (17,63):
        terraces(m,"Vault/safe plinth",x,39,((0,1.4,7.3,12,"ebony"),(1.4,3.7,6.8,10.8,"marble"),
                 (3.7,11.6,5,8.75,"walnut"),(11.6,12.8,6.75,10,"brass_dark")))
    for row in range(5):
        for col in range(5):
            x,z=12.7+11*col,14.9+10.45*row
            idx=5*row+col+1
            m.box("Vault/cell cavity","obsidian",x,17,z,x+9.6,17.9,z+9.25)
            frame(m,"Vault/cell walls","brass_dark",x,17.7,z,x+9.6,z+9.25,.52,1.44)
            m.box("Vault/hinge","brass",x+2,19,z+8.52,x+7.6,19.8,z+9.25)
            for dx in (1.2,8.4):
                m.box("Vault/hinge pin","nickel",x+dx-.26,19.25,z+8.44,x+dx+.26,20,z+9.27)
            with m.moving(f"lid_{idx}",(x+4.8,19.15,z+8.52),"authorized cell opening",
                          "only that recipient-visible cell",[(0,0,0,0),(.62,73,0,0),(1,98,0,0)]):
                m.box("Vault/clad lid","jade",x+.56,19.14,z+.56,x+9.04,19.75,z+8.52)
                m.box("Vault/rim cap","brass",x+1.35,19.75,z+1.35,x+8.25,20.02,z+7.4)
                m.box("Vault/pull","walnut_end",x+2.6,20.02,z+1.7,x+7,20.38,z+2.95)
                m.box("Vault/clasp latch","gold",x+4.2,19.72,z+.52,x+5.4,20.15,z+1.35)
                m.box("Vault/neutral escutcheon","jade",x+2.2,20.02,z+3.45,x+7.4,20.32,z+6.6)
                m.box("Vault/lock inset","brass_dark",x+4.45,20.32,z+4.55,x+5.15,20.55,z+5.55)
            m.anchor(f"cell_{idx}",x+4.8,18,z+4.63)
    # Armored corner gussets on the outer vault frame
    for gx in (10.3, 68.1):
        for gz in (13.0, 68.1):
            m.box("Vault/corner plate","copper",gx,18.4,gz,gx+1.6,19.1,gz+1.6)
            m.box("Vault/corner rivet","gold",gx+.45,19.1,gz+.45,gx+1.15,19.45,gz+1.15)
    # Monumental Art Déco Emerald Vault rear arch with sunburst cresting & riveted corner piers
    for x in (12,67):
        m.box("Vault/rear crown post","ebony",x-3.1,16,67.6,x+3.1,28.8,73.4,solid=True)
        m.box("Vault/rear pier inlay","walnut",x-2.4,17.2,67.1,x+2.4,26.8,73.8)
        for ry in (18.5, 22.0, 25.5):
            m.box("Vault/pier rib","brass",x-3.3,ry,67.3,x+3.3,ry+.6,73.6)
        lantern(m,"Vault/guard lamp",x,24.8,66.6,4.0,7.0,"mint")
    m.box("Vault/crown lower","obsidian",10.5,24.4,69.8,69.5,26.4,73.4,solid=True)
    m.box("Vault/crown","ebony",9.8,26.4,69.2,70.2,28.9,73.6,solid=True)
    m.box("Vault/crown trim","gold",9.4,28.9,68.8,70.6,29.9,74.0)
    # Stepped central vault pediment & Art Déco sunburst emblem
    m.box("Vault/pediment base","obsidian",24,29.9,69.4,56,31.0,73.4)
    m.box("Vault/pediment cap","gold",31,31.0,69.8,49,31.9,73.0)
    m.box("Vault/crest emerald","jade",37.2,26.2,68.5,42.8,29.4,69.3)
    m.box("Vault/crest core","mint",38.6,27.0,68.25,41.4,28.6,68.55)
    fan(m,"Vault/sunburst crest",40,26.8,68.65,18,4.6,"gold")
    for x in (20, 26, 54, 60):
        m.box("Vault/arch brace","copper",x-.75,20.5,70.2,x+.75,26.4,72.8)
        m.box("Vault/arch rivet","gold",x-.5,27.3,68.9,x+.5,28.1,69.3)
    with m.moving("revealed_gem",(4.6,19,40),"authorized safe cell",
                  "gem instanced only on an authorized safe cell",
                  [(0,0,0,0),(1,0,0,0)], preview=False):
        raster_disc(m,"Vault/gem base",4.6,18.4,40,1.4,0,.7,"jade",step=.5)
        for dy,radius,mat in ((.1,2.7,"jade"),(1.1,2.2,"mint"),(2.1,1.35,"mint"),(2.9,.65,"opal")):
            raster_disc(m,"Vault/reveal gem",4.6,19+dy,40,radius,0,1.0,mat,step=.45)
    m.seat(2,-1)
    return m


def limbo():
    m=Assembly("limbo","Astral Observatory",(5,3,4),(2,0,1))
    desk(m,"lake",SHIP,y=15,stations=((15,23),(40,24),(65,23)),trim="gold")
    m.box("Observatory/under beam","ebony",15,6.8,22.5,65,9.6,25.5,solid=True)
    m.box("Observatory/under rail","copper",16,7.9,22.1,64,8.6,25.9)
    pair_pillars(m,14,66,31,52,shade="lake",rib="gold")
    # Sculpted Art Déco observatory entablature, side finials & central astral spire
    for y0,y1,half,mat in ((51.2,53.8,30.5,"ebony"),(53.8,55.4,29.2,"gold"),(55.4,58.2,22.5,"lake"),
                          (58.2,60.4,15.5,"ebony"),(60.4,61.8,9.5,"copper"),(61.8,63.2,4.5,"brass")):
        m.box("Observatory/stepped arch",mat,40-half,y0,26.2,40+half,y1,36.8,solid=True)
    m.box("Observatory/astral spire","gold",39.1,61.5,30.6,40.9,63.95,32.4)
    for x in (14, 66):
        m.box("Observatory/finial plinth","ebony",x-2.6,55.4,28.4,x+2.6,57.8,33.6)
        m.box("Observatory/finial orb","copper",x-1.7,57.8,29.3,x+1.7,59.8,32.7)
        m.box("Observatory/finial tip","gold",x-.8,59.8,30.2,x+.8,62.4,31.8)
    for x0, x1 in ((17.5, 22.5), (57.5, 62.5)):
        m.box("Observatory/arch corbel","brass_dark",x0,47.5,28,x1,51.2,34)
    fan(m,"Observatory/zenith crest",40,57.4,25.6,24,5.4,"gold")
    for z, r1, r2, finish in ((21.4,13.3,12.4,"brass"),(28.2,11.6,10.8,"copper")):
        raster_disc(m,"Observatory/armillary meridian",40,36,z,r1,r2,.82,finish,axis="z",step=.9)
    raster_disc(m,"Observatory/armillary equatorial band",40,35.3,28.5,12.15,11.35,.8,"brass",step=.9)
    raster_disc(m,"Observatory/front scale ring",40,36,19.8,16.1,14.75,.72,"brass_dark",axis="z",step=.75)
    for value,angle in ((1,120),(2,84),(5,36),(10,0),(20,-36),(50,-84),(100,-120)):
        arc=radians(angle)
        x,y=40-15.45*sin(arc),36+15.45*cos(arc)
        m.box("Observatory/scale bezel","brass",x-2.05,y-.98,19.55,x+2.05,y+.98,19.95)
        m.box("Observatory/logarithmic scale",f"mark_dial_{value}",x-1.8,y-.77,19.35,x+1.8,y+.77,19.75)
    terraces(m,"Observatory/instrument base",40,25,((16,17.1,9.5,6.6,"porphyry"),
        (17.1,18.6,8.2,5.8,"brass"),(18.6,25.2,4.1,4.1,"walnut"),(25.2,28.5,2.1,2.1,"brass_dark")))
    # Solid mechanical tie-struts connecting dial plate, globe, armillary rings & front scale ring!
    m.box("Observatory/central axle","brass_dark",38.7,34.7,19.4,41.3,37.3,36.2)
    for sx, sy in ((25.2, 36.0), (54.8, 36.0), (40.0, 50.8), (40.0, 21.2)):
        m.box("Observatory/ring tie","brass_dark",sx-.65,sy-.65,19.8,sx+.65,sy+.65,35.4)
    raster_disc(m,"Observatory/dial plate",40,36,35,16.1,0,2.25,"lake",axis="z",step=1.25,solid=True)
    raster_disc(m,"Observatory/rear astrolabe ring",40,36,37.25,13.0,10.5,.6,"brass_dark",axis="z",step=1.0)
    raster_disc(m,"Observatory/rear hub",40,36,37.25,4.2,0,.8,"copper",axis="z",step=.75)
    raster_disc(m,"Observatory/dial trim",40,36,34,16.1,14.1,1.1,"gold",axis="z",step=1)
    for x,y in radial_points(40,36,13.1,24):
        m.box("Observatory/scale tick","ivory",x-.31,y-.46,34.45,x+.31,y+.46,35)
    for x,y in radial_points(40,36,15,8):
        m.box("Observatory/rim jewel","amber",x-.65,y-.65,33.15,x+.65,y+.65,34)
    for y,w in ((28,4),(30,6),(32,7.6),(35,8.3),(38,7.6),(41,6),(43,4)):
        raster_disc(m,"Observatory/astral globe",40,y,25,w,0,2.1,"lapis" if y%2==0 else "lake",
                    step=1,solid=True)
    raster_disc(m,"Observatory/equator",40,35.5,25,8.9,8.0,.68,"gold",step=1)
    raster_disc(m,"Observatory/meridian rib",40,36,24.5,8.7,8.0,.9,"brass",axis="z",step=1)
    raster_disc(m,"Observatory/pointer boss",40,36,18.9,1.8,0,1.0,"gold",axis="z",step=.55)
    with m.moving("pointer",(40,36,32.4),"authorized result","target scale angle derived from confirmed value",
                  [(0,0,0,0),(.83,0,0,70),(1,0,0,64)]):
        m.box("Observatory/counterweight","ruby",39.1,30.8,18.2,40.9,34.2,19.0)
        m.box("Observatory/tail stem","gold",39.55,34.0,18.3,40.45,36.2,19.0)
        m.box("Observatory/pointer","gold",39.3,36,18.25,40.7,47.4,18.95)
        m.box("Observatory/pointer glow","amber",39.65,37.2,18.05,40.35,46.8,18.3)
        m.box("Observatory/pointer tip","opal",39.55,46.8,18.0,40.45,50.2,18.95)
    console(m,27,53,3.5,13.5,finish="lake")
    m.seat(2,-1)
    return m


def crash():
    m=Assembly("crash","Royale Launch",(7,4,5),(3,0,2))
    desk(m,"lake",SHIP,y=13,stations=((22,22),(55,37),(88,33)),trim="copper")
    # Structural Art Déco under-deck beam tying pedestals cleanly together
    m.box("Launch/underframe beam","ebony",22,6.5,28,88,9.2,35,solid=True)
    m.box("Launch/underframe rail","copper",24,7.5,27.5,86,8.2,35.5)
    # Terraced launch pad with blast deflector trench & 4 hold-down clamp pylons
    for y,r,mat in ((14,17.2,"ebony"),(15.4,15.9,"copper"),(16.5,14.6,"obsidian"),(17.5,13.2,"brass_dark")):
        raster_disc(m,"Launch/terraced pad",37,y,34,r,0,1.2,mat,step=1.25,solid=True)
    raster_disc(m,"Launch/pad ring",37,17.6,34,13.3,11.6,.65,"gold",step=1.0)
    raster_disc(m,"Launch/blast pit",37,17.6,34,7.2,0,.55,"obsidian",step=1.0)
    for angle_i in range(4):
        ang = radians(angle_i * 90 + 45)
        px, pz = 37 + 10.6 * sin(ang), 34 - 10.6 * cos(ang)
        m.box("Launch/holddown foot","ebony",px-1.4,18.0,pz-1.4,px+1.4,20.2,pz+1.4)
        m.box("Launch/holddown clamp","copper",px-1.0,20.2,pz-1.0,px+1.0,22.2,pz+1.0)
        m.box("Launch/holddown tip","gold",px-.55,22.2,pz-.55,px+.55,23.0,pz+.55)
    for bx in (33.5, 37.0, 40.5):
        m.box("Launch/blast grate","copper",bx-.32,18.1,28.5,bx+.32,18.42,39.5)
    # Reticulated launch gantry tower
    for x in (61,82):
        for z in (34,49):
            m.box("Gantry/track column","ebony",x-1.6,13,z-1.6,x+1.6,75.5,z+1.6,solid=True)
            m.box("Gantry/rail lining","copper",x-2.05,14,z-1.1,x-1.55,74,z+1.1)
            m.box("Gantry/rear lining","brass_dark",x+1.55,14,z-1.1,x+1.95,74,z+1.1)
    for y in (23,35,47,59,71):
        for z in (34,49):
            m.box("Gantry/lintel","brass_dark",59,y,z-1,84,y+1.6,z+1,solid=True)
        for x in (61,82):
            m.box("Gantry/tie","brass",x-1,y,33,x+1,y+1,50)
        for step in range(8):
            xx=61+step*2.5
            xx2=83-step*2.5
            m.box("Gantry/diagonal brace","copper",xx,y-1.2*step+1,49.9,xx+2.5,y-1.2*step+2.35,50.6)
            m.box("Gantry/diagonal brace","copper",xx2-2.5,y-1.2*step+1,33.4,xx2,y-1.2*step+2.35,34.1)
    # Sculpted Art Déco tower observatory crown, parapet, winch house, crane boom & aviation beacon
    m.box("Gantry/top deck","ebony",57.8,73.5,31.2,85.2,75.4,51.8,solid=True)
    m.box("Gantry/top rim","brass",57.2,75.4,30.6,85.8,76.3,52.4)
    frame(m,"Gantry/parapet","copper",58.2,76.3,31.6,84.8,51.4,.9,1.25)
    m.box("Gantry/winch house","ebony",63.5,76.3,35.5,79.5,78.5,47.5,solid=True)
    m.box("Gantry/winch cap","gold",65.5,78.5,37.0,77.5,79.25,46.0)
    m.box("Gantry/beacon mast","copper",70.8,78.5,40.8,72.2,79.5,42.2)
    m.box("Gantry/beacon lamp","amber",70.3,79.1,40.3,72.7,79.98,42.7)
    # Cantilever service crane extending toward rocket guide spine
    m.box("Gantry/crane boom","brass_dark",50.5,76.4,39.8,64.0,77.8,42.4)
    m.box("Gantry/crane top rail","copper",51.2,77.8,40.3,63.5,78.55,41.9)
    m.box("Gantry/crane trolley","gold",51.8,74.8,40.2,54.6,76.4,42.0)
    # Guide spine & graduated altitude markers
    m.box("Gantry/guide spine","ebony",49.8,18,37,52.7,74,40,solid=True)
    m.box("Gantry/guide rail","copper",49.1,18.5,37.8,49.8,74,39.2)
    for y in (22,28,34,40,46,52,58,64,70):
        m.box("Gantry/scale marker","ivory",48.0,y,37.95,49.15,y+.52,39.05)
    for y in (20,33,52,70):
        m.box("Gantry/guide cantilever","brass_dark",51,y,37.5,62,y+1.2,39.2,solid=True)
    # Articulated umbilical gantry arm with hinge drum & copper fuel conduits
    m.box("Gantry/arm hinge","brass",51.5,39.4,35.6,55.2,43.8,41.4)
    m.box("Gantry/launch cradle","ebony",45.4,40.2,36.2,60.2,42.0,40.8,solid=True)
    m.box("Gantry/launch cradle inset","copper",43.4,42.0,37.0,59.4,43.2,40.0)
    m.box("Gantry/conduit upper","gold",44.2,43.2,37.7,59.0,43.75,38.4)
    m.box("Gantry/conduit lower","brass",44.2,39.55,38.6,59.0,40.2,39.3)
    m.box("Gantry/dock collar","nickel",43.0,40.0,36.4,44.2,43.4,40.6)
    # Sculpted Art Déco Rocket (4 swept delta fins, flared engine bell, riveted hull, spire)
    pivot=(37,17.8,34)
    with m.moving("rocket",pivot,"authorized flight and stop","bounded height from server snapshot",
                  [(0,0,0,0),(.44,0,12,0),(1,0,26,0)], transform="position"):
        # Flared nozzle + glowing thruster throat
        raster_disc(m,"Rocket/nozzle skirt",37,18.0,34,4.9,3.2,1.6,"obsidian",step=.75)
        raster_disc(m,"Rocket/thruster glow",37,18.2,34,3.1,0,1.2,"amber",step=.75)
        raster_disc(m,"Rocket/nozzle collar",37,19.6,34,4.1,0,1.1,"brass_dark",step=.75)
        for y,h,r,mat in ((20.7,2.5,5.9,"copper"),(23.2,14.2,6.35,"ivory"),
                          (37.4,2.8,5.3,"ivory"),(40.2,2.8,4.15,"ruby"),(43.0,2.6,3.0,"ruby"),
                          (45.6,2.2,1.95,"copper"),(47.8,1.8,1.05,"gold"),(49.6,2.2,.52,"gold")):
            raster_disc(m,"Rocket/stepped fuselage",37,y,34,r,0,h,mat,step=.8)
        # 4 swept Art Déco delta fins (both X and Z axes!) with copper trim
        for sign in (-1, 1):
            for j in range(4):
                reach = 5.4 + (3 - j) * 1.15
                y0 = 18.8 + j * 2.3
                m.box("Rocket/fin x","ruby",
                      37 + sign * (4.8) if sign > 0 else 37 - reach, y0, 33.1,
                      37 + reach if sign > 0 else 37 - 4.8, y0 + 2.35, 34.9)
                m.box("Rocket/fin z","ruby",
                      36.1, y0, 34 + (4.8 if sign > 0 else -reach),
                      37.9, y0 + 2.35, 34 + (reach if sign > 0 else -4.8))
            # Fin tip stabilizers
            m.box("Rocket/fin pod x","copper",37+sign*8.5-.65,18.2,33.25,37+sign*8.5+.65,22.4,34.75)
            m.box("Rocket/fin pod z","copper",36.25,18.2,34+sign*8.5-.65,37.75,22.4,34+sign*8.5+.65)
        # Fuselage vertical brass ribs & riveted equatorial collars
        for rx, rz in radial_points(37, 34, 6.25, 4):
            m.box("Rocket/fuselage stringer","brass",rx-.35,23.5,rz-.35,rx+.35,36.8,rz+.35)
        raster_disc(m,"Rocket/porthole",37,32.2,27.05,3.25,0,1.05,"brass_dark",axis="z",step=.6)
        raster_disc(m,"Rocket/porthole bezel",37,32.2,26.8,2.8,2.1,.45,"gold",axis="z",step=.5)
        raster_disc(m,"Rocket/porthole glazing",37,32.2,26.6,2.1,0,.5,"lapis",axis="z",step=.5)
        m.box("Rocket/porthole glint","opal",35.7,32.8,26.48,36.6,33.6,26.65)
        raster_disc(m,"Rocket/cast thrust collar",37,24.2,34,6.58,6.0,.75,"nickel",step=.8)
        raster_disc(m,"Rocket/equatorial flange",37,36.6,34,6.58,6.0,.72,"copper",step=.8)
    console(m,72,101,8,23,finish="lake")
    # Grounded Countdown / Telemetry Board (anchored to deck AND gantry — zero floating!)
    for sx in (89.5, 100.5):
        m.box("Countdown/support foot","ebony",sx-2.2,14.0,42.8,sx+2.2,15.8,47.4,solid=True)
        m.box("Countdown/support collar","copper",sx-1.7,15.8,43.3,sx+1.7,17.2,46.9)
        m.box("Countdown/support pier","ebony",sx-1.35,17.2,43.6,sx+1.35,26.2,46.6,solid=True)
        m.box("Countdown/support flute","brass",sx-.35,17.5,43.25,sx+.35,25.8,43.7)
    # Structural tie-struts connecting telemetry board directly into gantry tower
    for ty in (30.5, 48.5):
        m.box("Countdown/gantry strut","ebony",82.0,ty,43.6,86.2,ty+2.2,46.8,solid=True)
        m.box("Countdown/strut collar","copper",82.6,ty-.3,43.3,85.6,ty+2.5,47.1)
    m.box("Countdown/large instrument housing","ebony",86,26,42,105,56,45.9,solid=True)
    m.box("Countdown/crown base","brass",85.5,56.0,41.6,105.5,57.1,47.95)
    m.box("Countdown/crown cap","ebony",88.0,57.1,42.4,103.0,58.6,47.5)
    m.box("Countdown/crown lamp","amber",93.5,58.6,43.6,97.5,59.7,46.6)
    panel(m,"Countdown/dial mounting",86.8,104.2,27,55,42,"lake","copper")
    panel(m,"Countdown/rear service panel",87.2,103.8,27.5,54.5,45.9,"walnut","brass_dark",back=True)
    # Graduated altitude ladder bars on telemetry face
    for idx, y in enumerate((30,34.5,39,43.5,48,52)):
        m.box("Countdown/status rail","brass",88.6,y,39.55,90.2,y+.8,40.25)
        m.box("Countdown/status rail","brass",100.8,y,39.55,102.4,y+.8,40.25)
        bar_w = 2.6 + idx * 1.15
        bar_mat = "mint" if idx < 3 else ("amber" if idx < 5 else "ruby")
        m.box("Countdown/tier bar",bar_mat,95.5-bar_w/2,y+.1,39.65,95.5+bar_w/2,y+.75,40.25)
    m.anchor("telemetry",95.5,40,39.5)
    for x in (20,53):
        lantern(m,"Launch/deck marker",x,14,15,4,7)
    m.seat(5,-1)
    return m


def expansion_games():
    return [coin_flip(),hilo(),chuck(),red_dog(),fan_tan(),andar_bahar(),boule(),stud(),
            mines(),limbo(),crash(),omaha()]
