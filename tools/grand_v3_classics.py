"""The five existing games in their Grand V3 footprints."""

import re
from math import cos, pi, sin
from pathlib import Path

from grand_v3_geometry import (
    Assembly, OVAL, SEMICIRCLE, SHIP, desk, fan, frame, lantern, panel, pedestal,
    radial_points, raster_disc, terraces, tray,
)

ROOT = Path(__file__).resolve().parents[1]
ENGINE = ROOT / "src/main/java/com/xshonsi/cobbleroyale/game/roulette"


def slot_cabinet():
    m = Assembly("slots", "Royale Three-Reel", (2, 2, 3), (0, 0, 0), legacy=("slots",))
    for x0, x1, z0, z1, y0, y1, mat in (
        (1,31,1,31,0,1.2,"ebony"), (1.6,30.4,1.6,30.4,1.2,2.5,"brass"),
        (2.5,29.5,2.8,30,2.5,14.5,"walnut"), (2.5,28,15,29.5,14.5,40.5,"walnut"),
        (2,28.5,8.5,29.5,39,41.5,"ebony"), (2.5,28,8,29,41.5,42.4,"brass"),
        (4.75,26,9.5,27.5,42.4,45,"burgundy"), (7,23.75,12,25,45,46.7,"walnut"),
        (12,18.5,14,23,46.7,48,"gold"),
    ):
        m.box("Cabinet/stepped shell", mat, x0,y0,z0,x1,y1,z1, solid=True)
    for x in (4,23.75):
        m.box("Reel chamber/jamb", "walnut", x,14.5,7,x+3,39,17, solid=True)
        m.box("Reel chamber/reed", "brass", x+1,15,6.4,x+1.5,38.7,7)
        lantern(m, "Marquee/lantern", x+1.5,31,9,2.8,7.2)
        for y, width, material in ((15.2,3.9,"copper"),(19.1,3.4,"brass_dark"),(30.9,3.9,"copper")):
            m.box("Reel chamber/cast collar",material,x+1.5-width/2,y,6,x+1.5+width/2,y+1.12,8)
    m.box("Reel chamber/hood", "walnut", 7,32,7,24,39,17, solid=True)
    panel(m,"Marquee/crest frame",7.5,23,33,38.7,7,"burgundy")
    m.box("Marquee/recessed enamel","mark_marquee",8.25,34.65,4.18,22.25,38.3,4.7)
    m.box("Marquee/pediment","walnut_end",7.5,39.1,6.8,23,40.75,10)
    fan(m,"Marquee/sunburst",15.25,40.95,7.25,11,3.1)
    m.box("Reel chamber/shadow", "obsidian", 7,19,14,24,32,15)
    for x in (7,12.4,17.8,23.2):
        m.box("Reel chamber/slat", "brass_dark", x,19,9,x+.55,31.5,14)
    for i, x in enumerate((9.9,15.3,20.7), 1):
        with m.moving(f"reel_{i}", (x,25.5,13), "spin phase", "reel rotation from packed visual grid",
                      [(0,0,0,0),(.42,-150,0,0),(1,-360,0,0)]):
            for y0,y1,z0,z1,mat in (
                (21.1,29.9,10.8,15.2,"ivory"), (20.3,30.7,11.6,14.5,"brass_dark"),
                (19.8,31.2,12,14,"brass"), (22,29,10,10.8,"ivory"),
            ):
                m.box("Reel drum",mat,x-2.1,y0,z0,x+2.1,y1,z1)
            for y in (23.45,27):
                m.box("Inter-row seam","brass_dark",x-2.1,y,9.94,x+2.1,y+.18,10)
            for y in (22.67,24.62,28.01):
                m.box("Reel/porcelain panel","ivory",x-1.78,y,9.93,x+1.78,y+.61,10)
            for dx in (-2.08,1.85):
                m.box("Reel/machined rim","brass",x+dx,21.12,10.65,x+dx+.23,29.88,11.35)
        m.anchor(f"reel_{i}_window",x,25.5,10)
    m.box("Deck/console","walnut",3.5,14.4,3,26.5,17,15,solid=True)
    m.box("Deck/wrist rest","brass",3.5,16.4,3,26.5,17.4,4.3)
    tray(m,"Deck/return tray",8,22,3.5,8.6,17)
    for x, mat in ((8.3,"ruby"),(12.9,"amber"),(17.5,"jade"),(22.1,"ivory")):
        raster_disc(m,"Deck/mechanical key",x,17,11.8,1.6,0,.9,mat,step=.5)
    panel(m,"Cabinet/front door",5.5,26.4,3,13.8,2.8)
    tray(m,"Cabinet/coin return",9,22,1.6,5.6,3.5,trim="copper",inlay="obsidian")
    m.box("Cabinet/lower rebate","ebony",9.5,3.7,1.35,21.5,7.5,3.05)
    m.box("Cabinet/return mouth","brass_dark",11,4.25,1.05,20,6.9,1.36)
    m.box("Cabinet/service handle","gold",14.2,8.6,1.38,17.8,9.15,2.25)
    for z in (18,22,26):
        m.box("Cabinet/vent","ebony",27.75,19,z,28.2,31.8,z+.85)
        m.box("Cabinet/vent lining","brass_dark",28.18,20,z+.2,28.4,31,z+.6)
    m.box("Lever/bracket","brass_dark",27.8,19,10,31.5,23,15,solid=True)
    with m.moving("lever",(29.4,21,12.5),"confirmed spin","lever rotation",
                  [(0,0,0,0),(.26,-52,0,0),(.5,-48,0,0),(1,0,0,0)]):
        m.box("Lever/shaft","brass",28.9,21,12,29.9,33,13)
        m.box("Lever/knob","ruby",27.7,32.5,10.8,31.15,35.9,14.25)
        m.box("Lever/cap","gold",28.2,35.9,11.3,30.65,36.3,13.75)
    m.anchor("controls",15,17.5,10)
    m.seat(0,-1)
    return m


def card_station(m, name, x, z, y, count, *, step=4.8, bw=4.3, depth=5.8):
    x0 = x-(count-1)*step/2
    for i in range(count):
        cx = x0+i*step
        frame(m, name+"/inset", "brass_dark", cx-bw/2, y, z-depth/2,
              cx+bw/2, z+depth/2, .34, .29)
        m.box(name+"/card landing","obsidian",cx-bw/2+.34,y,z-depth/2+.34,
              cx+bw/2-.34,y+.12,z+depth/2-.34)
        m.anchor(f"{name}_{i+1}",cx,y+.42,z)


def shoe(m, x, z, y, trim="brass"):
    tray(m,"Dealer/shoe",x-4.8,x+4.8,z-3.75,z+3.75,y,trim=trim)
    for i in range(3):
        m.box("Dealer/shoe stepped hood","walnut",x-4.7+i*.35,y+.7+i*.85,z+.1+i*.52,
              x+4.7-i*.35,y+1.55+i*.85,z+3.6)
    for j in range(3):
        m.box("Dealer/deck","card_back" if j==2 else "ivory", x-3.2,y+.7+j*.32,z-2.45,
              x+3.2,y+1.02+j*.32,z+.7)
    m.anchor("deck",x,y+1.8,z-1)


def reference_card(m, name, pivot, *, vertical=False):
    x,y,z = pivot
    if vertical:
        m.box(name+"/back","card_back",x-3.2,y,z,x+3.2,y+8,z+.48)
        m.box(name+"/blank face","ivory",x-3.2,y,z-.22,x+3.2,y+8,z)
    else:
        m.box(name+"/back","card_back",x-1.6,y,z-2.3,x+1.6,y+.25,z+2.3)
        m.box(name+"/edge","ivory",x-1.6,y-.15,z-2.3,x+1.6,y,z+2.3)


def blackjack():
    m = Assembly("blackjack","Emerald Salon",(5,3,2),(2,0,1),legacy=("blackjack",))
    desk(m,"felt",SEMICIRCLE,y=20,stations=((15,24),(40,25),(65,24)),trim="gold")
    # The dealer side is straight; the scalloped player front carries five upholstered bolsters.
    for x0,x1,z in ((14,24,8.3),(25,34,5.1),(35,45,3.3),(46,55,5.1),(56,66,8.3)):
        m.box("Salon/bolster shell","walnut_end",x0,16.65,z,x1,19.7,z+2)
        m.box("Salon/velvet bolster","oxblood",x0+.7,19.45,z+.25,x1-.7,21.7,z+2.35)
        m.box("Salon/satin piping","gold",x0+.55,20.05,z+.02,x1-.55,20.35,z+.28)
    terraces(m,"Salon/dealer plinth",40,28,((0,1.1,13,6,"ebony"),(1.1,2,12,5.5,"gold"),
           (2,10,10,4.5,"walnut"),(10,14.8,11,5,"marble")))
    card_station(m,"dealer",40,30,21,5)
    shoe(m,61,35.5,21,trim="gold")
    tray(m,"Dealer/inlaid chip bank",14,33,36,42,21,trim="gold")
    tray(m,"Dealer/discard housing",69,75,33.5,41.3,21,trim="brass_dark",inlay="obsidian")
    for y in (21.82,22.07,22.32):
        m.box("Dealer/discard stack","ivory",70, y,35.5,73.9,y+.18,39.5)
    for i,x in enumerate((13,26,40,54,67)):
        z=(22,16.7,14.6,16.7,22)[i]
        card_station(m,f"seat_{i+1}_hand",x,z,21,2,step=4.7,bw=4.15)
        raster_disc(m,"Playfield/wager rosette",x,21,z-5,2.45,1.7,.35,"gold",step=.55)
        m.seat(i,-1)
    m.seat(-1,1,"east")
    m.seat(5,1,"west")
    with m.moving("deal_card", (61,22.8,34.5), "authorized deal",
                  "eligible public card face; private hand in UI only",
                  [(0,0,0,0),(.56,-7,0,16),(1,0,0,0)]):
        reference_card(m,"Deal asset", (61,23,34.5))
    m.anchor("interaction",40,21,13)
    return m


def poker_fittings(m, rail, cards, finish):
    """The common layout preserves the table and seat anchors for both card games."""
    card_station(m,"community",56,33,22,5,step=6.2,bw=5.4,depth=8)
    shoe(m,56,48,22,rail)
    for row,z in enumerate((13,47)):
        for i,x in enumerate((25,44,68,87)):
            index = row*4+i+1
            card_station(m,f"seat_{index}_hand",x,z,22,cards,
                         step=3.35,bw=3.0,depth=4)
            m.box("Seats/chip inset",finish,x-3.7,22,z+3.7,x+3.7,22.22,z+5.8)
            for dx in (-2,0,2):
                cx = x+dx
                m.box("Playfield/chip alley",rail,cx-.6,22,z+4,cx+.6,22.38,z+5.2)
            m.seat((1,2,4,5)[i], -1 if row==0 else 4, "south" if row==0 else "north")
    tray(m,"Playfield/dealer bank",8,18,25,38,22,trim=rail)
    tray(m,"Playfield/well",94,104,25,38,22,trim=rail)
    if m.key == "poker":
        m.seat(7,1,"west")
    m.box("Dealer/button medallion",rail,74,22,35,76.1,22.65,37.1)
    with m.moving("community_deal", (56,23.8,47), "authorized community deal",
                  "community only; recipient hole cards remain in UI",
                  [(0,0,0,0),(.55,14,0,-8),(1,0,0,0)]):
        reference_card(m,"Deal asset",(56,24,47))
    m.anchor("interaction",56,22,17)


def holdem():
    m = Assembly("poker","Crown Hold’em",(7,4,2),(3,0,2),legacy=("poker",))
    desk(m,"felt",OVAL,y=21,stations=((24,26),(56,38),(88,26),(31,45),(81,45)))
    terraces(m,"Crown/drum pedestal",56,34,((0,1.4,19.5,11,"ebony"),(1.4,2.6,18.4,10.5,"brass"),
        (2.6,5.2,16.5,9.1,"marble"),(5.2,12.5,13.2,7.9,"walnut"),(12.5,14,14.5,8.5,"brass_dark"),
        (14,16.3,17.7,10,"ebony")))
    for x in (45,48.5,52,60,63.5,67):
        m.box("Crown/pedestal reed","brass",x-.28,5.3,25.8,x+.28,12.4,26.2)
    fan(m,"Crown/central escutcheon",56,6.1,25.35,7,5.2)
    for x0,x1 in ((23,42.8),(69.2,89)):
        m.box("Crown/pedestal span","walnut_end",x0,7,24,x1,11,44,solid=True)
        m.box("Crown/span filet","brass_dark",x0,8.9,23.6,x1,9.6,24)
    poker_fittings(m, "brass", 2, "ebony")
    return m


IMPERIAL = ((.057,.125),(.122,.067),(.21,.025),(.31,0),(.69,.025),(.79,.067),(.878,.125),(.943,0))


def omaha():
    m = Assembly("omaha","Imperial Table",(7,4,2),(3,0,2))
    desk(m,"lake",IMPERIAL,y=21,stations=((24,26),(56,38),(88,26),(31,45),(81,45)),trim="copper")
    for x in (28,84):
        terraces(m,"Imperial/trestle pier",x,35,((0,1.4,11.2,13,"ebony"),(1.4,3,10.7,12.3,"porphyry"),
           (3,4,9.2,11,"copper"),(4,12.7,7.9,10.4,"walnut"),(12.7,16.3,10.2,12.9,"walnut_end")))
        panel(m,"Imperial/piers inlaid plaque",x-6.9,x+6.9,5.3,12,24.6,"lake","copper")
    for z in (24,43):
        m.box("Imperial/underframe cross member","ebony",28,7,z,84,11,z+3,solid=True)
        m.box("Imperial/continuous copper band","copper",29,9.2,z-.38,83,10,z)
    m.box("Imperial/architrave","porphyry",36,12.1,23.6,76,14.1,44.4)
    for x in (13,99):
        m.box("Imperial/end pod","porphyry",x-5,22,24.3,x+5,23.4,40.3)
        for z in (25.5,39.1):
            m.box("Imperial/pod corbel","walnut_end",x-4.4,23.4,z-1.65,x+4.4,27.1,z+1.65)
            m.box("Imperial/corbel cap","copper",x-4.8,27.1,z-1.84,x+4.8,27.72,z+1.84)
        for dx,finish in ((-4.55,"copper"),(4.55,"nickel")):
            m.box("Imperial/pod metal cheek",finish,x+dx-.27,23.4,27.14,x+dx+.27,25.45,37.3)
        tray(m,"Imperial/service well",x-4.1,x+4.1,27.7,37,23.4,trim="copper",inlay="ebony")
    poker_fittings(m, "copper", 4, "porphyry")
    return m


def roulette_pockets(american):
    source = (ENGINE / "RouletteGame.java").read_text()
    match = re.search(("AMERICAN" if american else "EUROPEAN") +
                      r"_WHEEL = IntStream.of\((.*?)\n\s*\)", source, flags=re.S)
    assert match
    order = [int(p.strip().replace("Pocket.DOUBLE_ZERO.number()", "37"))
             for p in match[1].split(",")]
    pocket = (ENGINE / "Pocket.java").read_text()
    reds = re.search(r"case ([0-9, ]+) -> Color.RED", pocket)[1]
    return order, {int(value) for value in reds.split(",")}


def live_wheel(m, cx, cz, y, radius, colors, rim, case, track):
    raster_disc(m,"Wheel/pedestal",cx,y,cz,radius-2,0,1.4,"ebony",step=1.5,solid=True)
    raster_disc(m,"Wheel/outer casing",cx,y+1.4,cz,radius,radius-3.2,3,case,step=1.25,solid=True)
    raster_disc(m,"Wheel/milled lip",cx,y+4.4,cz,radius+.25,radius-2.5,1,rim,step=1.25)
    raster_disc(m,"Wheel/upper bank",cx,y+3.4,cz,radius-2.65,radius-3.35,.6,case,step=1)
    raster_disc(m,"Wheel/ball track",cx,y+2.9,cz,radius-2.3,radius-4.4,.65,track,step=1)
    raster_disc(m,"Wheel/lower bank",cx,y+2.45,cz,radius-3.85,radius-4.45,.45,rim,step=1)
    with m.moving("rotor",(cx,y+2,cz),"confirmed spin","sector angle from server pocket and wheel order",
                  [(0,0,0,0),(.5,0,255,0),(1,0,360,0)]):
        raster_disc(m,"Rotor/pocket floor",cx,y+1.4,cz,radius-4,5,1,"ebony",
                    step=1,sectors=colors)
        raster_disc(m,"Rotor/hub",cx,y+2.4,cz,5.8,0,.92,rim,step=1)
        raster_disc(m,"Rotor/spindle collar",cx,y+3.32,cz,3.65,0,.6,case,step=.75)
        raster_disc(m,"Rotor/crown",cx,y+3.92,cz,2.55,0,1.33,"gold",step=.75)
        for i in range(len(colors)):
            a = (i+.5)*2*pi/len(colors)
            for r in (radius-4.8, radius-6.1, radius-7.4):
                x,z = cx+r*sin(a),cz-r*cos(a)
                m.box("Rotor/sector divider",rim,x-.27,y+2.4,z-.27,x+.27,y+3.13,z+.27)
    with m.moving("ball",(cx,y+3,cz),"confirmed spin","ball settles on server pocket",
                  [(0,0,0,0),(.68,0,-295,0),(1,0,-360,0)], preview=False):
        m.box("Ball/ivory", "ivory", cx-.62,y+3.55,cz-radius+3,
              cx+.62,y+4.8,cz-radius+4.24)
    m.anchor("wheel_center",cx,y+2,cz)
    m.anchor("track_zero",cx,y+3.55,cz-radius+3.62)


def roulette(american):
    variant = "american" if american else "european"
    key = f"{variant}_roulette"
    m = Assembly(key,"Liberty Wheel" if american else "Continental Wheel",(7,3,2),(1,0,1),
                 legacy=(key,f"{key}_grand"),registry=f"{key}_grand_v3")
    rim = "copper" if american else "brass"
    stations = ((24,24),(56,24),(94,24))
    desk(m,"lake" if american else "felt",IMPERIAL if american else SHIP,y=19,stations=stations,trim=rim)
    order, reds = roulette_pockets(american)
    def paint(value):
        return "jade" if value in (0,37) else "ruby" if value in reds else "obsidian"
    if american:
        terraces(m,"Liberty/octagonal base",24,24,((0,1.45,13,13,"ebony"),(1.45,3.8,12,12.6,"porphyry"),
            (3.8,4.5,11,11.4,"copper"),(4.5,11,8.5,8.6,"walnut_end"),(11,14.5,10.7,10.6,"nickel")))
        for z in (9,37):
            tray(m,"Liberty/case instrument",17,31,z,z+2.5,20,trim="copper",inlay="porphyry")
        for x in (12,36):
            for z in (12.5,35.5):
                m.box("Liberty/cast buttress","porphyry",x-2.2,20,z-1.45,x+2.2,24.6,z+1.45)
                m.box("Liberty/buttress inlay","copper",x-2.35,24.6,z-1.6,x+2.35,25.37,z+1.6)
                m.box("Liberty/ivory crown","marble",x-1.75,25.37,z-1.14,x+1.75,27,z+1.14)
    else:
        terraces(m,"Continental/cabinet",24,26,((0,1.15,9,11,"ebony"),(1.15,3.4,8.1,10.2,"marble"),
            (3.4,14.2,7,8.6,"walnut")))
        panel(m,"Continental/case lock",18.6,29.4,5,13.5,17.4,"walnut","brass")
        m.box("Continental/continuous skirt","ebony",32,11,21,90,14,25,solid=True)
    live_wheel(m,24,24,20,16,[paint(n) for n in order],rim,
               "porphyry" if american else "walnut", "nickel" if american else "ivory")
    x0,z0,dx,dz = 48.0,14,4.5,6
    for col in range(12):
        for row in range(3):
            value=3*col+row+1
            a,b=x0+dx*col,z0+dz*row
            m.box("Baize/number field",paint(value),a,20,b,a+dx-.27,20.25,b+dz-.27)
            m.box("Baize/numeral",f"mark_{value}",a+.85,20.25,b+1.4,a+dx-1.0,20.38,b+dz-1.45)
            m.anchor(f"pocket_{value}",a+dx/2,20.39,b+dz/2)
    zeroes = [(0,14,32)] if not american else [(0,14,22.9),(37,23,32)]
    for number,z1,z2 in zeroes:
        m.box("Baize/zero field","jade",42.4,20,z1,47.4,20.25,z2)
        zc=(z1+z2)/2
        m.box("Baize/zero numeral",f"mark_{number if number==0 else '00'}",43.4,20.25,zc-1.7,46.4,20.38,zc+1.7)
        m.anchor(f"pocket_{number}",45,20.39,zc)
    for i in range(3):
        x = 48+i*18
        tray(m,"Baize/column region",x,x+17.65,33,37,20,trim=rim,inlay="felt")
    for i,material in enumerate(("burgundy","ivory","ruby","ebony","ivory","burgundy")):
        x=48+i*9
        m.box("Baize/outside field",material,x,20,8.8,x+8.6,20.25,13)
    for i in range(5):
        m.seat(i+1,-1)
    m.seat(7,1,"west")
    return m


def classic_games():
    return [slot_cabinet(),blackjack(),holdem(),roulette(False),roulette(True)]
