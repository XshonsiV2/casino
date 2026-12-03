"""Original pixel icons and English/Spanish labels for the Grand client screens."""

import json
from PIL import Image, ImageDraw

from generate_grand_v3 import ASSETS, catalog, json_file, rgb

ICONS=("lock","check","danger","crown","sun","up","down","die_one","die_two","die_three","die_four",
       "die_five","die_six","diamond","cover","star","rocket","card_back","target","ball")
TITLES={
    "coin_flip":("Coin Flip · Royal Mint","Moneda · Ceca Real"),
    "hilo":("Hi-Lo · Crown Duel","Mayor o menor · Duelo Real"),
    "chuck_a_luck":("Chuck-a-Luck · Golden Cage","Chuck-a-Luck · Jaula Dorada"),
    "red_dog":("Red Dog · Scarlet Hound","Red Dog · Sabueso Escarlata"),
    "fan_tan":("Fan-Tan · Jade Chamber","Fan-Tan · Cámara de Jade"),
    "andar_bahar":("Andar Bahar · Twin Palaces","Andar Bahar · Palacios Gemelos"),
    "boule":("Boule · Nine Crowns","Boule · Nueve Coronas"),
    "stud":("Five-card Stud · Sovereign Court","Stud de cinco cartas · Corte Soberana"),
    "mines":("Mines · Emerald Vault","Minas · Bóveda Esmeralda"),
    "limbo":("Limbo · Astral Observatory","Limbo · Observatorio Astral"),
    "crash":("Crash · Royale Launch","Crash · Despegue Real"),
    "omaha":("Omaha · Imperial Table","Omaha · Mesa Imperial"),
}
UI={
    "waiting":("Waiting for table","Esperando a la mesa"),
    "pending":("Awaiting confirmation","Esperando confirmación"),
    "disconnected":("Disconnected","Sin conexión"),
    "error":("Table unavailable","Mesa no disponible"),
    "covered":("Covered","Oculto"),
    "practice":("Practice","Práctica"),
    "points":("%s round points","%s puntos de ronda"),
    "heads":("Crown","Corona"), "tails":("Crest","Emblema"),
    "up":("Higher","Mayor"), "down":("Lower","Menor"), "tie":("Tie","Empate"),
    "pick":("Select %s","Elegir %s"), "open":("Open cell %s","Abrir casilla %s"),
    "confirm":("Confirm","Confirmar"), "leave":("Leave","Salir"),
    "cash_out":("Stop","Detener"), "target":("Target","Objetivo"),
    "height":("Height","Altura"), "result":("Result","Resultado"),
    "andar":("Andar","Andar"), "bahar":("Bahar","Bahar"),
    "community":("Community","Comunitarias"),
    "free_mode_badge":("Free points","Puntos gratis"),
    "free_mode_tooltip":("Session points · No CobbleDollars wagered","Puntos de sesión · No usa CobbleDollars"),
    "mine":("Hazard","Peligro"), "safe":("Gem","Gema"),
    "hand":("Your hand","Tu mano"), "dealer":("Dealer","Crupier"),
    "remainder":("Remainder","Resto"), "pot":("Pot","Bote"),
    "session_points":("Free points %s","Puntos gratis %s"),
    "spread":("Spread %s","Intervalo %s"), "side_count":("%s (%s)","%s (%s)"),
    "pot_value":("Pot %s","Bote %s"), "ready":("Ready","En espera"),
    "target_down":("− Target","− Objetivo"), "target_up":("+ Target","+ Objetivo"),
    "launch_value":("Launch %s","Lanzar %s"), "raise_value":("Raise to %s","Subir a %s"),
    "action_value":("%s %s","%s %s"), "go_back":("Back","Volver"),
    "confirm_action":("Confirm %s?","¿Confirmar %s?"),
    "previous_actions":("Previous actions","Acciones anteriores"),
    "next_actions":("More actions","Más acciones"),
    "red":("Red","Rojo"), "black":("Black","Negro"), "odd":("Odd","Impar"),
    "even":("Even","Par"), "low":("Low","Bajo"), "high":("High","Alto"),
}
SPANISH={
    "slots":"Crown · Tragamonedas Grand", "blackjack":"Blackjack · Salón Esmeralda",
    "poker":"Hold’em · Mesa de la Corona", "european_roulette":"Ruleta continental Grand V3",
    "american_roulette":"Ruleta Libertad Grand V3", "royale_reception":"Recepción Royale",
    "royale_chandelier":"Araña Royale", "royale_automaton_grand":"Portero autómata Royale",
    "royale_settee":"Diván Royale", "royale_screen":"Biombo Royale", "royale_column":"Columna Royale",
    "royale_floor_lamp":"Lámpara de pie Royale", "royale_vitrine":"Vitrina Royale",
    "royale_carpet":"Alfombra Royale", "royale_sign_royale":"Cartel Royale",
    "royale_sign_classic":"Cartel de clásicos", "royale_sign_cards":"Cartel de cartas",
    "royale_sign_mechanisms":"Cartel de mecanismos", "royale_table_perch":"Taburete de mesa Royale",
}


def instrument(name):
    im=Image.new("RGBA",(16,16))
    d=ImageDraw.Draw(im)
    ink,shade,light,cloth=[rgb(s) for s in ("211c21","93633b","f0dcb2","25483e")]
    gold,red,jade=[rgb(s) for s in ("ddb269","c44a55","63bb96")]
    if name=="lock":
        d.arc((4,1,11,9),180,360,fill=gold,width=2)
        d.rectangle((3,6,12,13),fill=shade,outline=gold)
        d.line((7,8,7,11),fill=ink,width=2)
    elif name=="check":
        d.line(((3,8),(6,11),(12,4)),fill=jade,width=2)
    elif name=="danger":
        d.polygon(((8,1),(14,13),(2,13)),fill=red)
        d.line((8,5,8,9),fill=ink,width=2)
        d.point((8,11),fill=ink)
    elif name=="crown":
        d.polygon(((2,3),(5,7),(8,2),(11,7),(14,3),(12,12),(4,12)),fill=gold)
        d.line((4,13,12,13),fill=light)
        d.point((8,9),fill=red)
    elif name=="sun":
        d.ellipse((4,4,11,11),fill=gold)
        for a,b,c,e in ((1,7,3,7),(12,7,14,7),(7,1,7,3),(7,12,7,14),(3,3,4,4),(11,11,12,12)):
            d.line((a,b,c,e),fill=light)
    elif name in ("up","down"):
        if name=="up":
            d.polygon(((7,2),(13,8),(10,8),(10,13),(5,13),(5,8),(2,8)),fill=light)
        else:
            d.polygon(((7,13),(13,7),(10,7),(10,2),(5,2),(5,7),(2,7)),fill=light)
    elif name.startswith("die_"):
        d.rounded_rectangle((1,1,14,14),radius=2,fill=light,outline=gold)
        face=ICONS.index(name)-ICONS.index("die_one")+1
        dots=(((7,7),),((4,4),(10,10)),((4,4),(7,7),(10,10)),((4,4),(4,10),(10,4),(10,10)),
              ((4,4),(4,10),(10,4),(10,10),(7,7)),((4,4),(4,7),(4,10),(10,4),(10,7),(10,10)))
        for x,y in dots[face-1]:
            d.rectangle((x,y,x+1,y+1),fill=red if face==1 else ink)
    elif name=="diamond":
        d.polygon(((8,1),(14,6),(8,14),(2,6)),fill=jade,outline=light)
        d.line(((2,6),(14,6)),fill=light)
        d.line(((8,1),(10,6),(8,14)),fill=cloth)
    elif name=="cover":
        d.ellipse((2,9,13,13),fill=shade,outline=gold)
        d.rectangle((3,7,12,10),fill=jade)
        d.ellipse((3,4,12,9),fill=jade,outline=light)
        d.rectangle((7,2,9,4),fill=gold)
    elif name=="star":
        d.polygon(((8,1),(10,6),(14,6),(11,9),(12,14),(8,11),(4,14),(5,9),(2,6),(6,6)),fill=gold)
    elif name=="rocket":
        d.polygon(((8,1),(11,6),(11,11),(5,11),(5,6)),fill=light)
        d.polygon(((5,6),(2,12),(5,10)),fill=red)
        d.polygon(((11,6),(14,12),(11,10)),fill=red)
        d.rectangle((7,5,8,7),fill=jade)
        d.polygon(((6,12),(10,12),(8,15)),fill=gold)
    elif name=="card_back":
        d.rectangle((3,1,12,14),fill=red,outline=light)
        d.polygon(((8,3),(11,8),(8,12),(5,8)),outline=gold)
    elif name=="target":
        d.ellipse((2,2,13,13),outline=gold,width=2)
        d.ellipse((6,6,9,9),fill=jade)
        d.point((8,8),fill=light)
    elif name=="ball":
        d.ellipse((3,3,12,12),fill=light,outline=gold)
        d.rectangle((5,5,6,6),fill="white")
    return im


BOARD_PALETTE=(
    ("402b23","9c6d47"),("233f46","437a7c"),("462a32","985b46"),("502b37","9d5142"),
    ("22483d","53917a"),("233f36","64896b"),("4b3037","925f4d"),("213e45","4b7b7d"),
    ("214639","48866d"),("26364d","58769a"),("203746","506e85"),("253b47","527d89"),
)


def board_texture(key,index):
    base,accent=map(rgb,BOARD_PALETTE[index])
    im=Image.new("RGB",(64,64),base)
    d=ImageDraw.Draw(im)
    faint=tuple((a*5+b)//6 for a,b in zip(base,accent))
    frame=tuple((a+b)//2 for a,b in zip(base,accent))
    for x in range(2,64,4):
        for y in range(2+(x%8)//2,64,4):
            if min(x,y,63-x,63-y)<14:
                d.point((x,y),fill=faint)
    d.rectangle((2,2,61,61),outline=frame)
    d.rectangle((5,5,58,58),outline=faint)
    for x,y in ((3,3),(56,3),(3,56),(56,56)):
        d.line((x,y,x+4,y),fill=accent)
        d.line((x,y,x,y+4),fill=accent)
    if key in ("coin_flip","chuck_a_luck","boule","limbo"):
        if key=="coin_flip":
            centers=((32,32),)
        else:
            centers=((32,31),)
        for x,y in centers:
            radius=13 if key=="coin_flip" else 20
            for r,ink in ((radius,frame),(radius-3,faint),(radius-8,faint)):
                d.ellipse((x-r,y-r,x+r,y+r),outline=ink)
        if key=="chuck_a_luck":
            for x in (23,28,33,38,43):
                d.line((x,16,x,46),fill=faint)
        if key=="limbo":
            d.line((32,31,44,20),fill=accent)
            d.ellipse((30,29,34,33),fill=faint)
    elif key=="crash":
        for u in range(12,57,8):
            d.line((u,11,u,50),fill=faint)
        for v in range(12,54,8):
            d.line((10,v,54,v),fill=faint)
        d.line((10,10,10,52,55,52),fill=accent)
        for x in (13,19,25,31,37,43,49):
            d.line((x,52,x,54),fill=accent)
    elif key=="mines":
        for y in range(10,53,9):
            for x in range(10,53,9):
                d.rectangle((x,y,x+7,y+7),outline=faint)
        for x,y in ((9,9),(54,9),(9,54),(54,54)):
            d.point((x,y),fill=accent)
    elif key=="fan_tan":
        for x in (10,22,34,46):
            d.arc((x,21,x+9,40),0,360,fill=accent)
            d.line((x+2,40,x+7,40),fill=faint)
    else:
        rows=(18,36) if key in ("omaha","stud","andar_bahar") else (26,)
        for y in rows:
            for x in (10,19,28,37,46):
                d.rounded_rectangle((x,y,x+7,y+11),radius=1,outline=faint)
        d.line((12,47,52,47),fill=faint)
        if key=="andar_bahar":
            d.line((32,15,32,48),fill=accent)
    return im


def save_atlases():
    instruments=Image.new("RGBA",(128,48))
    for i,icon in enumerate(ICONS):
        instruments.paste(instrument(icon),((i%8)*16,(i//8)*16))
    boards=Image.new("RGB",(256,192))
    for i,key in enumerate(TITLES):
        boards.paste(board_texture(key,i),((i%4)*64,(i//4)*64))
    target=ASSETS / "textures/gui/grand_v3"
    target.mkdir(parents=True,exist_ok=True)
    instruments.save(target/"instruments.png")
    boards.save(target/"baize.png")



def main():
    save_atlases()
    for i,locale in enumerate(("en_us","es_es","es_mx")):
        index=int(i>0)
        path=ASSETS / f"lang/{locale}.json"
        entries=json.loads(path.read_text(encoding="utf-8"))
        entries.update({f"screen.cobbleroyale.grand.{key}":value[index]
                        for key,value in {**TITLES,**UI}.items()})
        for model in catalog():
            label=TITLES[model.key][index] if model.key in TITLES else (
                SPANISH[model.key] if index else model.title)
            entries[f"block.cobbleroyale.{model.registry}"]=label
        json_file(path,entries,pretty=True)


if __name__=="__main__":
    main()
