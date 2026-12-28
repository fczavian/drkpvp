"""Offline DarkCore migration for a verified identity change. Never merge profiles."""
from pathlib import Path
import argparse,os,socket,sqlite3,uuid,datetime,json
def migrate(path,old,new,confirm):
    old,new=str(uuid.UUID(old)),str(uuid.UUID(new))
    if old==new:raise ValueError('Identical identities')
    with sqlite3.connect(f'file:{path}?mode=rw',uri=True) as db:
        db.execute('begin immediate')
        data=dict(db.execute('select k,v from records'))
        if not data.get(old+'/name'):raise ValueError('Source not found')
        if any(new in k or (new in v and not k.startswith(('audit/','war/'))) for k,v in data.items()):
            raise ValueError('Destination has existing data. No merge permitted')
        changes={}
        for k,v in data.items():
            if k.startswith(('audit/','war/')):continue
            dest=k.replace(old,new)
            value=v.replace(old,new) if k.startswith(('leader/','code/')) else v
            if (k,v)!=(dest,value):changes[k]=(dest,value)
        phrase=old+'->'+new
        print(len(changes),'DarkCore rows affected for',data[old+'/name'])
        if confirm!=phrase:
            print('Preview only. After checking ownership and backup, supply --confirm',repr(phrase))
            return False
        backup=path.with_suffix('.'+uuid.uuid4().hex+'.backup')
        with sqlite3.connect(backup) as copy,sqlite3.connect(path) as read:read.backup(copy)
        db.executemany('delete from records where k=?',[(k,) for k in changes])
        db.executemany('insert into records values(?,?)',changes.values())
        db.execute('insert into records values(?,?)',('audit/'+str(int(datetime.datetime.now().timestamp()*1000))+'/'+str(uuid.uuid4()),old+' transfer '+new))
        if db.execute('pragma integrity_check').fetchone()[0]!='ok':raise RuntimeError('Invalid database')
        print('Backup',backup)
        return True
if __name__=='__main__':
    os.umask(0o077)
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('old');parser.add_argument('new');parser.add_argument('--confirm')
    args=parser.parse_args()
    for port in (25565,25567):
        with socket.socket() as s:
            if s.connect_ex(('127.0.0.1',port))==0:raise SystemExit('Stop both services')
    migrate(Path(__file__).resolve().parent/'server/plugins/DarkCore/dark.db',args.old,args.new,args.confirm)
