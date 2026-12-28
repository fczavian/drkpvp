from layout import layout
"""Export immutable Anvil masters from DarkCore snapshots. Requires nbtlib and numpy."""
from pathlib import Path
from nbtlib import Compound as C, String as S, Int, Long, LongArray, Byte, List, File, IntArray, load
import numpy as np, io,zlib,struct,math,concurrent.futures,sys
base=Path('server')
out=base
mats=('air stone bedrock barrier dirt grass_block deepslate sandstone sand polished_blackstone_bricks blackstone crying_obsidian polished_deepslate sea_lantern purple_stained_glass obsidian red_nether_bricks polished_basalt chiseled_deepslate purpur_block moss_block amethyst_block stone_bricks copper_block quartz_block gilded_blackstone blackstone crimson_hyphae polished_blackstone obsidian ochre_froglight').split()
def section(y,arr):
    values,inv=np.unique(arr.flatten(),return_inverse=True)
    palette=List[C]([C(Name=S('minecraft:'+mats[i])) for i in values])
    state=C(palette=palette)
    if len(values)>1:
        bits=max(4,(len(values)-1).bit_length());step=64//bits
        packed=np.pad(inv.astype('uint64'),(0,-4096%step)).reshape(-1,step)
        state['data']=LongArray(np.bitwise_or.reduce(packed<<(np.arange(step,dtype='uint64')*bits),axis=1).view('int64'))
    return C(Y=Byte(y),block_states=state,biomes=C(palette=List[S]([S('minecraft:plains')])))
def chunk(cx,cz,arr):
    sections=List[C]([section(i,a) for i,a in enumerate(arr.reshape(-1,16,16,16)) if a.any()])
    f=File(dict(DataVersion=Int(4671),xPos=Int(cx),zPos=Int(cz),yPos=Int(-4),Status=S('minecraft:full'),LastUpdate=Long(0),InhabitedTime=Long(0),isLightOn=Byte(0),sections=sections,block_entities=List[C](),block_ticks=List[C](),fluid_ticks=List[C](),structures=C(starts=C(),References=C())))
    stream=io.BytesIO();f.write(stream);body=zlib.compress(stream.getvalue(),2)
    raw=struct.pack('>IB',len(body)+1,2)+body
    return raw+b'\0'*(-len(raw)%4096)
def build(item):
    mode,p,dx,dz=item
    kit,id,flag=p.stem.split('-');id=int(id)
    cols=np.frombuffer(p.read_bytes(),dtype=np.int8).reshape(-1,2)
    size=math.isqrt(len(cols));r=size//2;cols=cols.reshape(size,size,2)
    ceiling=235 if 'Mace' in kit else 128
    low=-math.ceil(r/16);high=r//16;side=16*(high-low+1)
    arr=np.zeros(((ceiling//16+1)*16,side,side),dtype='uint8')
    for x in range(-r,r+1):
        for z in range(-r,r+1):
            h,b=map(int,cols[x+r,z+r]);d=max(abs(x),abs(z));a=arr[:,z-16*low,x-16*low]
            if d==r:a[30:ceiling+1]=3;continue
            a[30]=2;a[ceiling]=3;a[31:h-3]=1
            a[h-3:h]=7 if kit=='Sand' else 4 if kit=='UHC' else 6
            a[h]=8 if kit=='Sand' else 5 if kit=='UHC' else 15+id%10 if b<0 else 9
            if kit in ('Lobby','Editor'):
                a[h]=12 if min(abs(x),abs(z))<=2 else 11 if b<0 else 10
            if b>0:a[h+1:h+b]=9;a[h+b]=13;a[h+b+1]=14
            if kit=='Lobby':
                small=min(abs(x),abs(z))
                if 6<=d<=32 and small==3:a[h]=30 if d%4==0 else 25
                if d in (8,21,32) and small>3:a[h]=21
                if 25<=d<=27:
                    if 4<=small<=5:a[65:78]=28;a[67:76]=11
                    if small<=5:a[78-small//2:81-small//2]=25
                    if small==0:a[77]=30
                if 26<=d<=33 and small>=26:
                    edge=d==33 or small==26
                    if edge:a[65:86]=9;a[70:78]=14 if (x+z)%3==0 else 9
                    a[86:88]=25
                    if edge and (x+z)%2==0:a[88:91]=11;a[91]=30
            elif kit!='Editor' and r-6<=d<r-1:
                u=(min(abs(x),abs(z))+id*2)%12
                peak=5+id%5+int(3*math.sin((u+id)*math.pi/6))
                if d==r-3 and u<3:a[h+1:h+peak+2]=15+id%10;a[h+peak+2]=13
                if d==r-3 and id%3==0:a[h+10:h+12]=15+id%10
                if d==r-5 and u==1:a[h]=30
    if kit=='Lobby':
        # Compact recovery structure for a default Paper void world.
        blocks=bytearray()
        for y,j,i in zip(*np.nonzero(arr[63:])):
            blocks.extend(struct.pack('>bBbB',i+16*low,int(y)+63,j+16*low,arr[y+63,j,i]))
        with open('src/main/resources/lobby-repair.bin','wb') as stream:
            stream.write(bytes([len(mats)]))
            for name in mats:
                stream.write(struct.pack('>H',len(name))+name.upper().encode())
            stream.write(struct.pack('>I',len(blocks)//4)+blocks)
    folder=out/mode;(folder/'region').mkdir(exist_ok=True,parents=True)
    if dx<=16 and dz<=16:
        f=load('world-base.dat');data=f['Data'];data['LevelName']=S(mode)
        data['spawn']['pos']=IntArray([16*dx,int(cols[r,r,0])+1,16*dz]);f.save(folder/'level.dat',gzipped=True)
    files={}
    for i in range(high-low+1):
        for j in range(high-low+1):
            x,z=i+low+dx,j+low+dz
            reg=files.setdefault((x//32,z//32),bytearray(8192))
            raw=chunk(x,z,arr[:,j*16:j*16+16,i*16:i*16+16])
            struct.pack_into('>I',reg,4*(x%32+32*(z%32)),(len(reg)//4096<<8)+len(raw)//4096)
            reg.extend(raw)
    for (x,z),buf in files.items():(folder/'region'/f'r.{x}.{z}.mca').write_bytes(buf)
    return (high-low+1)**2
if __name__=='__main__':
    with concurrent.futures.ProcessPoolExecutor(3) as pool:
        print('Exported chunks',sum(pool.map(build,layout((base/'plugins/DarkCore/templates').glob('*.bin')))))
