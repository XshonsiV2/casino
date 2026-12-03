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
        (2.5,29.5,2.8,30,2.5,14.5,"walnut"), (2.5,28,15,29.5,14.5,40.2,"walnut"),
        (1.8,28.7,7.8,29.8,39.0,41.4,"ebony"), (2.3,28.2,7.4,29.3,41.4,42.3,"brass"),
        (4.2,26.3,9.2,28.0,42.3,44.2,"ebony"), (5.8,24.7,10.8,26.6,44.2,45.8,"burgundy"),
        (8.6,21.9,12.8,24.8,45.8,47.0,"brass"), (11.6,18.9,14.4,23.2,47.0,48.0,"gold"),
    ):
        m.box("Cabinet/stepped shell", mat, x0,y0,z0,x1,y1,z1, solid=True)
    # Art Déco stepped shoulder scrolls & central illuminated crown crest
    for sx0, sx1 in ((3.2, 6.2), (24.3, 27.3)):
        m.box("Cabinet/crown scroll","walnut_end",sx0,42.3,10.0,sx1,44.8,26.8)
        m.box("Cabinet/scroll trim","copper",sx0+.4,44.8,10.6,sx1-.4,45.6,26.2)
    m.box("Cabinet/crown jewel","amber",13.2,44.5,9.9,17.3,46.7,11.2)
    # Coffered side panels & corner brass pilasters (eliminates flat plain walnut flanks)
    for sx, sign in ((2.5, -1), (28.0, 1)):
        px = sx + sign * 0.45
        m.box("Cabinet/side frame","ebony",min(sx,px),16.0,16.5,max(sx,px),38.0,28.2)
        px2 = sx + sign * 0.8
        m.box("Cabinet/side brass trim","brass_dark",min(sx,px2),17.0,17.5,max(sx,px2),37.0,27.2)
        px3 = sx + sign * 1.05
        m.box("Cabinet/side inset","walnut_end",min(sx,px3),18.0,18.5,max(sx,px3),36.0,26.2)
    # Lower side wainscot panels & corner pilasters
    for sx, sign in ((2.5, -1), (29.5, 1)):
        px = sx + sign * 0.45
        m.box("Cabinet/lower side frame","ebony",min(sx,px),3.5,4.2,max(sx,px),13.6,28.5)
        px2 = sx + sign * 0.78
        m.box("Cabinet/lower side trim","brass_dark",min(sx,px2),4.4,5.2,max(sx,px2),12.7,27.5)
    for cx in (2.2, 27.5):
        m.box("Cabinet/rear pilaster","brass_dark",cx,2.5,29.1,cx+.9,39.0,29.9)
    # Finished rear service panel (so 360-degree viewing looks crafted from behind)
    panel(m,"Cabinet/rear service door",5.5,25.0,17.0,37.0,29.5,"walnut_end","brass_dark",back=True)
    panel(m,"Cabinet/rear lower door",5.5,26.5,3.5,13.5,29.5,"walnut","copper",back=True)
    for x in (4,23.75):
        m.box("Reel chamber/jamb", "walnut", x,14.5,7,x+3,39,17, solid=True)
        m.box("Reel chamber/reed", "brass", x+1,15,6.4,x+1.5,38.7,7)
        lantern(m, "Marquee/lantern", x+1.5,31,9,2.8,7.2)
        for y, width, material in ((15.2,3.9,"copper"),(19.1,3.4,"brass_dark"),(30.9,3.9,"copper")):
            m.box("Reel chamber/cast collar",material,x+1.5-width/2,y,6,x+1.5+width/2,y+1.12,8)
    m.box("Reel chamber/hood", "walnut", 7,32,7,24,39,17, solid=True)
    panel(m,"Marquee/crest frame",7.5,23,33,38.7,7,"burgundy")
    m.box("Marquee/recessed enamel","mark_marquee",8.25,34.65,4.45,22.25,38.3,4.95)
    m.box("Marquee/pediment","walnut_end",7.5,39.1,6.8,23,40.75,10)
    fan(m,"Marquee/sunburst",15.25,40.95,7.25,11,3.1)
    m.box("Reel chamber/shadow", "obsidian", 7,19,14,24,32,15)
    for x in (7,12.4,17.8,23.2):
        m.box("Reel chamber/slat", "brass_dark", x,19,9,x+.55,31.5,14)
    reel_emblems = (("gold", "ruby", "jade"), ("ruby", "gold", "amber"), ("jade", "ruby", "gold"))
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
            # Painted Art Déco symbol emblems in relief on the 3 visible reel rows (no blank white drums!)
            for sym_mat, sy in zip(reel_emblems[i - 1], (22.65, 25.15, 27.65)):
                m.box("Reel/symbol frame","ebony",x-1.25,sy-.68,9.90,x+1.25,sy+.68,10.0)
                m.box("Reel/symbol icon",sym_mat,x-.85,sy-.45,9.86,x+.85,sy+.45,9.93)
                m.box("Reel/symbol core","ivory" if sym_mat!="gold" else "ruby",x-.32,sy-.2,9.83,x+.32,sy+.2,9.88)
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
    m.box("Cabinet/hopper lip","gold",10.4,3.4,1.0,20.6,4.25,2.2)
    m.box("Cabinet/service handle","gold",14.2,8.6,1.38,17.8,9.15,2.25)
    for z in (18,22,26):
        m.box("Cabinet/vent","ebony",28.0,19,z,28.7,31.8,z+.85)
        m.box("Cabinet/vent lining","brass_dark",28.65,20,z+.2,28.9,31,z+.6)
    m.box("Lever/bracket","brass_dark",27.8,18.6,9.8,31.5,23.4,15.2,solid=True)
    m.box("Lever/rosette","copper",28.4,19.4,10.5,31.8,22.6,14.5)
    with m.moving("lever",(29.4,21,12.5),"confirmed spin","lever rotation",
                  [(0,0,0,0),(.26,-52,0,0),(.5,-48,0,0),(1,0,0,0)]):
        m.box("Lever/collar","gold",28.6,21.2,11.7,30.2,22.4,13.3)
        m.box("Lever/shaft","brass",28.9,21,12,29.9,33,13)
        m.box("Lever/neck","copper",28.5,31.6,11.6,30.3,32.6,13.4)
        m.box("Lever/knob","ruby",27.7,32.5,10.8,31.15,35.9,14.25)
        m.box("Lever/cap","gold",28.2,35.9,11.3,30.65,36.5,13.75)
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
        m.box(name+"/face","ivory",x-3.2,y,z-.25,x+3.2,y+8,z)
        # Art Déco royal playing-card face motif (eliminates blank cream tombstone!)
        m.box(name+"/face border t","gold",x-2.75,y+7.25,z-.33,x+2.75,y+7.6,z-.24)
        m.box(name+"/face border b","gold",x-2.75,y+.4,z-.33,x+2.75,y+.75,z-.24)
        m.box(name+"/face border l","gold",x-2.75,y+.75,z-.33,x-2.4,y+7.25,z-.24)
        m.box(name+"/face border r","gold",x+2.4,y+.75,z-.33,x+2.75,y+7.25,z-.24)
        # Corner suit pips + central royal diamond emblem
        m.box(name+"/pip tl","ruby",x-2.15,y+5.95,z-.35,x-1.25,y+6.9,z-.24)
        m.box(name+"/pip br","ruby",x+1.25,y+1.1,z-.35,x+2.15,y+2.05,z-.24)
        m.box(name+"/emblem outer","ruby",x-1.3,y+2.6,z-.35,x+1.3,y+5.4,z-.24)
        m.box(name+"/emblem inner","gold",x-.7,y+3.3,z-.38,x+.7,y+4.7,z-.32)
    else:
        m.box(name+"/back","card_back",x-1.6,y,z-2.3,x+1.6,y+.25,z+2.3)
        m.box(name+"/edge","ivory",x-1.6,y-.15,z-2.3,x+1.6,y,z+2.3)


def blackjack():
    m = Assembly("blackjack","Emerald Salon",(5,3,2),(2,0,1),legacy=("blackjack",))
    desk(m,"felt",SEMICIRCLE,y=20,stations=((15,24),(40,25),(65,24)),trim="gold")
    # Continuous curved upholstered velvet bolster rail hugging the scalloped player arc cleanly
    for x0,x1,z0,z1 in (
        (3.8,9.2,11.6,17.8), (70.8,76.2,11.6,17.8),
        (9.0,18.4,8.2,11.8), (61.6,71.0,8.2,11.8),
        (16.8,26.8,5.1,8.5), (53.2,63.2,5.1,8.5),
        (25.2,54.8,2.9,6.0),
    ):
        m.box("Salon/bolster shell","walnut_end",x0,17.8,z0,x1,20.0,z1)
        m.box("Salon/velvet bolster","oxblood",x0+.55,19.8,z0+.35,x1-.55,22.0,z1-.25)
        m.box("Salon/satin piping","gold",x0+.35,20.2,z0+.05,x1-.35,20.6,z0+.38)
    # Clean grounded dealer plinth (eliminates exposed white marble blocks under the table)
    terraces(m,"Salon/dealer plinth",40,28,((0,1.2,13.2,6.2,"ebony"),(1.2,2.2,12.4,5.7,"gold"),
           (2.2,13.4,10.4,4.8,"walnut"),(13.4,15.3,11.2,5.2,"ebony")))
    panel(m,"Salon/plinth relief",32,48,3.4,12.4,23.2,"walnut_end","gold")
    m.box("Salon/under stretcher","ebony",15,6.8,23.5,65,9.6,26.5,solid=True)
    m.box("Salon/stretcher inlay","brass",16,7.9,23.2,64,8.5,26.8)
    card_station(m,"dealer",40,30,21,5)
    shoe(m,61,35.5,21,trim="gold")
    tray(m,"Dealer/inlaid chip bank",14,33,36,42,21,trim="gold")
    for ci, cmat in enumerate(("ruby","ivory","jade","gold","lapis","ruby")):
        cx = 16.5 + ci * 2.8
        m.box("Dealer/chip stack",cmat,cx-.85,21.6,37.4,cx+.85,22.55+(ci%2)*.45,40.6)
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
    # Continuous plush oxblood leather padded armrest rail wrapping the oval casino table
    for x0,x1,z0,z1 in (
        (19.5,92.5,3.8,6.6), (19.5,92.5,57.4,60.2),
        (11.5,21.5,6.4,9.8), (90.5,100.5,6.4,9.8),
        (11.5,21.5,54.2,57.6), (90.5,100.5,54.2,57.6),
        (6.4,12.8,9.8,16.0), (99.2,105.6,9.8,16.0),
        (6.4,12.8,48.0,54.2), (99.2,105.6,48.0,54.2),
        (2.4,6.4,15.6,48.4), (105.6,109.6,15.6,48.4),
    ):
        m.box("Crown/leather rail","oxblood",x0,21.2,z0,x1,23.2,z1)
        m.box("Crown/rail welt","gold",x0+.35,23.2,z0+.35,x1-.35,23.5,z1-.35)
    # Recessed brass betting line & chip stacks inside dealer bank
    frame(m,"Crown/betting line","brass",20.5,22.0,19.0,91.5,45.0,.45,.15)
    for ci, cmat in enumerate(("ruby","ivory","gold","jade")):
        m.box("Crown/bank stack",cmat,10.2+ci*1.75,22.6,27.0,11.6+ci*1.75,23.6+(ci%2)*.4,35.5)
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
    # Imperial porphyry & copper stepped edge rail (distinct silhouette from Hold'em leather oval!)
    for x0,x1,z0,z1 in ((18,94,3.7,6.0),(18,94,58.0,60.3)):
        m.box("Imperial/porphyry rim","porphyry",x0,21.5,z0,x1,22.9,z1)
        m.box("Imperial/copper rail","copper",x0+1,22.9,z0+.4,x1-1,23.35,z1-.4)
    for x in (28,84):
        terraces(m,"Imperial/trestle pier",x,35,((0,1.4,11.2,13,"ebony"),(1.4,3,10.7,12.3,"porphyry"),
           (3,4,9.2,11,"copper"),(4,12.7,7.9,10.4,"walnut"),(12.7,16.3,10.2,12.9,"walnut_end")))
        panel(m,"Imperial/piers inlaid plaque",x-6.9,x+6.9,5.3,12,24.6,"lake","copper")
    for z in (24,43):
        m.box("Imperial/underframe cross member","ebony",28,7,z,84,11,z+3,solid=True)
        m.box("Imperial/continuous copper band","copper",29,9.2,z-.38,83,10,z)
    m.box("Imperial/architrave","porphyry",36,12.1,23.6,76,14.1,44.4)
    # Twin Imperial end-service towers with glowing Art Déco opal sconces (unmistakable silhouette!)
    for x in (13,99):
        m.box("Imperial/end pod","porphyry",x-5,22,24.3,x+5,23.4,40.3)
        for z in (25.5,39.1):
            m.box("Imperial/pod corbel","walnut_end",x-4.4,23.4,z-1.65,x+4.4,27.1,z+1.65)
            m.box("Imperial/corbel cap","copper",x-4.8,27.1,z-1.84,x+4.8,27.72,z+1.84)
            lantern(m,"Imperial/tower sconce",x,27.72,z,2.5,4.15,"opal")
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
        # Clean porphyry/copper octagonal pedestal (fixes exposed pale underside blocks!)
        terraces(m,"Liberty/octagonal base",24,24,((0,1.45,13,13,"ebony"),(1.45,3.8,12,12.4,"porphyry"),
            (3.8,4.7,11.2,11.4,"copper"),(4.7,12.2,9.2,9.2,"walnut_end"),(12.2,14.5,10.6,10.6,"ebony")))
        panel(m,"Liberty/base medallion",18.2,29.8,5.5,11.6,14.8,"porphyry","copper")
        m.box("Liberty/under truss","ebony",33,10.5,22,94,13.5,26,solid=True)
        m.box("Liberty/truss band","copper",34,11.6,21.6,93,12.4,26.4)
        for z in (9,37):
            tray(m,"Liberty/case instrument",17,31,z,z+2.5,20,trim="copper",inlay="porphyry")
        for x in (12,36):
            for z in (12.5,35.5):
                m.box("Liberty/cast buttress","porphyry",x-2.2,20,z-1.45,x+2.2,24.6,z+1.45)
                m.box("Liberty/buttress inlay","copper",x-2.4,24.6,z-1.65,x+2.4,25.5,z+1.65)
                m.box("Liberty/brass crown","gold",x-1.6,25.5,z-1.1,x+1.6,27.3,z+1.1)
        # Signature Liberty Wheel rear marquee turret (visually unmistakable from Continental!)
        m.box("Liberty/turret base","ebony",17.5,20.0,39.4,30.5,23.2,43.8,solid=True)
        m.box("Liberty/turret shaft","porphyry",19.0,23.2,40.0,29.0,28.8,43.4,solid=True)
        m.box("Liberty/turret bezel","copper",18.4,24.4,39.5,29.6,28.0,40.1)
        m.box("Liberty/turret glow","amber",20.2,25.2,39.25,27.8,27.2,39.6)
        m.box("Liberty/turret cornice","copper",17.8,28.8,39.5,30.2,29.9,43.8)
        m.box("Liberty/turret crest","gold",21.2,29.9,40.2,26.8,31.6,43.0)
        # Subtle brass betting layout guard bar
        m.box("Liberty/layout rail","copper",47.5,20.0,38.8,101.5,21.2,40.2)
    else:
        terraces(m,"Continental/cabinet",24,26,((0,1.2,9.8,11.2,"ebony"),(1.2,3.4,8.8,10.2,"marble"),
            (3.4,13.6,7.6,8.8,"walnut"),(13.6,14.7,8.8,9.8,"brass_dark")))
        panel(m,"Continental/case lock",18.6,29.4,4.8,13.0,17.2,"walnut","brass")
        m.box("Continental/continuous skirt","ebony",32,10.8,21,94,14,25.5,solid=True)
        m.box("Continental/skirt trim","gold",33,11.9,20.6,93,12.6,25.9)
        # Dealer chip gallery & walnut rail along rear edge
        tray(m,"Continental/chip rack",58,92,38.2,42.8,20.0,trim="gold",inlay="walnut")
        for ci, cmat in enumerate(("ruby","ivory","jade","gold","lapis","ruby","ivory")):
            cx = 62.0 + ci * 4.2
            m.box("Continental/chip stack",cmat,cx-1.1,20.6,39.2,cx+1.1,21.7+(ci%2)*.4,41.8)
    live_wheel(m,24,24,20,16,[paint(n) for n in order],rim,
               "porphyry" if american else "walnut", "nickel" if american else "ivory")
    # 8 brass diamond ball deflectors along the upper wheel rim
    for dx, dz in radial_points(24, 24, 14.55, 8):
        m.box("Wheel/ball deflector","gold" if not american else "copper",
              dx-.55,25.35,dz-.55,dx+.55,25.95,dz+.55)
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
