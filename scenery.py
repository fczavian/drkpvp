"""Generate the same authored block runs for offline Anvil and live arena copies."""
import numpy as np, math, gzip, hashlib, struct
from pathlib import Path
themes = {
'Sword':'grass_block stone_bricks blue_terracotta oak_log oak_leaves keep',
'Axe':'grass_block spruce_planks dark_oak_planks spruce_log spruce_leaves mill',
'Mace':'calcite quartz_bricks oxidized_copper warped_stem warped_wart_block shrine',
'Spear':'grass_block tuff_bricks cut_copper acacia_log acacia_leaves gate',
'SpearMace':'smooth_basalt deepslate_bricks weathered_copper warped_stem warped_wart_block keep',
'ElytraMace':'smooth_quartz quartz_pillar blue_stained_glass end_stone_bricks purpur_block shrine',
'NethPot':'grass_block mossy_stone_bricks dark_oak_planks spruce_log oak_leaves watch',
'DiaPot':'grass_block quartz_bricks prismarine_bricks birch_log cherry_leaves shrine',
'SMP':'grass_block bricks spruce_planks oak_log oak_leaves mill',
'Crystal':'smooth_basalt obsidian amethyst_block blackstone purple_stained_glass spire',
'Anchor':'crimson_nylium nether_bricks red_nether_bricks crimson_stem nether_wart_block gate',
'UHC':'grass_block cobblestone spruce_planks oak_log spruce_leaves mine',
'Cart':'andesite bricks dark_oak_planks stripped_spruce_log azalea_leaves rail',
'Bow':'grass_block white_terracotta orange_terracotta oak_log flowering_azalea_leaves mill',
'Gapple':'grass_block sandstone gold_block oak_log flowering_azalea_leaves gate',
'Boxing':'gray_concrete blackstone purple_concrete polished_basalt amethyst_block rail',
'Sumo':'spruce_planks dark_oak_planks red_terracotta cherry_log cherry_leaves shrine',
'Sand':'sand sandstone cut_red_sandstone jungle_log jungle_leaves watch'}
out=Path('src/main/resources/scenes')
def generate(path):
    kit,d,f=path.stem.split('-');d=int(d);ffa=f=='true'
    if kit in ('Editor','Lobby'):return
    floor,wall,roof,wood,leaf,style=themes[kit].split()
    old=path.read_bytes()
    r=(67 if 'Spear' in kit else 52 if kit in ('Boxing','Sumo') else 58 if kit in ('UHC','Crystal','Anchor','Mace','ElytraMace') else 56) if ffa else math.isqrt(len(old)//2)//2
    a=np.zeros((2*r+1,2*r+1,2),np.int8)
    for x in range(-r,r+1):
        for z in range(-r,r+1):
            h=64
            if kit in ('Sand','UHC'):h+=round(2*math.sin(x*.23+d)*math.cos(z*.22))
            if ffa and floor=='grass_block' and kit!='UHC':h+=round(1.45*math.sin(x*.103)*math.sin(z*.086+d)*min(1,math.hypot(x,z)/17))
            if not ffa and kit=='Sumo' and math.hypot(x,z)>7:h=40
            a[x+r,z+r,0]=h
    if old!=a.tobytes():
        (out/(path.stem+'.old')).write_text(hashlib.sha256(old).hexdigest())
        path.write_bytes(a.tobytes())
    (out/path.name).write_bytes(path.read_bytes())
    runs=[]
    def put(x,z,y,n,m):
        if max(abs(x),abs(z))<r:runs.append((x,z,y,n,m))
    for x in range(1-r,r):
        for z in range(1-r,r):
            h=int(a[x+r,z+r,0]);edge=max(abs(x),abs(z))
            v=min(abs(x),abs(z))
            top=floor
            if edge==r-2 or (not ffa and floor!='grass_block' and (edge==r-6 or (v+d)%11==0 and edge>r-10)):top=roof
            if floor=='grass_block' and edge>r-10 and (x*397+z*113+x*z)%9<2:top='moss_block'
            put(x,z,h,1,top)
            if edge==r-1:
                n=3+round(1.4*math.sin(v*.28+d))+int(v%9==0)*2
                put(x,z,h+1,n,wood if v%9==0 else wall)
                put(x,z,h+n+1,1,'ochre_froglight' if v%9==0 else roof)
    def tree(x,z,i):
        h=int(a[x+r,z+r,0]);n=5+(i+d)%4
        put(x,z,h+1,n,wood)
        for j in range(3):
            t=i+j*2.1;u=round(2*math.sin(t));v=round(2*math.cos(t))
            put(x+round(u*.6),z+round(v*.6),h+n-2,2,wood)
            for dx in range(-3,4):
                for dz in range(-3,4):
                    w=dx*dx+dz*dz
                    if w<9:put(x+dx+u,z+dz+v,h+n-1+j,1+int(w<7)+int(w<4),leaf)
    if kit!='Sumo' or ffa:
        for i,(u,v) in enumerate([(-.72,-.56),(.58,-.78),(.79,.48),(-.67,.71),(-.84,.22),(.36,.82),(.81,-.32)]):
            tree(round(u*(r if ffa else r-2)),round(v*(r if ffa else r-2)),i)
    if kit=='Sumo' and not ffa:
        for x in range(-7,8):
            for z in range(-7,8):
                dist=math.hypot(x,z)
                if 6<=dist<=7:put(x,z,64,1,'red_terracotta')
                if dist<=1:put(x,z,64,1,'birch_planks')
        for side in (-1,1):
            for x in range(-6,7):
                if abs(x)==4:put(x,11*side,41,29,'red_terracotta')
                put(x,11*side,69,1,'dark_oak_planks')
                put(x,11*side,71+int(abs(x)>4),1,'red_terracotta')
                if abs(x)==5:put(x,11*side,68,1,'ochre_froglight')
    # Front faces the open court. Vary silhouette and orientation by duel design.
    for side in ([1] if ffa else [] if kit=='Sumo' else [1,-1]):
        cx=0 if ffa else (d%3-1)*(r//3);cz=side*(r-7)
        def b(x,z,y,n,m):put(cx+x,cz+side*z,64+y,n,m)
        height=9+d%4
        if style=='spire':
            for x in range(-4,5):
                for z in range(-3,4):
                    n=height*2-abs(x)*3-abs(z)*3
                    if n>1:b(x,z,-2,n,wall);b(x,z,n-2,2,roof)
        elif style in ('gate','mine','rail'):
            for x in range(-7,8):
                n=height-abs(x)//3
                for z in (-2,2):
                    if abs(x) in (5,6):b(x,z,-2,n+2,wood)
                    b(x,z,n-1,2,wall)
                    if x%4==0:b(x,z,n-2,1,'ochre_froglight')
                for z in range(-3,4):b(x,z,n+1,1,roof)
                if style=='rail' and abs(x)==2:
                    for z in range(-3,6):b(x,z,1,1,'iron_block')
        else:
            for x in range(-5,6):
                for z in range(-5,6):
                    m=max(abs(x),abs(z))
                    if m<=3:b(x,z,-2,5 if style=='shrine' else height-2,wall)
                    if m==3 and min(abs(x),abs(z))==3:b(x,z,1,height+1,wood)
                    if m<=4:b(x,z,height-4,1,wood)
                    if m==4 and abs(x+z)%2==0:b(x,z,height-3,1,wall)
                    if m==3 and min(abs(x),abs(z))==2:b(x,z,height-2,2,'ochre_froglight')
                    if style=='keep':
                        if m<=4:b(x,z,height,1+int(m==4 and (x+z)%2==0),wall)
                    else:b(x,z,height+4-m,2,roof if m<5 else wood)
            if style=='mill':
                for i in range(-5,6):
                    for s in (-1,1):b(i,-6,height-2+s*i,1,'white_wool');b(i,-6,height-1+s*i,1,wood)
            if style=='watch':
                for x in (-3,3):
                    for z in range(-5,6):b(x,z,0,1,'cobblestone')
    if ffa:
        # A narrow skyline of cliffs broken by groves and the entrance to each landmark.
        natural=floor=='grass_block'
        rock='andesite' if natural else 'sandstone' if kit=='Sand' else wall
        cap='moss_block' if natural else roof
        for side in range(4):
            def local(u,v,y,n,m):
                x,z=[(u,v),(-v,u),(-u,-v),(v,-u)][side]
                put(x,z,y,n,m)
            for u in range(1-r,r):
                if side==0 and abs(u)<8:continue
                noise=(math.sin(.16*u+d+side)+.5*math.cos(.42*u+side)+.32*math.cos(.9*u+d))
                peak=int(9+noise*4.6)
                for j in range(1,7):
                    n=peak-(j-1)*2+(u*179+j*17)%3
                    if n<1:continue
                    local(u,r-j,62,n+2,rock if (u//3+j)%4 else wall)
                    local(u,r-j,64+n,1,cap)
                if u%13==4 and abs(u)<r-7 and kit not in ('Boxing','Cart','SpearMace'):
                    y=64+peak
                    local(u,r-1,y,8,wood)
                    for level,wid in [(3,3),(4,2),(6,2),(7,1),(9,1),(10,0)]:
                        for dx in range(-wid,wid+1):
                            for dz in range(wid+1):
                                if abs(dx)+dz<=wid:local(u+dx,r-1-dz,y+level,1,leaf)
        if natural:
            for x in range(6-r,r-5):
                for z in range(6-r,r-5):
                    h=int(a[x+r,z+r,0]);v=(x*643+z*127+x*z*37)%101
                    dist=math.hypot(x,z)
                    if dist<14:continue
                    if abs(x-4*math.sin(z*.18))<1.5+v/90 and z>14 or abs(dist-r*.695-2*math.sin(.21*x))<1+v/80:
                        if v<76:put(x,z,h,1,'coarse_dirt' if v%4 else 'rooted_dirt')
                    elif dist>r*.59 and v<6:put(x,z,h,1,'moss_block')
                    if dist>r*.8 and v in (6,7,8):put(x,z,h+1,1,'azalea_leaves' if v==6 else 'flowering_azalea_leaves')
        if kit=='NethPot':
            for t in (1,-1):
                # Timber braces, brass lamps, vertical pennants, beam ends and copper ridge cap.
                for i in range(-3,4):
                    b(i,-4,5,1,'dark_oak_planks')
                    b(i,-4,10,1,'dark_oak_planks')
                b(2*t,-4,1,5,'spruce_log')
                b(3*t,-4,6,5,'spruce_log')
                b(2*t,-4,6,1,'ochre_froglight')
                b(3*t,-5,7,3,'red_terracotta')
                b(3*t,-5,10,1,'gold_block')
            b(0,0,14,5,'spruce_log')
            for i in range(1,6):b(i,0,16-int(i>3),3,'red_terracotta' if i!=2 else 'gold_block')
            for x,z in [(-31,14),(29,28),(40,-18),(-34,-26)]:
                for i in range(-2,3):
                    h=int(a[x+i+r,z+r,0])
                    put(x+i,z,h+1,1+(i%3==0),'mossy_cobblestone')
                    put(x+i,z+1,h+1,1,'azalea_leaves')
    names=list(dict.fromkeys(m for *_,m in runs))
    with gzip.GzipFile(str(out/(path.stem+'.gz')),'wb',mtime=0) as stream:
        stream.write((' '.join(names)+'\n').encode())
        stream.write(b''.join(struct.pack('bbBBB',x,z,y,n,names.index(m)) for x,z,y,n,m in runs))
def apply_scene(p,arr,mats,offset):
    with gzip.open(out/(p.stem+'.gz')) as stream:
        names=stream.readline().decode().split()
        for name in names:
            if name not in mats:mats.append(name)
        ids=[mats.index(m) for m in names]
        for x,z,y,n,m in struct.iter_unpack('bbBBB',stream.read()):arr[y:y+n,z+offset,x+offset]=ids[m]
if __name__=='__main__':
    out.mkdir(exist_ok=True)
    for p in Path('server/plugins/DarkCore/templates').glob('*.bin'):generate(p)
