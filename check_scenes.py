"""Verify all generated layouts, both copies of each map and packed release data."""
from pathlib import Path
import gzip,struct,zipfile,math
scenes=Path('src/main/resources/scenes')
templates=Path('server/plugins/DarkCore/templates')
with zipfile.ZipFile('server/plugins/DarkCore.jar') as jar:
    paths=list(scenes.glob('*.gz'))
    assert len(paths)==188
    for p in paths:
        data=(templates/(p.stem+'.bin')).read_bytes()
        assert data==jar.read('scenes/'+p.stem+'.bin')
        assert p.read_bytes()==jar.read('scenes/'+p.name)
        r=math.isqrt(len(data)//2)//2
        kit,d,ffa=p.stem.split('-')
        radius=3 if ffa=='true' else 4 if kit=='Sumo' else 25
        with gzip.open(p) as stream:
            names=stream.readline().decode().split()
            top={}
            for x,z,y,n,i in struct.iter_unpack('bbBBB',stream.read()):
                assert abs(x)<r and abs(z)<r and 0<n and y+n<128 and i<len(names)
                if math.hypot(x,z)<=radius:
                    top[x,z]=max(top.get((x,z),0),y+n-1)
            for (x,z),height in top.items():
                assert data[((x+r)*(2*r+1)+z+r)*2]==height,(p,x,z,height)
        if kit=='NethPot' and ffa=='true':
            assert r==56 and 'oak_leaves' in names and 'grass_block' in names
    files=[n for n in jar.namelist() if n.startswith('arenas/') and not n.endswith('/')]
    assert len(files)==553,len(files)
    for name in files:
        assert jar.read(name)==(Path('server')/name[7:]).read_bytes(),name
    print('PASS',len(paths),'scene resources and spawn clearances,',len(files),'embedded arena files')
