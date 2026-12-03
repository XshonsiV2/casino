"""Monumental furnishings for the two Royale buildings."""

from grand_v3_geometry import Assembly, fan, frame, lantern, panel, pedestal, radial_points, raster_disc, terraces


def decor(key, title, dims, root, *legacy):
    return Assembly(key,title,dims,root,legacy=legacy,category="furniture",registry=key)


def counter():
    m=decor("royale_reception","Royale Reception",(4,2,2),(1,0,0),"casino_counter")
    for x0,x1,z0,z1 in ((2,17,2,30),(17,47,2,18),(47,62,2,30)):
        m.box("Reception/ebony kickboard","ebony",x0,0,z0,x1,1.5,z1,solid=True)
        m.box("Reception/trim","brass",x0,1.5,z0,x1,2.5,z1)
        m.box("Reception/cabinet","walnut",x0+.5,2.5,z0+.5,x1-.5,17,z1-.5,solid=True)
        m.box("Reception/counter lip","ebony",x0-.4,17,z0-.6,x1+.4,18.2,z1+.6,solid=True)
        m.box("Reception/marquetry rim","gold",x0-.4,18.2,z0-.55,x1+.4,18.9,z1+.55)
        m.box("Reception/counter stone","marble",x0-.2,18.9,z0-.4,x1+.2,19.8,z1+.4,solid=True)
    for x0,x1 in ((4.4,14.5),(18.8,30.8),(33.2,45.2),(49,59.6)):
        panel(m,"Reception/raised front",x0,x1,4,15.5,2.5,"walnut","copper")
        fan(m,"Reception/medallion", (x0+x1)/2,7,.58,7,5,"brass")
    for x in (9.5,54.5):
        lantern(m,"Reception/service lamp",x,19.8,21,4.8,8.2)
    for x in (9,54.8):
        m.box("Reception/return cabinet kick","ebony",x-5,1,24,x+5,1.95,30.02)
        panel(m,"Reception/service drawer",x-5.2,x+5.2,9.9,16.7,29.6,"walnut_end","copper",back=True)
    for y,r,mat in ((19.8,2.1,"brass_dark"),(20.3,1.65,"brass"),(21.1,.8,"gold")):
        raster_disc(m,"Reception/service bell",39,y,10,r,0,.8,mat,step=.5)
    m.box("Reception/ledger cover","oxblood",24.1,19.8,7.5,31.7,20.22,13.1)
    m.box("Reception/ledger folios","ivory",24.4,20.22,7.7,31.1,20.65,12.9)
    m.box("Reception/ledger spine","copper",24.3,20.23,7.6,25,20.71,12.95)
    return m


def chandelier():
    m=decor("royale_chandelier","Royale Chandelier",(3,3,3),(1,2,1))
    raster_disc(m,"Suspension/ceiling crown",24,45.5,24,7,0,2.5,"brass_dark",step=1,solid=True)
    m.box("Suspension/chain spine","brass",23,27,23,25,45.5,25,solid=True)
    for y in (29,33,37,41):
        frame(m,"Suspension/balanced collar","ebony",21.5,y,21.5,26.5,26.5,.65,1.2)
    for y,r,mat in ((24,14,"ebony"),(25.5,13.4,"brass"),(27,8,"copper"),(28,6,"gold")):
        raster_disc(m,"Crown/machined canopy",24,y,24,r,0,1.5,mat,step=1,solid=True)
    for x,z in ((7,14),(7,34),(41,14),(41,34),(14,7),(34,7),(14,41),(34,41)):
        arm_x,arm_z=24+(x-24)*.58,24+(z-24)*.58
        m.box("Crown/cantilever","brass_dark",min(x,arm_x)-.65,23,min(z,arm_z)-.65,
              max(x,arm_x)+.65,24.5,max(z,arm_z)+.65,solid=True)
        m.box("Crown/pendant","brass",x-.55,18,z-.55,x+.55,23,z+.55,solid=True)
        lantern(m,"Crown/eight shades",x,8,z,5.8,10)
        raster_disc(m,"Crown/shade umbrella",x,17.3,z,3.9,2.6,.95,"brass_dark",step=.75)
    for x,z in ((18,18),(30,18),(18,30),(30,30)):
        m.box("Crown/interior chain","brass_dark",x-.7,14,z-.7,x+.7,24,z+.7,solid=True)
        lantern(m,"Crown/inner shades",x,4,z,5,10,"opal")
    lantern(m,"Crown/central drop",24,0,24,7.3,14,"opal")
    raster_disc(m,"Crown/crystal collar",24,4,24,4.4,3.7,1.2,"gold",step=.75)
    raster_disc(m,"Crown/central shade cap",24,13.4,24,5.2,3.7,1.1,"brass",step=.75)
    m.anchor("light",24,7,24)
    return m


def automaton():
    m=decor("royale_automaton_grand","Royale Doorman",(2,2,3),(0,0,0),"royale_automaton")
    for y0,y1,r,mat in ((0,1,19,"ebony"),(1,2,18,"brass_dark"),(2,3.1,16.5,"walnut")):
        # Keep the pedestal in a two-block square while chamfering the corners.
        for z,rim in ((1,9.7),(5,13.8),(10,14.6),(23,13.5),(27,9.7)):
            z1={1:5,5:10,10:23,23:27,27:31}[z]
            w=min(rim,r*.79)
            m.box("Dais/stepped octagon",mat,16-w,y0,z,16+w,y1,z1,solid=True)
    for x in (12.3,19.7):
        m.box("Figure/shoe","ebony",x-2.6,3.1,11,x+2.6,5.25,21,solid=True)
        m.box("Figure/trousers","ebony",x-1.7,5.25,15,x+1.7,18,20,solid=True)
        m.box("Figure/pinstripe","brass_dark",x-1.45,7,14.8,x-.95,16.7,15)
    m.box("Figure/waist","burgundy",10,16.5,14.5,22,20.2,22,solid=True)
    m.box("Figure/tailcoat","ebony",8.4,20,13.5,23.6,29,22.5,solid=True)
    m.box("Figure/shoulders","walnut",6.6,28,14,25.4,31,22,solid=True)
    m.box("Figure/bib","ivory",13.25,20.2,13,18.75,29,13.5)
    m.box("Figure/waistcoat","oxblood",12.2,20,12.68,19.8,24.5,13)
    for x,y in ((15,21),(17,21),(15,22.5),(17,22.5),(15,24),(17,24)):
        m.box("Figure/vest button","gold",x-.25,y,12.44,x+.25,y+.43,12.8)
    m.box("Figure/bow knot","brass_dark",15.5,27.65,12.43,16.5,28.65,13.19)
    for x in (13.65,16.6):
        m.box("Figure/bow wing","oxblood",x,27.28,12.63,x+1.75,28.91,13.2)
    for i in range(4):
        y=20.6+i*1.75
        for sign in (-1,1):
            x=16+sign*(2.5+i*.6)
            m.box("Figure/stepped lapel","copper",x-.58,y,12.5,x+.58,y+1.7,13.7)
    for x in (6,26):
        m.box("Figure/shoulder joint","brass_dark",x-1.7,26.6,15.8,x+1.7,29.9,19.5,solid=True)
        m.box("Figure/upper arm","ebony",x-1.95,22.3,15.5,x+1.95,27.8,20,solid=True)
        m.box("Figure/hinge","brass",x-1.35,20.6,15.6,x+1.35,22.3,19.9)
        m.box("Figure/glove","ivory",x-1.24,19.05,12.5,x+1.24,20.6,19.9)
    m.box("Head/collar","brass_dark",13.5,29,15,18.5,34.25,21,solid=True)
    m.box("Head/face casing","copper",10.5,33,12.4,21.5,42.4,22.7,solid=True)
    m.box("Head/mask","obsidian",11.45,34.4,11.8,20.55,40.6,12.4)
    for x in (13,19):
        m.box("Head/iris","mint",x-1.15,37.3,11.4,x+1.15,38.7,11.8)
        m.box("Head/brow molding","gold",x-1.7,39.14,11.35,x+1.7,39.57,12.05)
        m.box("Head/eyelid sill","brass_dark",x-1.45,37.02,11.35,x+1.45,37.28,11.85)
    for side in (9.9,21.5):
        m.box("Head/temple knuckle","brass_dark",side,35.6,15.3,side+.65,39.6,19.4)
        m.box("Head/lateral pin","gold",side-.21,36.8,16.6,side+.81,38.4,18)
    m.box("Head/mouth","gold",14.2,35.5,11.6,17.8,36.12,11.8)
    m.box("Head/hat brim","ebony",8,42.4,11,24,43.5,24,solid=True)
    m.box("Head/hat sash","burgundy",10,43.5,13,22,44.75,22)
    m.box("Head/hat crown","ebony",10.5,44.75,13.5,21.5,48,21.5,solid=True)
    m.box("Head/hat insignia","nickel",15.2,43.65,12.72,16.8,44.7,13.03)
    panel(m,"Figure/clockwork breastplate",11.5,20.5,21.2,28.2,22.5,"walnut_end","brass",back=True)
    raster_disc(m,"Figure/winding key",16,24.4,24.18,1.5,.75,.7,"nickel",axis="z",step=.5)
    return m


def sofa():
    m=decor("royale_settee","Royale Settee",(3,2,2),(1,0,0),"velvet_chair","high_back_chair")
    for x in (6,24,42):
        for z in (6,25):
            pedestal(m,"Frame/turned support",x,z,8,3.7,2.7)
    m.box("Frame/stretcher","walnut",4,6,4,44,8,27,solid=True)
    m.box("Frame/brass piping","brass",3,8,4,45,9,27)
    for i in range(3):
        x=7.4+i*11.1
        m.box("Upholstery/separate cushion","burgundy",x,9,5.5,x+10.6,12.2,23.6,solid=True)
        m.box("Upholstery/pressed seat crown","burgundy",x+.7,12.2,6.2,x+9.9,12.65,22.2)
        m.box("Upholstery/seat seam","oxblood",x+.7,10.8,5.36,x+9.9,11.21,5.5)
        m.box("Upholstery/tufted back","burgundy",x,11.3,22.3,x+10.6,25.2,27,solid=True)
        for j in range(2):
            for y in (16,21):
                xx=x+2.8+j*4.9
                m.box("Upholstery/tuft shadow","oxblood",xx-.7,y-.4,22.16,xx+.7,y+.79,22.32)
                m.box("Upholstery/button","brass_dark",xx-.35,y,22,xx+.35,y+.55,22.3)
    for x in (5,43):
        m.box("Frame/carved arm","walnut",x-2.8,10,5.3,x+2.8,17.5,25.8,solid=True)
        m.box("Upholstery/arm roll","burgundy",x-3.5,17.5,5,x+3.5,19.6,27)
        m.box("Frame/back finial","brass_dark",x-2.2,19.6,23.5,x+2.2,28.7,29.2,solid=True)
    m.box("Frame/crown rail","ebony",3,25.25,24,45,27.2,29,solid=True)
    m.box("Frame/back ebony stretcher","ebony",4,11,27,44,12.15,27.7)
    m.box("Frame/cast toe strip","copper",5,7.2,3.81,43,7.65,4.1)
    m.box("Frame/royale crest","brass",16,27.2,24.4,32,28.1,27.8)
    fan(m,"Frame/crown crest",24,28.2,25,10,3.8,"gold")
    for x in range(3):
        m.seat(x,0,mount_y=12.65,facing="north")
    return m


def screen():
    m=decor("royale_screen","Royale Lattice",(3,1,3),(1,0,0))
    for x in (4,24,44):
        pedestal(m,"Lattice/post shoe",x,8,9,3.3,2.8)
        m.box("Lattice/jamb","walnut",x-1.25,9,6.15,x+1.25,41,9.85,solid=True)
        m.box("Lattice/upright strip","gold",x-.3,9,5.95,x+.3,40,6.2)
        lantern(m,"Lattice/post lantern",x,41,8,5.1,7)
    for x0,x1 in ((5.25,22.75),(25.25,42.75)):
        m.box("Lattice/lower solid panel","walnut",x0,8,5,x1,21,11,solid=True)
        panel(m,"Lattice/lower relief",x0+.6,x1-.6,9.6,19.6,5,"lake","gold")
        for i in range(7):
            x=x0+1.25+i*2.45
            m.box("Lattice/reed","brass",x-.32,21,7.4,x+.32,38.3-abs(i-3),8.6,solid=True)
            for y in (25+abs(i-3)*1.52, 34-abs(i-3)*1.52):
                m.box("Lattice/terraced lozenge","copper",x-1.25,y,7.08,x+1.25,y+.72,7.55)
        m.box("Lattice/handrail","ebony",x0,37,5.5,x1,38.4,10.5,solid=True)
        fan(m,"Lattice/fan crest",(x0+x1)/2,38.75,6,14,4.6)
    return m


def column():
    m=decor("royale_column","Royale Column",(2,2,5),(0,0,0))
    for y0,y1,r,mat in ((0,1.2,14,"ebony"),(1.2,2.3,13,"brass"),(2.3,4.5,11.5,"marble"),
                         (4.5,8,10,"porphyry"),(8,10,8.7,"gold"),(10,66,6.5,"marble"),
                         (66,68.5,8.3,"brass"),(68.5,73,10.8,"porphyry"),(73,76,12,"ebony"),
                         (76,78.3,13.8,"brass_dark"),(78.3,80,14.7,"marble")):
        m.box("Column/assembly",mat,16-r,y0,16-r,16+r,y1,16+r,solid=True)
    for n in range(5):
        pos=11+n*2.5
        for y0,y1,mat in ((12,65,"brass_dark"),(65,66,"gold")):
            for z0,z1 in ((9.15,9.54),(22.46,22.85)):
                m.box("Column/fluting",mat,pos-.38,y0,z0,pos+.38,y1,z1)
            for x0,x1 in ((9.15,9.54),(22.46,22.85)):
                m.box("Column/fluting",mat,x0,y0,pos-.38,x1,y1,pos+.38)
    for x in (9,23):
        for z in (9,23):
            m.box("Column/end shoes","brass_dark",x-1.25,4.35,z-1.25,x+1.25,8.1,z+1.25)
            m.box("Column/capital pilaster","brass",x-1.25,69,z-1.25,x+1.25,74.15,z+1.25)
    return m


def lamp():
    m=decor("royale_floor_lamp","Royale Standing Lamp",(1,1,3),(0,0,0),"art_deco_lamp")
    pedestal(m,"Lamp/stepped foot",8,8,10,6,4)
    m.box("Lamp/shaft","ebony",6.7,10,6.7,9.3,33,9.3,solid=True)
    for x in (6.7,9):
        for z in (6.7,9):
            m.box("Lamp/ribs","brass",x-.28,11,z-.28,x+.28,32,z+.28)
    for y in (11,26,32):
        m.box("Lamp/collars","copper",5.7,y,5.7,10.3,y+1.1,10.3)
    lantern(m,"Lamp/opal core",8,33,8,7.8,15,"opal")
    for y,r in ((34,5.6),(35.15,6.4),(43.5,6.4),(44.65,5.6)):
        raster_disc(m,"Lamp/crown and skirt",8,y,8,r,r-1.46,1.15,"brass",step=.65)
    for x,z in radial_points(8,8,5.75,8):
        m.box("Lamp/window mullion","copper",x-.33,35.4,z-.33,x+.33,43.5,z+.33)
    m.anchor("light",8,40,8)
    return m


def vitrine():
    m=decor("royale_vitrine","Royale Cabinet of Curiosities",(3,2,2),(1,0,0))
    m.box("Cabinet/plinth","walnut",2.8,0,3.5,45.2,13,29,solid=True)
    m.box("Cabinet/inlay","copper",2.2,1,2.9,45.8,2.2,29.6)
    m.box("Cabinet/sill","ebony",2,13,3,46,14.5,30,solid=True)
    for x in (5.9,24,42.1):
        for z in (6,27):
            m.box("Cabinet/frame stanchion","brass_dark",x-.6,14.5,z-.63,x+.6,27,z+.63,solid=True)
    m.box("Cabinet/top glazing","glass",6,26.45,6,42,27,27,solid=True)
    for z in (5.95,26.7):
        m.box("Cabinet/long glazing","glass",6,14.5,z,42,26.45,z+.25,solid=True)
    for x in (5.9,41.85):
        m.box("Cabinet/end glazing","glass",x,14.5,6.2,x+.25,26.45,26.7,solid=True)
    frame(m,"Cabinet/canopy","brass",3,27,4.5,45,28,1.1,1.32)
    m.box("Cabinet/wood canopy","walnut",4,28.8,5.6,44,29.95,27)
    lantern(m,"Cabinet/canopy finial",24,27.5,17,4.1,4.5,"mint")
    for a,b in ((5.2,15.5),(18.85,29.15),(32.5,42.8)):
        panel(m,"Cabinet/drawer",a,b,3.65,11.8,3.5,trim="copper")
    for x in (11,24,37):
        raster_disc(m,"Curio/plinth",x,14.5,17,4.25,0,.82,"brass_dark",step=.5)
    for y,r in ((15.32,2.75),(16.8,3.55),(18.3,2.65),(20,1.62),(21,.91)):
        raster_disc(m,"Curio/faceted emerald",11,y,17,r,0,1.55,"jade",step=.5)
    m.box("Curio/orrery support","nickel",23.5,15.32,16.5,24.5,22.6,17.5)
    raster_disc(m,"Curio/orrery ring",24,20.3,16,4.1,3.45,.74,"brass",axis="z",step=.5)
    raster_disc(m,"Curio/orrery equator",24,20.5,17,3.65,3.1,.65,"copper",step=.5)
    for y,r in ((19.05,1.15),(19.8,1.65),(21.2,1.15)):
        raster_disc(m,"Curio/orrery ceramic globe",24,y,17,r,0,.77,"lapis",step=.5)
    for y,r,mat in ((15.32,2.8,"lapis"),(16.65,3.3,"lapis"),(18.7,2.7,"lapis"),
                    (20.15,1.38,"nickel"),(21.4,1.63,"copper"),(22.4,.8,"gold")):
        raster_disc(m,"Curio/distillation vessel",37,y,17,r,0,1.35,mat,step=.5)
    return m


def rug():
    m=decor("royale_carpet","Royale Marquetry Carpet",(3,3,1),(1,0,1))
    m.box("Carpet/wool field","burgundy",0,0,0,48,.22,48)
    for x,z in ((2,2),(2,42),(42,2),(42,42)):
        m.box("Carpet/copper corner","copper",x,.22,z,x+4,.29,z+4)
    frame(m,"Carpet/double border","gold",1,.22,1,47,47,1.15,.08)
    frame(m,"Carpet/lake border","lake",3.6,.22,3.6,44.4,44.4,2,.07)
    for i in range(21):
        inset=abs(i-10)
        m.box("Carpet/stepped diamond","brass_dark",10+inset,.23,8.25+i*1.5,38-inset,.29,9.75+i*1.5)
        m.box("Carpet/central lozenge","felt",13+inset,.29,8.25+i*1.5,35-inset,.33,9.75+i*1.5)
    for z,sign in ((6.15,1),(41.85,-1)):
        for i in range(8):
            dz=sign*i*.72
            m.box("Carpet/ray medallion","gold",18+i*.7,.335,z+dz-.38,30-i*.7,.385,z+dz+.38)
    for z in (13,23,33):
        for x in (7.8,40.2):
            m.box("Carpet/side key","copper",x-.8,.235,z-1.6,x+.8,.31,z+1.6)
    return m


def wayfinding(key,label):
    m=decor("royale_sign_"+key,label,(2,1,2),(0,0,0))
    for x in (6.5,25.5):
        pedestal(m,"Sign/foot",x,8,8,4,3)
        m.box("Sign/post","walnut",x-1.1,8,6.85,x+1.1,25.5,9.15,solid=True)
        m.box("Sign/brass strip","brass",x-.33,10,6.45,x+.33,24.1,6.95)
    m.box("Sign/back","ebony",2,18,5.25,30,29.8,10.75,solid=True)
    m.box("Sign/jamb","copper",2.65,18.7,4.7,29.35,29.1,5.3)
    m.box("Sign/enamel name","mark_sign_"+key,3.7,19.55,4.4,28.3,28.35,4.7)
    m.box("Sign/top stair","brass_dark",7,29.8,5.9,25,31.15,10.1)
    m.box("Sign/crown","gold",12,31.15,6.45,20,32,9.55)
    motif = {"royale": ((12.5,19.5),(13.4,18.6),(14.6,17.4)),
             "cards": ((13.5,18.5),(12.4,19.6),(14,18)),
             "classic": ((11.1,20.9),(13.8,18.2),(15,17)),
             "mechanisms": ((11.5,20.5),(11.5,20.5),(12.9,19.1))}[key]
    for i,(cx0,cx1) in enumerate(motif):
        m.box("Sign/cast finial relief","nickel" if key=="mechanisms" else "copper",
              cx0,15.7+i*.88,4.82,cx1,16.58+i*.88,5.68)
    return m


def table_perch():
    m=decor("royale_table_perch","Royale Table Perch",(1,1,1),(0,0,0))
    for x in (3.2,12.8):
        for z in (3.3,12.7):
            m.box("Perch/cast shoe","brass_dark",x-1.4,0,z-1.4,x+1.4,1.15,z+1.4,solid=True)
            m.box("Perch/turned stem","walnut",x-.85,1.15,z-.85,x+.85,6.4,z+.85,solid=True)
            m.box("Perch/ferrule","brass",x-1.1,4.2,z-1.1,x+1.1,4.95,z+1.1)
    m.box("Perch/wood frame","walnut",1.35,5.55,1.4,14.65,6.4,14.6,solid=True)
    m.box("Perch/copper piping","copper",1.2,6.4,1.25,14.8,6.8,14.75)
    m.box("Perch/upholstery","burgundy",1.5,6.8,1.55,14.5,7.7,14.45,solid=True)
    m.box("Perch/inset pad","burgundy",2.3,7.7,2.4,13.7,8,13.65)
    frame(m,"Perch/recessed welt","oxblood",2,7.65,2.1,14,14,.32,.16)
    for x in (3.2,12.8):
        m.box("Perch/side stretcher","walnut_end",x-.68,2.8,3.5,x+.68,3.65,12.5)
    m.anchor("mount",8,8,8)
    return m


def furnishing():
    return [counter(),chandelier(),automaton(),sofa(),screen(),column(),lamp(),vitrine(),rug(),
            wayfinding("royale","Royale"),wayfinding("classic","Classics"),wayfinding("cards","Cards"),
            wayfinding("mechanisms","Mechanisms"),table_perch()]
