"""Run offline on the private server. Hand the printed setup key only to the verified owner of the UUID."""
import base64,os,uuid,sys,secrets
from pathlib import Path
os.umask(0o077)
user=str(uuid.UUID(sys.argv[1]))
directory=Path(__file__).resolve().parent/'server/plugins/DarkCore/staff-keys'
directory.mkdir(exist_ok=True,parents=True)
key=secrets.token_bytes(20)
with (directory/user).open('xb') as out:out.write(key)
print('Dark PvP staff',user,'TOTP SHA1 • 6 digits • 30s')
print(base64.b32encode(key).decode())
