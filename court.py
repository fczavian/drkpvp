"""Moon court. Coordinates relative to the centre of the entry bridge."""
import random,math
def build_court(a,mats):
    rng=random.Random(4831)
    def mat(m):
        if m not in mats:mats.append(m)
        return mats.index(m)
    def box(x,y,z,u,v,w,m):
        a[y:v+1,z+48:w+49,x+48:u+49]=mat(m)
    def b(x,y,z,m):box(x,y,z,x,y,z,m)
    beam='dark_oak_wood';red='red_nether_bricks';wood='spruce_planks';gold='gold_block';glow='ochre_froglight';tile='deepslate_tiles';white='calcite';jade='oxidized_cut_copper';trim='warped_planks'
    def lamp(x,y,z):
        b(x,y,z,tile);b(x,y+1,z,glow);b(x,y+2,z,trim)
    def line(p,q,m):
        n=max(abs(j-i) for i,j in zip(p,q))*2
        for k in range(n+1):b(*(round(i+(j-i)*k/n) for i,j in zip(p,q)),m)
    box(-35,63,-35,35,127,35,'air')
    box(-35,63,-35,35,63,35,'deepslate')
    for x in range(-35,36):
        for z in range(-35,36):
            u,v=abs(x),abs(z)
            d=math.hypot(x,z-3)
            ground=rng.choice(['grass_block']*5+['moss_block'])
            if d<14 or u<=5 or (v<=4 and u<22) or (u<=15 and -25<=z<=-10) or (v<14 and 12<=u<=19):
                ground=rng.choice(['stone_bricks']*4+['andesite','polished_andesite','stone'])
                if round(d) in (9,13) or u==5:ground=tile
                if round(d)==10 and (u+v)%3==0:ground='cut_copper'
            if 4<u<16 and -10<z<9 and v>4 and (u-10)**2+(v-6)**2<28:
                ground='water' if rng.random()>.07 else 'sea_lantern'
            if u<=4 and -10<=z<=8:
                ground='stripped_spruce_wood' if u==4 or z%5==3 else rng.choice(['oak_planks','spruce_planks','stripped_oak_wood'])
                if u==3:ground='cut_copper'
                if u<3 and abs(z)+u==2:ground='polished_blackstone'
            if u>30 or v>30:
                h=round((max(u,v)-30)*2.7+4*math.cos(x*.43+z*.39)+rng.random()*2)
                if h>0:
                    box(x,65,z,x,64+h,z,rng.choice(['stone','andesite','tuff','cobblestone']))
                    b(x,65+h,z,'moss_block')
            elif ground in ('grass_block','moss_block') and rng.random()<.21:
                b(x,65,z,rng.choice(['short_grass','fern','allium','pink_tulip','azure_bluet']))
            b(x,64,z,ground)
    # Walkways over the reflecting pools
    for s in [-1,1]:
        for z in [-9]:
            b(s*4,65,z,beam);b(s*4,66,z,glow);b(s*4,67,z,trim)
        for z in [-8,-7,5,6,7,8]:b(s*4,65,z,'dark_oak_fence')
        for x in range(13,17):
            for z in range(-10,11):b(s*x,64,z,wood if x!=16 else beam)
    def roof(x,y,z,w,d):
        for k in range(min(w,d)+1):
            for i in range(-w+k,w-k+1):
                for j in range(-d+k,d-k+1):
                    if abs(i)!=w-k and abs(j)!=d-k:continue
                    lift=max(0,abs(i)+abs(j)-w-d+2*k+3)//2 if k<=1 else 0
                    h=y+(k+1)//2+lift
                    b(x+i,h-1,z+j,beam if k==0 else tile)
                    b(x+i,h,z+j,trim if k==0 else jade if k%2 else 'weathered_cut_copper')
                    if k==0 and abs(i)==w and abs(j)==d:b(x+i,h+1,z+j,gold)
        r=min(w,d)
        box(x-w+r,y+(r+1)//2+1,z-d+r,x+w-r,y+(r+1)//2+1,z+d-r,tile)
    def hall(x,z,w,d,h):
        box(x-w,64,z-d,x+w,h,z+d,white)
        for y in (65,66,h-1,h):box(x-w,y,z-d,x+w,y,z+d,beam if y!=66 else red)
        for i in range(-w,w+1):
            for j in range(-d,d+1):
                if abs(i)<w and abs(j)<d:continue
                t=(i+w if abs(j)==d else j+d)%4
                if t==0 or abs(i)==w and abs(j)==d:
                    box(x+i,65,z+j,x+i,h,z+j,'stripped_dark_oak_wood')
                    b(x+i,h-1,z+j,'chiseled_polished_blackstone')
                elif t==2:box(x+i,68,z+j,x+i,h-3,z+j,'shroomlight')
                else:b(x+i,68,z+j,'orange_stained_glass')
        roof(x,h+1,z,w+2,d+2)
    for s in [-1,1]:
        hall(s*25,0,4,12,73)
        hall(s*24,-22,6,6,72)
        hall(s*24,23,6,6,74)
        roof(s*24,81,23,6,6)
        box(s*24-3,77,20,s*24+3,80,26,red)
        for i in [-3,0,3]:
            box(s*24+i,77,20,s*24+i,80,20,beam)
        box(s*24,85,23,s*24,89,23,beam);b(s*24,90,23,gold)
        for z in [-11,-4,4,11]:
            box(s*19,65,z,s*19,71,z,beam);lamp(s*18,68,z)
        for z in [-14,14]:lamp(s*14,65,z)
    # Tall vermilion gate and suspended crescent
    for s in [-1,1]:
        for z in [20,24]:
            x=8*s
            box(x-1,65,z-1,x+1,66,z+1,tile)
            box(x,67,z,x,76,z,'crimson_hyphae')
            for h in [67,73,76]:b(x,h,z,'cut_copper')
        for x in [6,10]:
            box(s*x,72,20,s*x,75,20,beam);lamp(s*x,70,20)
        for z in [19,25]:
            for i in range(3):
                box(s*(7-i),73+i,z,s*(7-i),75,z,red)
    box(-11,74,20,11,74,20,red)
    box(-12,76,19,12,76,25,beam)
    roof(0,77,22,14,5)
    for x in range(-7,8):
        for y in range(-7,8):
            d=math.hypot(x,y)
            if d<=5.8 and math.hypot(x-2.9,y-2.1)>4.85:
                b(x,92+y,29,glow if d>5.0 else gold);b(x,92+y,30,'orange_concrete')
    for x,y in [(2,92),(-8,91),(8,94)]:
        for i in range(-1,2):b(x+i,y,29,gold);b(x,y+i,29,glow)
    # Stage, armour pedestals and champions' gallery
    for x,z in [(-10,11),(-5,14),(0,15),(5,14),(10,11),(-9,-18),(0,-18),(9,-18)]:
        box(x-2,64,z-2,x+2,64,z+2,beam)
        box(x-1,65,z-1,x+1,65,z+1,wood)
        b(x,65,z,'chiseled_polished_blackstone')
        for i in [-1,1]:b(x+i,65,z,'cut_copper')
    hall(0,-27,12,3,72)
    box(-13,65,-23,13,72,-23,tile)
    for x in [-13,-5,5,13]:
        box(x,65,-22,x,73,-22,beam);lamp(x,69,-21)
    def cherry(x,z,h):
        box(x-1,65,z-1,x+1,68,z+1,beam)
        box(x,66,z,x,65+h,z,beam)
        for i in range(9):
            t=i*2.4
            u=x+round(math.sin(t)*rng.randint(3,6));v=z+round(math.cos(t)*rng.randint(3,6))
            y=65+h+rng.randint(-3,3)
            line((x,68,z),(u,y,v),beam)
            for dx in range(-4,5):
                for dz in range(-4,5):
                    for dy in range(-2,3):
                        if dx*dx+dz*dz+dy*dy*3<rng.uniform(9,20):
                            b(u+dx,y+dy,v+dz,rng.choice(['cherry_leaves']*6+['pink_wool','pink_stained_glass']))
            if i%3==1:lamp(u,y-5,v)
    for s in (-1,1):
        cherry(17*s,17,12 if s==1 else 14)
        cherry(17*s,-16,12)
        cherry(29*s,8,16)
        for x,z in [(10,1),(10,-11),(18,7),(18,-7),(12,24),(7,27)]:
            for i in range(-2,3):
                for j in range(-2,3):
                    if i*i+j*j<rng.randint(2,7):
                        b(s*x+i,65,z+j,'flowering_azalea_leaves')
                        if rng.random()<.25:b(s*x+i,66,z+j,'azalea_leaves')
    # Keep approaches, side counters and the bridge landing unobstructed.
    for x,z in [(-5,-1),(-15,0),(-15,-5),(15,-8),(15,-3),(15,3),(15,8),(0,-11)]:
        box(x-1,64,z-1,x+1,64,z+1,wood)
        box(x-1,65,z-1,x+1,68,z+1,'air')
        b(x,64,z,'chiseled_polished_blackstone')
    # Shrine beyond the gate, with a backlit vertical jade motif.
    for x in range(-8,9):
        h=74+(8-abs(x))//2
        box(x,65,29,x,h,30,tile)
        b(x,h,29,jade);b(x,h-1,29,trim)
        if abs(x) in (2,4,7):
            box(x,65,28,x,h-1,28,beam)
            box(x,66,28,x,h-3,28,'prismarine_bricks' if abs(x)==4 else 'warped_wart_block')
        if abs(x)==6:box(x,65,28,x,72,28,'sea_lantern')
        if abs(x)<=5:
            for j in range(4):
                box(x,65+j,23+j,x,65+j,28,'polished_deepslate')
                b(x,65+j,23+j,'stone_bricks')
    for i in range(-3,4):
        b(i,75-abs(i),27,gold);b(i,69+abs(i),27,gold)
    box(0,71,27,0,73,27,glow)
    for s in [-1,1]:
        for x in range(3,11):
            b(s*x,75,19,red if x%2 else beam)
            b(s*x,76,18,'cut_copper' if x%2 else tile)
        for x in [7,9]:
            box(x*s,67,20,x*s,73,20,'red_nether_bricks')
            b(s*x,68,20,'chiseled_polished_blackstone')
        for z in [5,8]:
            for x in [5,6]:
                b(s*x,64,z,beam)
            if z==5:lamp(s*9,65,z)
    for x in range(-3,4):
        b(x,75,19,'cut_copper')
        b(x,74,19,'chiseled_polished_blackstone')
    b(0,74,19,glow)
    return a
