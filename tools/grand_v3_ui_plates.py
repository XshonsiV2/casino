"""Draw the GrandLayout screen geometry with the repository's synthetic V3 fixtures."""

from collections import defaultdict
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
import math

from PIL import Image, ImageDraw

from generate_grand_v3_ui import TITLES, ICONS
from grand_v3_mesh import ROOT, ASSET, read
from grand_v3_render import OUT, PAPER, INK, GOLD, MUTED, font, canvas, save

SRC=ROOT/"src/client/java/com/xshonsi/cobbleroyale/client"
W,H=480,268
SCALE=2


def layouts():
    files=(SRC/"ui/layout/UiRect.java",SRC/"screen/grand/GrandLayout.java",ROOT/"tools/VerifyGrandLayout.java")
    with TemporaryDirectory() as path:
        run(["javac","-d",path,*files],check=True)
        report=run(["java","-cp",path,"VerifyGrandLayout","--export",str(W),str(H)],
                   capture_output=True,text=True,check=True).stdout
    views=defaultdict(lambda:defaultdict(list))
    for row in report.splitlines():
        key,role,name,x,y,w,h=row.split("\t")
        views[key][role].append((name,tuple(map(int,(x,y,w,h)))))
    return views


def pretty(code):
    return code[:-1] + dict(C="♣",D="♦",H="♥",S="♠")[code[-1]]


def state(key,snap):
    pub,priv=snap["publicFields"],snap["privateFields"]
    public,private=snap["publicCards"],snap["privateCards"]
    points=snap["sessionPoints"]
    cards=lambda values: [(pretty(c),"","card") for c in values]
    cover=("", "lock", "hidden")
    hidden_card=("Oculto","card_back","hidden")
    empty=None
    meter=None
    if key=="coin_flip":
        tiles=[("Corona","crown","revealed" if pub["result_side"]=="crown" else "display"),
               ("Emblema","sun","revealed" if pub["result_side"]=="crest" else "display")]
    elif key=="hilo":
        tiles=[("Mayor","up","display"),*cards(public[:1]),("Menor","down","display")]
    elif key=="chuck_a_luck":
        dice=pub.get("dice","").split(",")
        tiles=[(symbol,ICONS[int(symbol)+6],"revealed") if symbol.isdigit() else cover for symbol in dice[:3]]
        tiles+=(3-len(tiles))*[cover]
        tiles.extend((str(n),ICONS[n+6],"selected" if str(n)==priv.get("own_selection") else "display")
                     for n in range(1,7))
    elif key=="red_dog":
        tiles=[*cards(public[:1]),*(cards(public[2:3]) or [(f"Intervalo {pub.get('spread','')}","card_back","display")]),
               *(cards(public[1:2]) or [hidden_card])]
    elif key=="fan_tan":
        tiles=[(str(n),"check" if str(n)==pub.get("winning_sector") else "star",
                "revealed" if str(n)==pub.get("winning_sector") else "display") for n in range(1,5)]
    elif key=="andar_bahar":
        tiles=[empty,empty,*(cards(public[:1]) or [hidden_card]),empty,empty]
        dealt=public[1:]
        start=pub.get("starting_side","andar")
        for side in ("andar","bahar"):
            hand=cards(dealt[(0 if side==start else 1)::2][:4])
            tiles.append((f"{side.title()} ({pub.get(side+'_count','0')})",
                          "check" if side==pub.get("matched_side") else "star","display"))
            tiles+=hand+[empty]*(4-len(hand))
    elif key=="boule":
        tiles=[(str(n),"ball" if str(n)==pub.get("winning_sector") else "crown" if n==5 else "star",
                "revealed" if str(n)==pub.get("winning_sector") else "display") for n in range(1,10)]
    elif key in ("stud","omaha"):
        board=cards(public[:5])
        hand=cards(private[:(5 if key=="stud" else 4)])
        tiles=board+[hidden_card]*(5-len(board))
        hand_size=5 if key=="stud" else 4
        tiles+=hand+[empty]*(hand_size-len(hand))
        if key=="omaha":
            tiles.append((f"Bote {pub.get('pot','')}", "crown", "display"))
    elif key=="mines":
        tiles=[("","diamond","revealed") if c=="S" else ("","danger","error") if c=="H"
               else ("","cover","display") for c in pub.get("board_mask","."*25)]
    elif key=="limbo":
        target=int(pub["target_basis"])/100
        result=int(pub["result_basis"])/100 if pub.get("result_basis") else None
        meter=(math.log10(target)/2,None if result is None else math.log10(result)/2)
        tiles=[(f"×{target:.2f}","target","selected"),(f"×{result:.2f}" if result else "—","star","display")]
    else:
        altitude=int(pub["current_altitude_basis"])/100
        meter=(None,math.log(altitude,61))
        tiles=[(f"×{altitude:.2f}","rocket","revealed")]
    return tiles,points,meter


def pane(draw, box, fill, rim="#ae8657", radius=2):
    x,y,w,h=box
    draw.rounded_rectangle((x*SCALE,y*SCALE,(x+w)*SCALE-1,(y+h)*SCALE-1),
                           radius=radius*SCALE,fill=fill,outline=rim,width=SCALE)


def label(draw, box, words, anchor="middle", fill=INK, size=9, y_offset=0):
    x,y,w,h=box
    text_font=font(size*SCALE,"strong")
    if w<=0 or h<=0:
        return
    if draw.textlength(words, font=text_font) > (w-3)*SCALE:
        while words and draw.textlength(words+"…",font=text_font)>(w-3)*SCALE:
            words=words[:-1]
        words+="…"
    xx = {"left":x+2,"middle":x+w/2,"right":x+w-2}[anchor]
    draw.text((xx*SCALE,(y+h/2+y_offset)*SCALE),words,font=text_font,fill=fill,
              anchor={"left":"lm","middle":"mm","right":"rm"}[anchor])


def symbol(image, box, path, icon):
    idx=ICONS.index(icon)
    x,y,w,h=box
    u,v=(idx%8)*16,(idx//8)*16
    with Image.open(path) as atlas:
        glyph=atlas.crop((u,v,u+16,v+16))
    glyph=glyph.resize((w*SCALE,h*SCALE),Image.Resampling.NEAREST)
    image.paste(glyph,(x*SCALE,y*SCALE),glyph)


def control_labels(snap, lang):
    ids=["flip","guess","select_number","select_sector","select_side","reveal"]
    labels=[]
    for control in snap["controls"]:
        action=control["actionId"]
        opt=control["optionHint"]
        if action in ids or action=="select_zone" and opt.startswith("number:"):
            continue
        if action=="select_zone" and opt.startswith("outside:"):
            labels.append(lang["screen.cobbleroyale.grand."+opt.split(":")[1]])
        elif action=="launch":
            labels.extend(("− Objetivo","+ Objetivo","Lanzar"))
        else:
            value=lang.get("casino.cobbleroyale.v3.action."+action,
                           lang.get("casino.cobbleroyale.action."+action,action))
            labels.append(value+(" "+opt if opt and opt.isdigit() else ""))
    return labels


def screen(key, view, lang, mode="normal"):
    fixture=read(ROOT/"docs/v3/fixtures"/(key+".json"))
    snap=next(iter(fixture["sampleSnapshots"].values()))
    tiles,points,meter=state(key,snap)
    image=Image.new("RGB",(W*SCALE,H*SCALE),"#101317")
    draw=ImageDraw.Draw(image)
    box=lambda role:view[role][0][1]
    pane(draw,box("shell"),"#191c22")
    stage=box("stage")
    pane(draw,stage,"#253842")
    x,y,w,h=stage
    atlas_path=ROOT/ASSET/"textures/gui/grand_v3"
    index=list(TITLES).index(key)
    u,v=(index%4)*64,(index//4)*64
    with Image.open(atlas_path/"baize.png") as atlas:
        board=atlas.crop((u,v,u+64,v+64)).resize(((w-4)*SCALE,(h-4)*SCALE),Image.Resampling.NEAREST)
    image.paste(board,((x+2)*SCALE,(y+2)*SCALE))
    label(draw,box("header"),lang["screen.cobbleroyale.grand."+key],"left",size=10)
    for caption,rect in view["caption"]:
        label(draw,rect,lang["screen.cobbleroyale.grand."+caption],"left",size=8)
    if mode != "offline":
        for tile,(_,rect) in zip(tiles,view["tile"]):
            if tile is None:
                continue
            value,icon,design=tile
            fill={"hidden":"#0c0e12","display":"#2a4442","revealed":"#346249","selected":"#624724",
                  "error":"#6e2233","card":"#f1e7d3"}[design]
            pane(draw,rect,fill,"#e8c77a" if design=="selected" else "#c49a52",3 if key in ("coin_flip","boule") else 1)
            x,y,w,h=rect
            if icon and (h>=26 or not value):
                size=min(16,w-2,h-(13 if value else 2))
                if size>=5:
                    symbol(image,(x+(w-size)//2,y+(h-size-(9 if value else 0))//2,size,size),
                           atlas_path/"instruments.png",icon)
            if value:
                color="#8b2940" if value.endswith(("♥","♦")) else "#191c22" if design=="card" else INK
                label(draw,rect,value,fill=color,y_offset=8 if icon and h>=26 else 0)
        if meter is not None:
            rect=box("meter")
            pane(draw,rect,"#0c0e12")
            x,y,w,h=rect
            line=(y+h//2)*SCALE
            draw.line(((x+3)*SCALE,line,(x+w-3)*SCALE,line),fill="#666152",width=SCALE)
            for sample,b in zip(meter,("#e9d6a3","#f2e5ce")):
                if sample is not None:
                    mark=(x+3+sample*(w-7))*SCALE
                    draw.line((mark,(y+3)*SCALE,mark,(y+h-3)*SCALE),fill=b,width=2*SCALE)
    x,y,w,h=box("readout")
    notice = lang["screen.cobbleroyale.grand.disconnected"] if mode=="offline" else (
             lang["screen.cobbleroyale.grand.pending"] if mode=="pending" else
             lang["casino.cobbleroyale.v3.phase."+snap["phase"]])
    label(draw,(x,y,w//2,h),notice,"left",fill="#e6aeaa" if mode=="offline" else INK)
    if mode != "offline":
        label(draw,(x+w//2,y,w//2,h),lang["screen.cobbleroyale.grand.session_points"]%points,"right",fill=GOLD)
        labels=control_labels(snap,lang)
        for name,(_,rect) in zip(labels,view["control"]):
            pane(draw,rect,"#3c393e" if mode=="pending" else "#2e4b48")
            label(draw,rect,name,size=8)
        if len(labels)>4:
            for arrow,rect in view["pager"]:
                pane(draw,rect,"#1b2128")
                label(draw,rect,arrow)
    return image


def main():
    geo=layouts()
    lang=read(ROOT/ASSET/"lang/es_es.json")
    key_modes=[(key,"normal") for key in TITLES] + [("mines","pending"),("crash","offline")]
    cols=2
    tile_w,tile_h=W*SCALE,H*SCALE
    rows=(len(key_modes)+cols-1)//cols
    result,draw=canvas((2*tile_w+83,126+rows*(tile_h+30)), "Grand UX  /  Pantallas",
                    "Datos sintéticos · Fixtures V3 · Coordenadas extraídas de GrandLayout · es_es")
    for i,(key,mode) in enumerate(key_modes):
        row,col=divmod(i,cols)
        x,y=27+col*(tile_w+29),128+row*(tile_h+30)
        if mode!="normal":
            draw.text((x+5,y-18),"En espera de confirmación" if mode=="pending" else "Desconexión",
                      font=font(12,"strong"),fill=MUTED)
        result.paste(screen(key,geo[key],lang,mode),(x,y))
    save(result,OUT/"interfaces.webp")


if __name__=="__main__":
    main()
