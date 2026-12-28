"""Exercise preflight failure paths exclusively in a temporary directory."""
import shutil, tempfile, subprocess, re
from pathlib import Path
from release_check import check
from check_worlds import validate
def reject(case,fn):
    try:fn()
    except (ValueError,OSError):print('PASS rejected',case);return
    raise RuntimeError('Failure was missed '+case)
with tempfile.TemporaryDirectory() as temp:
    root=Path(temp)
    for f in ('server/server.properties','server/config/paper-global.yml','proxy/velocity.toml','proxy/plugins/veloauth/config.yml','runtime.sha256','configure.py'):
        (root/f).parent.mkdir(exist_ok=True,parents=True)
        shutil.copy(f,root/f)
    for line in Path('runtime.sha256').read_text().splitlines():
        name=line.split('  ',1)[1];p=root/name;p.parent.mkdir(exist_ok=True,parents=True);p.symlink_to(Path(name).resolve())
    subprocess.run(['python3','configure.py'],cwd=root,check=True)
    check(root)
    for case,path,x,y in [
        ('exposed backend','server/server.properties','127.0.0.1','0.0.0.0'),
        ('disabled whitelist','server/server.properties','white-list=true','white-list=false'),
        ('different forwarding secret','proxy/forwarding.secret',(root/'proxy/forwarding.secret').read_text().strip(),'0'*64),
        ('weakened name protection','proxy/plugins/veloauth/config.yml','allow-cracked-on-premium-nicks: false','allow-cracked-on-premium-nicks: true'),
        ('disabled forwarding','proxy/velocity.toml','MODERN','NONE')]:
        f=root/path;s=f.read_text();f.write_text(s.replace(x,y));reject(case,lambda:check(root));f.write_text(s)
    (root/'proxy/plugins/veloauth-1.6.5.jar').unlink()
    reject('missing auth plugin',lambda:check(root))
    master=root/'UHC-0-false';shutil.copytree('server/worlds/UHC-0-false',master)
    tpl=Path('server/plugins/DarkCore/templates/UHC-0-false.bin')
    validate(master,tpl)
    (master/'region/r.0.0.mca').write_bytes(bytes(8192))
    reject('interrupted arena copy',lambda:validate(master,tpl))
    (master/'level.dat').write_bytes(b'broken')
    reject('corrupt level.dat',lambda:validate(master,tpl))
