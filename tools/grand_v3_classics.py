"""The five existing games in their Grand V3 footprints."""

import re
from pathlib import Path

from grand_v3_geometry import (
    Assembly, OVAL, SEMICIRCLE, SHIP, desk, fan, frame, lantern, panel, pedestal,
    radial_points, raster_disc, tray,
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
    m.box("Reel chamber/hood", "walnut", 7,32,7,24,39,17, solid=True)
    panel(m,"Marquee/crest frame",7.5,23,33,38.7,7,"burgundy")
    fan(m,"Marquee/sunburst",15.25,34.8,4.35,11,3.1)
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
        m.anchor(f"reel_{i}_window",x,25.5,10)
    m.box("Deck/console","walnut",3.5,14.4,3,26.5,17,15,solid=True)
    m.box("Deck/wrist rest","brass",3.5,16.4,3,26.5,17.4,4.3)
    tray(m,"Deck/return tray",8,22,3.5,8.6,17)
    for x, mat in ((8.3,"ruby"),(12.9,"amber"),(17.5,"jade"),(22.1,"ivory")):
        raster_disc(m,"Deck/mechanical key",x,17,11.8,1.6,0,.9,mat,step=.5)
    panel(m,"Cabinet/front door",5.5,26.4,3,13.8,2.8)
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
    desk(m,"burgundy",SEMICIRCLE,y=20,stations=((15,24),(40,25),(65,24)),trim="gold")
    card_station(m,"dealer",40,30,21,5)
    shoe(m,61,35.5,21,trim="gold")
    tray(m,"Dealer/inlaid chip bank",14,33,36,42,21,trim="gold")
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


def holdem(omaha=False):
    key = "omaha" if omaha else "poker"
    m = Assembly(key,"Imperial Table" if omaha else "Crown Hold’em",(7,4,2),(3,0,2),
                 legacy=() if omaha else ("poker",))
    rail = "copper" if omaha else "brass"
    desk(m,"lake" if omaha else "felt",OVAL,y=21,
         stations=((24,26),(56,38),(88,26),(31,45),(81,45)),trim=rail)
    # Lacquered stretchers join the pedestals under the playfield.
    for z in (24,43):
        m.box("Joinery/long stretcher","walnut",21,7,z,91,11,z+3,solid=True)
        m.box("Joinery/stretcher inlay",rail,22,8,z-.6,90,9,z)
    card_station(m,"community",56,33,22,5,step=6.2,bw=5.4,depth=8)
    shoe(m,56,48,22,rail)
    for row,z in enumerate((13,47)):
        for i,x in enumerate((25,44,68,87)):
            index = row*4+i+1
            card_station(m,f"seat_{index}_hand",x,z,22,4 if omaha else 2,
                         step=3.35,bw=3.0,depth=4)
            for dx in (-2,0,2):
                cx = x+dx
                m.box("Playfield/chip alley",rail,cx-.6,22,z+4,cx+.6,22.38,z+5.2)
            m.seat((1,2,4,5)[i], -1 if row==0 else 4, "south" if row==0 else "north")
    tray(m,"Playfield/dealer bank",8,18,25,38,22,trim=rail)
    tray(m,"Playfield/well",94,104,25,38,22,trim=rail)
    if not omaha:
        m.seat(7,1,"west")
    with m.moving("community_deal", (56,23.8,47), "authorized community deal",
                  "community only; recipient hole cards remain in UI",
                  [(0,0,0,0),(.55,14,0,-8),(1,0,0,0)]):
        reference_card(m,"Deal asset",(56,24,47))
    m.anchor("interaction",56,22,17)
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


def live_wheel(m, cx, cz, y, radius, pockets, colors, rim):
    raster_disc(m,"Wheel/pedestal",cx,y,cz,radius-2,0,1.4,"ebony",step=1.5,solid=True)
    raster_disc(m,"Wheel/outer casing",cx,y+1.4,cz,radius,radius-3.2,3,"walnut",step=1.25,solid=True)
    raster_disc(m,"Wheel/outer lip",cx,y+4.4,cz,radius+.25,radius-2.5,1,rim,step=1.25)
    raster_disc(m,"Wheel/ivory ball track",cx,y+2.9,cz,radius-2.3,radius-4.4,.65,"ivory",step=1)
    with m.moving("rotor",(cx,y+2,cz),"confirmed spin","sector angle from server pocket and wheel order",
                  [(0,0,0,0),(.5,0,255,0),(1,0,360,0)]):
        raster_disc(m,"Rotor/pocket floor",cx,y+1.4,cz,radius-4,5,1,"ebony",
                    step=1,sectors=colors)
        raster_disc(m,"Rotor/hub",cx,y+2.4,cz,6,0,1.1,rim,step=1)
        raster_disc(m,"Rotor/crown",cx,y+3.5,cz,3.5,0,1.75,"gold",step=1)
        for x,z in radial_points(cx,cz,radius-5.6,len(pockets)):
            m.box("Rotor/fret",rim,x-.28,y+2.4,z-.75,x+.28,y+3.2,z+.75)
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
    desk(m,"lake" if american else "felt",SHIP,y=19,stations=((24,24),(56,24),(94,24)),trim=rim)
    order, reds = roulette_pockets(american)
    def paint(value):
        return "jade" if value in (0,37) else "ruby" if value in reds else "obsidian"
    live_wheel(m,24,24,20,16,order,[paint(n) for n in order],rim)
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
