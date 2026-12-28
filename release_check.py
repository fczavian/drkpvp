"""Local, read-only preflight for the private distribution. Run after configure.py."""
from pathlib import Path
import json,hashlib,re,tomllib,sys
def need(test,label):
    if not test:raise ValueError(label)
def check(root):
    config=tomllib.loads((root/'proxy/velocity.toml').read_text())
    need(config['bind']=='127.0.0.1:25565' and config['servers']['lobby']=='127.0.0.1:25567','Unsafe listener or target')
    need(config['player-info-forwarding-mode']=='MODERN','Modern forwarding required')
    auth=(root/'proxy/plugins/veloauth/config.yml').read_text().split('premium:\n',1)[1].split('\nfloodgate:',1)[0]
    for key,value in [('check-enabled','true'),('allow-cracked-on-premium-nicks','false'),('bypass-auth-server','false')]:
        need(re.search(r'(?m)^  '+key+': '+value+r'$',auth),key)
    props=(root/'server/server.properties').read_text().splitlines()
    for value in ['server-ip=127.0.0.1','server-port=25567','white-list=true','enforce-whitelist=true','enable-rcon=false','online-mode=false']:
        need(value in props,value)
    secret=(root/'proxy/forwarding.secret').read_text().strip()
    need(re.fullmatch('[0-9a-f]{64}',secret),'Missing or invalid secret')
    paper=(root/'server/config/paper-global.yml').read_text()
    need(re.search(r"(?m)^  velocity:\n    enabled: true\n    online-mode: false\n    secret: ['\"]?"+secret+r"['\"]?$",paper),'Forwarding settings mismatch')
    for line in (root/'runtime.sha256').read_text().splitlines():
        expected,name=line.split('  ',1)
        need(hashlib.sha256((root/name).read_bytes()).hexdigest()==expected,'Runtime file changed '+name)
if __name__=='__main__':
    check(Path(__file__).resolve().parent)
    print('PASS loopback, forwarding, whitelist, proxy authentication policy and pinned runtime files')
