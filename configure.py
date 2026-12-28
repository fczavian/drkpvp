from pathlib import Path
import secrets,re,os
os.umask(0o077)
key=Path("proxy/forwarding.secret")
if not key.exists():key.write_text(secrets.token_hex(32))
secret=key.read_text().strip()
assert re.fullmatch('[0-9a-f]{64}',secret)
p=Path("server/config/paper-global.yml")
s=p.read_text()
s,n=re.subn(r'  velocity:\n    enabled: .*\n    online-mode: .*\n    secret: .*',f"  velocity:\n    enabled: true\n    online-mode: false\n    secret: '{secret}'",s)
assert n==1
p.write_text(s);p.chmod(0o600)
p=Path('server/server.properties')
s=p.read_text()
for name,value in {'online-mode':'false','server-ip':'127.0.0.1','server-port':'25567','white-list':'true','enforce-whitelist':'true','enforce-secure-profile':'false'}.items():
 s,n=re.subn('(?m)^'+name+'=.*',name+'='+value,s);assert n==1
p.write_text(s)
