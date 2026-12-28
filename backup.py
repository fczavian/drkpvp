"""Offline private backup. Stop both processes first."""
import os,time,tarfile,pathlib,socket,sqlite3
from pathlib import Path
os.chdir(Path(__file__).resolve().parent)
os.umask(0o077)
for port in (25565,25567):
    with socket.socket() as s:
        if s.connect_ex(('127.0.0.1',port))==0:raise SystemExit('Stop proxy and Paper before backup')
for db in Path('server/plugins').glob('*/*.db'):
    if db.read_bytes()[:16]==b'SQLite format 3\0':
        with sqlite3.connect(f'file:{db}?mode=ro',uri=True) as c:
            assert c.execute('pragma integrity_check').fetchone()[0]=='ok', db
Path('backups').mkdir(exist_ok=True)
out=Path('backups')/time.strftime('dark-%Y%m%d-%H%M%S.tar.gz')
with tarfile.open(out,'x:gz') as t:
    for name in ('server','proxy','permissions.txt','src','build.gradle','configure.py'):
        for f in ([Path(name)] if Path(name).is_file() else Path(name).rglob('*')):
            if not f.is_file() or f.is_symlink():continue
            if set(f.parts)&{'cache','logs','.paper-remapped','libraries','versions','libs','runtime'}:continue
            t.add(f,recursive=False)
with tarfile.open(out) as t:
    assert {'server/plugins/DarkCore/dark.db','proxy/forwarding.secret','server/config/paper-global.yml'}<=set(t.getnames())
    for member in t:
        with t.extractfile(member) as stream:
            while stream.read(1024*1024):pass
print('Private archive verified',out)
