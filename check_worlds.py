from layout import layout
"""Validate every offline master without importing a Minecraft runtime."""
import gzip,hashlib,math,struct,zlib,sys
from pathlib import Path
root=Path(__file__).resolve().parent/'server'
def require(condition,label):
    if not condition:raise ValueError(str(label))
def validate(master,template,dx=0,dz=0):
    level=gzip.decompress((master/'level.dat').read_bytes())
    require(b'DataVersion' in level and master.name.encode() in level and b'minecraft:overworld' in level,master)
    size=math.isqrt(template.stat().st_size//2)
    require(size*size*2==template.stat().st_size,template)
    r=size//2
    required={(x+dx,z+dz) for x in range(-r//16,r//16+1) for z in range(-r//16,r//16+1)}
    count=0
    for a,b in {(x//32,z//32) for x,z in required}:
        file=master/'region'/f'r.{a}.{b}.mca'
        rx,rz=map(int,file.name.split('.')[1:3])
        data=file.read_bytes();require(len(data)%4096==0,file)
        for i,loc in enumerate(struct.unpack('>1024I',data[:4096])):
            if not loc:continue
            x=rx*32+i%32;z=rz*32+i//32
            require((x,z) in required,file)
            required.remove((x,z));offset=(loc>>8)*4096
            length,kind=struct.unpack_from('>IB',data,offset)
            require(kind==2 and 0<length<=(loc&255)*4096-4,file)
            payload=zlib.decompress(data[offset+5:offset+4+length])
            for label,n in ((b'xPos',x),(b'zPos',z),(b'DataVersion',4671)):
                require(label+struct.pack('>i',n) in payload,file)
            require(b'minecraft:full' in payload and b'block_states' in payload,file)
            count+=1
    require(not required,master)
    return count
if __name__=='__main__':
    templates=sorted((root/'plugins/DarkCore/templates').glob('*.bin'))
    require(len(templates)==190,'Expected 190 snapshots')
    require(set(d.name for d in root.iterdir() if (d/'level.dat').exists() and (d.name=='Lobby' or (d/'darkcore.arena').exists()))=={m for m,*_ in layout(templates)},'Unexpected worlds')
    count=sum(validate(root/mode,t,x,z) for mode,t,x,z in layout(templates))
    paths=sorted(f for d in ('Duels', 'Party', 'ClanWars', 'Editor', 'FFA', 'PrivateFFA', 'Lobby', 'plugins/DarkCore/templates') for f in (root/d).rglob('*') if f.is_file())
    manifest=''.join(hashlib.sha256(f.read_bytes()).hexdigest()+'  '+str(f.relative_to(root))+'\n' for f in paths)
    dst=root/'worlds.sha256'
    if '--index' in sys.argv:dst.write_text(manifest)
    require(dst.read_text()==manifest,'Checksum mismatch')
    print('World validation passed',7,'mode worlds',count,'Anvil chunks',len(paths),'hashes')
