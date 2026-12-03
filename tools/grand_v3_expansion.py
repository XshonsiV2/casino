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
    m.box("Console/cast body",finish,x0,1,z0,x1,15,z1,solid=True)
    m.box("Console/footing","ebony",x0-.5,0,z0-.5,x1+.5,1,z1+.5,solid=True)
    m.box("Console/edge","brass",x0-.35,15,z0-.35,x1+.35,15.65,z1+.35)
    m.box("Console/top","brass_dark",x0,15.65,z0,x1,16.5,z1)
    m.box("Console/readout",display,x0+2.5,16.5,z0+2,x1-2.5,17,z1-3)
    panel(m,"Console/front",x0+1,x1-1,3,13,z0,finish)
    for x,mat in ((x0+3,"ivory"),((x0+x1)/2,"amber"),(x1-3,"jade")):
        raster_disc(m,"Console/key",x,16.5,z1-1.65,.94,0,.5,mat,step=.42)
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
    for y0,y1,w,mat in ((55,57,24,"ebony"),(57,59,23,"copper"),
                         (59,61,18,"walnut"),(61,62.5,13,"brass"),(62.5,64,7,"gold")):
        m.box("Mint/spandrel",mat,32-w,y0,19,32+w,y1,34,solid=True)
    fan(m,"Mint/crest",32,58.6,18.65,22,3.6,"copper")
    for x in (12,52):
        lantern(m,"Mint/post lantern",x,41,20,4.1,7.5)
    for x0,x1 in ((15.3,19),(45,48.7)):
        m.box("Mint/axle bearings","brass_dark",x0,31,24,x1,37,29,solid=True)
    for x in (12,52):
        raster_disc(m,"Mint/bearing inspection dial",x,34,21.45,5.4,0,1.2,"brass_dark",axis="z",step=.6)
        raster_disc(m,"Mint/inspection dial ring",x,34,20.9,4.2,3.15,.56,"nickel",axis="z",step=.5)
        raster_disc(m,"Mint/dial hub",x,34,20.5,1.7,0,.42,"copper",axis="z",step=.5)
        m.box("Mint/counterweight guide","obsidian",x-2,10,27.5,x+2,27,31.4)
        m.box("Mint/counterweight","brass",x-2.2,13.5,27.25,x+2.2,19,31.7)
    with m.moving("coin",(32,34,26.5),"confirmed flip","authorized front/back face",
                  [(0,0,0,0),(.46,0,230,0),(1,0,360,0)]):
        raster_disc(m,"Coin/milled edge",32,34,24.5,13,0,4,"brass_dark",axis="z",step=1)
        raster_disc(m,"Coin/crown face",32,34,24,12,0,.5,"gold",axis="z",step=1)
        raster_disc(m,"Coin/crown bezel",32,34,23.5,12,10,.5,"copper",axis="z",step=1)
        raster_disc(m,"Coin/sun face",32,34,28.5,12,0,.5,"copper",axis="z",step=1)
        raster_disc(m,"Coin/sun bezel",32,34,29,12,10,.5,"gold",axis="z",step=1)
        fan(m,"Coin/raised crown",32,31,23.15,15,7,"brass_dark")
        raster_disc(m,"Coin/raised sun",32,34,29,5,0,.68,"gold",axis="z",step=1)
        for x,z in radial_points(32,34,8,12):
            m.box("Coin/sun rays","gold",x-.46,z-.46,29,x+.46,z+.46,29.65)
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
        m.box("Duel/backplate","lake",x-5.8,24,32,x+5.8,31.5,36.6,solid=True)
        panel(m,"Duel/frame",x-5.1,x+5.1,25,31.3,32,"lake","gold")
        mark = "mark_higher" if i == 0 else "mark_lower"
        m.box("Duel/enamel escutcheon",mark,x-4.7,26.45,29.75,x+4.7,30.5,30.2)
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
    m.box("Suspension/bridge","ebony",11,54,23,69,56,33,solid=True)
    m.box("Suspension/bridge inlay","brass",10,56,22,70,57.25,34)
    m.box("Suspension/bridge crest","walnut",26,57.25,23,54,61,33,solid=True)
    fan(m,"Suspension/crest",40,59,23,19,5,"gold")
    for x0,x1 in ((19,26),(54,61)):
        m.box("Suspension/bearing","brass_dark",x0,33,24,x1,37,31,solid=True)
    for x in (22,58):
        raster_disc(m,"Suspension/bearing flange",x,35,23.25,4,2.4,.76,"copper",axis="z",step=.5)
        raster_disc(m,"Suspension/axle head",x,35,22.75,1.75,0,.5,"nickel",axis="z",step=.5)
    pivot=(40,35,28)
    with m.moving("cage",pivot,"confirmed dice roll","cage rotation",
                  [(0,0,0,0),(.3,-27,0,0),(.62,33,0,0),(1,0,0,0)]):
        for y,out in ((20,9.8),(25,12.4),(47,12.4),(50,9.8)):
            raster_disc(m,"Cage/forged hoops",40,y,28,out,out-1.25,1.25,"gold",step=.75)
        inner = list(radial_points(40,28,8.6,16))
        for i,(x,z) in enumerate(radial_points(40,28,11.75,16)):
            m.box("Cage/upright","brass",x-.42,25,z-.42,x+.42,47.5,z+.42)
            xx,zz=inner[i]
            m.box("Cage/foot finial","brass_dark",xx-.7,20.9,zz-.7,xx+.7,25.2,zz+.7)
            m.box("Cage/top finial","brass_dark",xx-.7,47.9,zz-.7,xx+.7,51.1,zz+.7)
            if i % 2 == 0:
                m.box("Cage/laminated splint","copper",x-.66,31,z-.66,x+.66,39,z+.66)
        raster_disc(m,"Cage/collection pan",40,20.4,28,8.7,0,1.2,"brass_dark",step=1)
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
        for j in range(4):
            m.box("Range/terraces","copper",x-4.5,20+j*.85,17.8+j*1.45,
                  x+4.5,20.25+j*.85,19.3+j*1.45)
        m.box("Range/card pocket","burgundy",x-3.8,23.1,22,x+3.8,24.1,27.6)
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
        stud_line(m,"Counting/engraved selector",x-1.25,19,13,i,.83,r=.3)
        m.anchor(f"sector_{i}",x,19.22,14)
    for dx in (-12,12):
        tray(m,"Counting/bead sluice",39.5+dx-5,39.5+dx+5,23,34,18,trim="gold",inlay="lake")
        for i in range(1,4):
            m.box("Counting/channel divider","brass_dark",39.5+dx-4.3+i*2.15,18.85,24,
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
    m.box("Screen/jade panel","jade",21.6,22,37.9,57.4,27,39.1,solid=True)
    m.box("Screen/lattice cap","gold",19,29,36.5,60,30,40.5)
    for x in range(24,59,5):
        m.box("Screen/lattice","brass_dark",x,20,37.45,x+.65,29,38)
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
        if side == "andar":
            fan(m,"Andar/crest",x,25,31,12,4.6,"gold")
            m.box("Andar/lanes keystone","jade",x-1.1,19.2,25.6,x+1.1,20.65,30.2)
        else:
            for span,y in ((11,24.5),(7.8,25.9),(4.6,27.3),(1.5,28.7)):
                m.box("Bahar/stepped diamond","copper",x-span/2,y,30.6,x+span/2,y+1.4,31.35)
            for dx in (-3,3):
                m.box("Bahar/double keystone","ruby",x+dx-.75,19.2,25.6,x+dx+.75,20.65,30.2)
        with m.moving(f"{side}_deal",(48,21,26),"authorized alternating deal","recipient-visible history only",DEAL):
            reference_card(m,f"{side}/deal",(48,21,26))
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
        reference_card(m,"Dealer/public card",(48,20.9,29))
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
    for row in range(3):
        for col in range(3):
            i=1+row*3+col
            x,z=57+9.2*col,26+9*row
            tray(m,"Select/raised tile",x,x+8.2,z,z+7.6,20,trim="copper",inlay=pockets[i])
            m.anchor(f"selection_{i}",x+4.1,21.3,z+3.8)
            m.box("Select/numeral",f"mark_boule_{i}",x+2,20.86,z+1.75,x+6.2,20.99,z+5.85)
    for x in (18,39):
        m.box("Wheel crown/newel","walnut",x-2,20,58,x+2,39,63,solid=True)
        lantern(m,"Wheel crown/lantern",x,39,61,4.8,9)
    m.box("Wheel crown/lintel","brass_dark",16,35,58,41,37,63,solid=True)
    fan(m,"Wheel crown/crest",28.5,36.8,58,19,7,"copper")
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
                m.box("Vault/clad lid","jade",x+.56,19.14,z+.56,x+9.04,19.7,z+8.52)
                m.box("Vault/rim cap","brass",x+1.5,19.7,z+1.5,x+8.1,19.96,z+7.2)
                m.box("Vault/pull","walnut_end",x+2.6,19.96,z+1.8,x+7,20.3,z+3)
                m.box("Vault/neutral escutcheon","jade",x+2.35,19.96,z+3.55,x+7.25,20.24,z+6.55)
                m.box("Vault/lock inset","brass_dark",x+4.5,20.24,z+4.6,x+5.1,20.44,z+5.5)
            m.anchor(f"cell_{idx}",x+4.8,18,z+4.63)
    # A neutral, empty display cabinet receives only the authorized reveal asset.
    for x in (12,67):
        m.box("Vault/rear crown post","walnut",x-2.7,16,68,x+2.7,29,73,solid=True)
        lantern(m,"Vault/guard lamp",x,25,67,4,7,"mint")
    m.box("Vault/crown","ebony",10,27,70,69.5,29.1,73,solid=True)
    m.box("Vault/crown trim","gold",9.7,29.1,69.6,70,30.2,73.4)
    with m.moving("revealed_gem",(4.6,19,40),"authorized safe cell",
                  "gem instanced only on an authorized safe cell",
                  [(0,0,0,0),(1,0,0,0)], preview=False):
        for dy,radius in ((0,2.5),(1,2),(2,1)):
            raster_disc(m,"Vault/reveal gem",4.6,19+dy,40,radius,0,1,"mint",step=.5)
    m.seat(2,-1)
    return m


def limbo():
    m=Assembly("limbo","Astral Observatory",(5,3,4),(2,0,1))
    desk(m,"lake",SHIP,y=15,stations=((15,23),(40,24),(65,23)),trim="gold")
    pair_pillars(m,14,66,31,52,shade="lake",rib="gold")
    for y0,y1,half,mat in ((51,54,30,"ebony"),(54,56,28,"gold"),(56,59,22,"lake"),
                          (59,62,15,"walnut"),(62,64,7,"brass")):
        m.box("Observatory/stepped arch",mat,40-half,y0,26,40+half,y1,37,solid=True)
    fan(m,"Observatory/zenith crest",40,58,25.6,23,4.8,"gold")
    for z, r1, r2, finish in ((21.4,13.2,12.45,"brass"),(28.2,11.5,10.85,"copper")):
        raster_disc(m,"Observatory/armillary meridian",40,36,z,r1,r2,.78,finish,axis="z",step=.9)
    raster_disc(m,"Observatory/armillary equatorial band",40,35.3,28.5,12.15,11.35,.76,"brass",step=.9)
    raster_disc(m,"Observatory/front scale ring",40,36,19.8,16,14.8,.68,"brass_dark",axis="z",step=.75)
    for value,angle in ((1,120),(2,84),(5,36),(10,0),(20,-36),(50,-84),(100,-120)):
        arc=radians(angle)
        x,y=40-15.45*sin(arc),36+15.45*cos(arc)
        m.box("Observatory/logarithmic scale",f"mark_dial_{value}",x-1.8,y-.77,19.4,x+1.8,y+.77,19.81)
    terraces(m,"Observatory/instrument base",40,25,((16,17.1,9,6.3,"porphyry"),
        (17.1,18.6,8,5.6,"brass"),(18.6,24.8,4.1,4.1,"walnut")))
    raster_disc(m,"Observatory/dial plate",40,36,35,16,0,2.25,"lake",axis="z",step=1.25,solid=True)
    raster_disc(m,"Observatory/dial trim",40,36,34,16,14.2,1.1,"gold",axis="z",step=1)
    for x,y in radial_points(40,36,13.1,24):
        m.box("Observatory/scale tick","ivory",x-.31,y-.46,34.48,x+.31,y+.46,35)
    for x,y in radial_points(40,36,15,8):
        m.box("Observatory/rim jewel","amber",x-.63,y-.65,33.2,x+.63,y+.65,34)
    for y,w in ((28,4),(30,6),(32,7.6),(35,8.3),(38,7.6),(41,6),(43,4)):
        raster_disc(m,"Observatory/astral globe",40,y,25,w,0,2.1,"lapis" if y%2==0 else "lake",
                    step=1,solid=True)
    raster_disc(m,"Observatory/equator",40,35.5,25,8.8,8,.6,"brass",step=1)
    raster_disc(m,"Observatory/pointer boss",40,36,19.05,1.52,0,.8,"brass_dark",axis="z",step=.55)
    with m.moving("pointer",(40,36,32.4),"authorized result","target scale angle derived from confirmed value",
                  [(0,0,0,0),(.83,0,0,70),(1,0,0,64)]):
        m.box("Observatory/pointer","gold",39.55,36,18.45,40.45,47,19.02)
        m.box("Observatory/pointer tip","ivory",39.72,46.6,18.25,40.28,49.2,19.05)
    console(m,27,53,3.5,13.5,finish="lake")
    m.seat(2,-1)
    return m


def crash():
    m=Assembly("crash","Royale Launch",(7,4,5),(3,0,2))
    desk(m,"lake",SHIP,y=13,stations=((22,22),(55,37),(88,33)),trim="copper")
    for y,r,mat in ((14,17,"ebony"),(15.5,15.7,"copper"),(16.6,14.5,"obsidian"),(17.6,13.2,"gold")):
        raster_disc(m,"Launch/terraced pad",37,y,34,r,0,1.2,mat,step=1.25,solid=True)
    for x in (61,82):
        for z in (34,49):
            m.box("Gantry/track column","ebony",x-1.6,13,z-1.6,x+1.6,76,z+1.6,solid=True)
            m.box("Gantry/rail lining","copper",x-2.05,14,z-1.1,x-1.55,73,z+1.1)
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
    m.box("Gantry/top platform","ebony",58,76,31,85,78,52,solid=True)
    m.box("Gantry/top rim","brass",57.5,78,30,85.5,79.5,53)
    m.box("Gantry/guide spine","ebony",49.8,18,37,52.7,74,40,solid=True)
    m.box("Gantry/guide rail","copper",49.1,18.5,37.8,49.8,74,39.2)
    for y in (22,28,34,40,46,52,58,64,70):
        m.box("Gantry/scale marker","ivory",48.15,y,38.05,49.15,y+.46,38.95)
    for y in (20,33,52,70):
        m.box("Gantry/guide cantilever","brass_dark",51,y,37.5,62,y+1.2,39.2,solid=True)
    m.box("Gantry/launch cradle","walnut",46.8,40,36,60,42,41,solid=True)
    m.box("Gantry/launch cradle inset","copper",43.8,42,37,59,43.25,40)
    pivot=(37,17.8,34)
    with m.moving("rocket",pivot,"authorized flight and stop","bounded height from server snapshot",
                  [(0,0,0,0),(.44,0,12,0),(1,0,26,0)], transform="position"):
        for y,h,r,mat in ((18,2,4.2,"obsidian"),(20,3,5.9,"copper"),(23,14,6.4,"ivory"),
                          (37,3,5.2,"ivory"),(40,3,4,"ruby"),(43,3,2.9,"ruby"),
                          (46,2,1.9,"copper"),(48,2,1,"gold")):
            raster_disc(m,"Rocket/stepped fuselage",37,y,34,r,0,h,mat,step=.8)
        for x in (30.4,43.6):
            for j in range(4):
                m.box("Rocket/control fin","ruby",x-2.5+j*.31,19+j*2,32.7,
                      x+2.5-j*.31,21+j*2,35.3)
        raster_disc(m,"Rocket/porthole",37,32,27.13,3.15,0,.95,"brass_dark",axis="z",step=.6)
        raster_disc(m,"Rocket/porthole glazing",37,32,26.66,2.1,0,.47,"lapis",axis="z",step=.5)
        raster_disc(m,"Rocket/cast thrust collar",37,24,34,6.53,6.06,.6,"nickel",step=.8)
        raster_disc(m,"Rocket/equatorial flange",37,36.4,34,6.53,6.06,.56,"copper",step=.8)
    console(m,72,101,8,23,finish="lake")
    m.box("Countdown/large instrument housing","ebony",86,26,42,105,56,48,solid=True)
    panel(m,"Countdown/dial mounting",86.8,104.2,27,55,42,"lake","copper")
    for y in (30,35,40,45,50):
        m.box("Countdown/status rail","brass",89,y,39.55,90.4,y+.7,40.15)
        m.box("Countdown/status rail","brass",100.6,y,39.55,102,y+.7,40.15)
    m.anchor("telemetry",95.5,40,39.5)
    for x in (20,53):
        lantern(m,"Launch/deck marker",x,14,15,4,7)
    m.seat(5,-1)
    return m


def expansion_games():
    return [coin_flip(),hilo(),chuck(),red_dog(),fan_tan(),andar_bahar(),boule(),stud(),
            mines(),limbo(),crash(),omaha()]
