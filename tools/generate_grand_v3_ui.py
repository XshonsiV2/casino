"""Original pixel icons and English/Spanish labels for the Grand client screens."""

import json
from PIL import Image, ImageDraw

from generate_grand_v3 import ASSETS, catalog, json_file, rgb

ICONS=("lock","check","danger","crown","sun","up","down","die_one","die_two","die_three","die_four",
       "die_five","die_six","diamond","cover","star","rocket","card_back","target","ball")
TITLES={
    "coin_flip":("Coin Flip · Poké Token Mint","Moneda · Ceca Poké Token"),
    "hilo":("Hi-Lo · Trainer Card Terminal","Mayor o menor · Terminal de Cartas"),
    "chuck_a_luck":("Chuck-a-Luck · Electric Dice Chamber","Chuck-a-Luck · Cámara Eléctrica"),
    "red_dog":("Red Dog · Fire-Type Card Table","Red Dog · Mesa Fuego"),
    "fan_tan":("Fan-Tan · Johto Fortune Pavilion","Fan-Tan · Pabellón Johto"),
    "andar_bahar":("Andar Bahar · Hoenn Dual Shrine","Andar Bahar · Santuario Hoenn"),
    "boule":("Boule · Elemental Sphere Arena","Boule · Arena de Esferas"),
    "stud":("Caribbean Stud · Alola Resort","Caribbean Stud · Salón Alola"),
    "mines":("Mines · Underground Crystal Vault","Minas · Bóveda Subterránea"),
    "limbo":("Limbo · Psychic Energy Reactor","Limbo · Reactor Psíquico"),
    "crash":("Crash · Celestial Flight Simulator","Crash · Vuelo Celestial"),
    "omaha":("Omaha · Champion's Royal Table","Omaha · Mesa Real del Campeón"),
}
UI={
    "waiting":("Waiting for table","Esperando a la mesa"),
    "red_dog_result_consecutive_push":("Consecutive ranks","Valores consecutivos"),
    "red_dog_result_pair_triple":("Three of a kind","Trío"),
    "red_dog_result_pair_push":("Pair push","Empate por pareja"),
    "red_dog_result_in_spread":("Inside the spread","Dentro del intervalo"),
    "red_dog_result_out_of_spread":("Outside the spread","Fuera del intervalo"),
    "red_dog_result_passed":("Passed","Pasó"),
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
    ink,shade,light,cloth=[rgb(s) for s in ("0b0d1a","2b2248","f8f2e4","184f3c")]
    gold,red,jade,cyan,violet=[rgb(s) for s in ("f5d06a","e03a4c","4ee08a","5ce1ff","c770ff")]
    if name=="lock":
        d.arc((4,1,11,9),180,360,fill=gold,width=2)
        d.rectangle((3,6,12,13),fill=shade,outline=gold)
        d.line((7,8,7,11),fill=cyan,width=2)
    elif name=="check":
        d.line(((3,8),(6,11),(12,4)),fill=jade,width=2)
    elif name=="danger":
        d.polygon(((8,1),(14,13),(2,13)),fill=red,outline=gold)
        d.line((8,5,8,9),fill=light,width=2)
        d.point((8,11),fill=light)
    elif name=="crown":
        d.polygon(((2,3),(5,7),(8,2),(11,7),(14,3),(12,12),(4,12)),fill=gold,outline=ink)
        d.line((4,13,12,13),fill=light)
        d.point((8,9),fill=red)
    elif name=="sun":
        d.ellipse((3,3,12,12),fill=gold,outline=ink)
        d.ellipse((5,5,10,10),fill=light)
        d.line((4,8,11,8),fill=ink)
        d.point((8,8),fill=red)
    elif name in ("up","down"):
        if name=="up":
            d.polygon(((7,2),(13,8),(10,8),(10,13),(5,13),(5,8),(2,8)),fill=jade,outline=ink)
        else:
            d.polygon(((7,13),(13,7),(10,7),(10,2),(5,2),(5,7),(2,7)),fill=red,outline=ink)
    elif name.startswith("die_"):
        d.rounded_rectangle((1,1,14,14),radius=2,fill=light,outline=gold)
        face=ICONS.index(name)-ICONS.index("die_one")+1
        dots=(((7,7),),((4,4),(10,10)),((4,4),(7,7),(10,10)),((4,4),(4,10),(10,4),(10,10)),
              ((4,4),(4,10),(10,4),(10,10),(7,7)),((4,4),(4,7),(4,10),(10,4),(10,7),(10,10)))
        for x,y in dots[face-1]:
            d.rectangle((x,y,x+1,y+1),fill=red if face==1 else ink)
    elif name=="diamond":
        d.polygon(((8,1),(14,6),(8,14),(2,6)),fill=cyan,outline=light)
        d.line(((2,6),(14,6)),fill=light)
        d.line(((8,1),(10,6),(8,14)),fill=violet)
    elif name=="cover":
        d.ellipse((2,9,13,13),fill=shade,outline=gold)
        d.rectangle((3,7,12,10),fill=red)
        d.ellipse((3,4,12,9),fill=red,outline=gold)
        d.rectangle((7,2,9,4),fill=gold)
    elif name=="star":
        d.polygon(((8,1),(10,6),(14,6),(11,9),(12,14),(8,11),(4,14),(5,9),(2,6),(6,6)),fill=gold)
    elif name=="rocket":
        d.ellipse((4,2,12,10),fill=red,outline=gold)
        d.pieslice((4,2,12,10),0,180,fill=light,outline=gold)
        d.line((4,6,12,6),fill=ink)
        d.point((8,6),fill=gold)
        d.polygon(((5,10),(11,10),(8,15)),fill=violet)
        d.line((8,11,8,14),fill=gold)
    elif name=="card_back":
        d.rectangle((3,1,12,14),fill=red,outline=gold)
        d.ellipse((6,5,10,9),fill=light,outline=ink)
        d.line((6,7,10,7),fill=ink)
    elif name=="target":
        d.ellipse((2,2,13,13),outline=gold,width=2)
        d.ellipse((5,5,10,10),fill=violet,outline=light)
        d.point((8,8),fill=gold)
    elif name=="ball":
        d.ellipse((3,3,12,12),fill=gold,outline=ink)
        d.rectangle((5,5,7,6),fill=light)
    return im


BOARD_PALETTE=(
    ("2f1d14","f5d06a"),("3a1220","f26b78"),("13203d","5ce1ff"),("3d141b","ff9b52"),
    ("2e121e","f0c858"),("24153c","e484ff"),("132033","f5d06a"),("103c2c","5ee6a0"),
    ("1c1638","5ce1ff"),("261242","d884ff"),("191033","f07aff"),("161c3d","f5d06a"),
)

# Five classics in GameTheme order, followed by the twelve GrandLayout games.
TERMINAL_ICONS = (
    ("f5d06a", ((2,11),(6,3),(10,5),(13,12),(2,11)), ((6,3),(7,10),(10,5))),
    ("4ee08a", ((3,12),(5,7),(11,3),(13,7),(10,11),(3,12)), ((4,11),(10,6))),
    ("f5d06a", ((11,3),(6,3),(3,6),(3,10),(6,13),(11,13),(13,10)), ((11,3),(8,6),(8,9),(13,10))),
    ("e03a4c", ((4,3),(11,3),(13,5),(13,10),(11,12),(4,12),(2,10),(2,5),(4,3)), ((4,8),(11,8))),
    ("f5d06a", ((4,3),(11,3),(13,5),(13,10),(11,12),(4,12),(2,10),(2,5),(4,3)), ((2,8),(13,8))),
    ("f5d06a", ((4,4),(11,4),(13,7),(11,11),(4,11),(2,7),(4,4)), ((5,8),(8,6),(11,8))),
    ("ff6b7c", ((2,5),(8,5)), ((5,2),(5,8)), ((8,11),(13,11))),
    ("5ce1ff", ((3,3),(3,10),(6,13),(10,13),(13,10),(13,3)), ((3,5),(6,5)), ((10,5),(13,5))),
    ("ff964f", ((3,12),(6,4),(8,9),(12,3),(13,12),(3,12))),
    ("f5d06a", ((3,10),(3,7),(6,4),(10,4),(13,7),(13,10),(3,10)), ((4,12),(12,12))),
    ("d884ff", ((8,2),(13,8),(8,13),(3,8),(8,2)), ((8,4),(8,11))),
    ("5ce1ff", ((8,2),(10,6),(14,8),(10,10),(8,14),(6,10),(2,8),(6,6),(8,2))),
    ("4ee08a", ((2,6),(6,9),(8,13),(10,9),(14,6)), ((4,4),(8,7),(12,4))),
    ("5ce1ff", ((5,2),(10,2),(13,6),(8,13),(2,6),(5,2)), ((2,6),(13,6)), ((5,2),(6,6),(8,13))),
    ("d884ff", ((5,3),(10,3),(13,6),(13,10),(10,13),(5,13),(2,10),(2,6),(5,3)), ((8,11),(8,5),(11,5))),
    ("ff7af0", ((5,12),(5,6),(8,2),(11,6),(11,12),(5,12)), ((5,8),(2,11)), ((11,8),(14,11))),
    ("f5d06a", ((8,2),(12,8),(8,13),(4,8),(8,2)), ((2,8),(4,8)), ((12,8),(14,8))),
)


def terminal_icons():
    atlas = Image.new("RGBA", (128, 48))
    draw = ImageDraw.Draw(atlas)
    for index, (color, *strokes) in enumerate(TERMINAL_ICONS):
        ox, oy = (index % 8)*16, (index//8)*16
        draw.polygon([(ox+x, oy+y) for x, y in ((4, 0), (13, 0), (15, 3), (15, 12),
                      (12, 15), (3, 15), (0, 12), (0, 4))], fill="#111428")
        draw.point((ox + 12, oy + 13), fill="#f5d06a")
        for stroke in strokes:
            draw.line(tuple((ox+x, oy+y) for x,y in stroke), fill="#0b0d1a", width=3)
            draw.line(tuple((ox+x, oy+y) for x,y in stroke), fill="#"+color, width=1)
    return atlas


def board_texture(key,index):
    base,accent=map(rgb,BOARD_PALETTE[index])
    im=Image.new("RGB",(64,64),base)
    d=ImageDraw.Draw(im)
    faint=tuple((a*5+b)//6 for a,b in zip(base,accent))
    frame=tuple((a+b)//2 for a,b in zip(base,accent))
    shade = tuple(max(0, value-16) for value in base)
    d.rectangle((0, 0, 63, 63), fill=shade)
    d.polygon(((5, 2), (58, 2), (62, 6), (62, 57), (57, 62), (6, 62),
               (2, 58), (2, 6)), fill=base)
    d.line(((58, 3), (61, 7), (61, 55)), fill=frame)
    d.line(((2, 56), (6, 61), (55, 61)), fill=frame)
    d.line((7, 4, 28, 4), fill=accent)
    d.line((38, 59, 55, 59), fill=accent)
    for x in range(6, 58, 6):
        d.point((x, 7), fill=faint)
        d.point((63-x, 56), fill=faint)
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
    terminal_icons().save(target/"terminal_icons.png")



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
