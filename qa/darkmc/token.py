import subprocess, secrets
from pathlib import Path
script=(Path(__file__).resolve().parents[2]/'DarkMC/start.sh').read_text()
block=script[script.index('token_error()'):script.index('[[ ${MC_HOST')]
secret=secrets.token_hex(12)
for v,expected in [(None,'not supplied'),(' ','empty'),('x'*4097,'exceeds'),(secret+';$HOME','unexpected characters'),(secret,''),('  "'+secret+'"\r\n',''),('sudo cloudflared service install '+secret,''),('docker run cloudflare/cloudflared tunnel run --token '+secret,'')]:
    env={} if v is None else {'TUNNEL_TOKEN':v}
    r=subprocess.run(['bash','-eu','-c',block+'[[ $TUNNEL_TOKEN == '+secret+' ]] && ! printenv TUNNEL_TOKEN'],env=env,capture_output=True,text=True)
    assert secret not in r.stderr+r.stdout
    assert r.returncode==int(bool(expected)) and expected in r.stderr
print('8 synthetic token checks passed')
