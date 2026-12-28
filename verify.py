from pathlib import Path
import hashlib,json,sqlite3,tempfile,uuid,zipfile
from transfer import migrate
with tempfile.TemporaryDirectory() as d:
    path=Path(d)/'fixture.db';a,b,c=[str(uuid.uuid4()) for i in range(3)]
    with sqlite3.connect(path) as db:
        db.execute('create table records(k text primary key,v text)')
        db.executemany('insert into records values(?,?)',[(a+'/name','Pilot'),(a+'/ban','9900000000000'),('leader/test',a),('code/000001',a+':Sword:0'),(c+'/victim/'+a,'1'),(c+'/name','Existing')])
    assert not migrate(path,a,b,None)
    try:migrate(path,a,c,a+'->'+c)
    except ValueError:pass
    else:raise AssertionError('Unsafe merge')
    assert migrate(path,a,b,a+'->'+b)
    with sqlite3.connect(path) as db:
        data=dict(db.execute('select k,v from records'))
        assert data[b+'/ban']=='9900000000000' and data['leader/test']==b and data['code/000001']==b+':Sword:0' and c+'/victim/'+b in data and a+'/name' not in data
    assert len(list(Path(d).glob('*.backup')))==1
print('Migration preview, collision, backup, references and penalties passed')
for name,version,url,digest in json.load(open('downloads.json')):
    f=Path('server/server.jar') if name=='Paper' else Path('server/plugins')/url.split('/')[-1].replace('%20',' ')
    assert hashlib.new('sha256' if len(digest)==64 else 'sha512',f.read_bytes()).hexdigest()==digest,name
assert len(list(Path('server/plugins/DarkCore/templates').glob('*.bin')))==190
for f in list(Path('server/plugins').glob('*.jar'))+[Path('proxy/velocity.jar'),Path('proxy/plugins/veloauth-1.6.5.jar')]:
    with zipfile.ZipFile(f) as z:assert z.testzip() is None
print('Release digests, template count, proxy and plugin archive integrity passed')
