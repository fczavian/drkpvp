"""Exercise the actual supervisor in a temporary volume with a fake tunnel."""
import os, pathlib, subprocess, tempfile, time, urllib.request, urllib.error, secrets
root = pathlib.Path(__file__).resolve().parents[2] / 'DarkMC'
with tempfile.TemporaryDirectory() as tmp:
    d = pathlib.Path(tmp)
    script = (root/'start.sh').read_text().replace('/home/container',tmp).replace('/opt/darkmc',str(root))
    (d/'start.sh').write_text(script)
    stub = d/'cloudflared'
    stub.write_text("""#!/bin/bash
test -n "$TUNNEL_TOKEN" || exit 1
echo $$ > tunnel.pid
exec sleep 30
""")
    stub.chmod(0o700)
    env = dict(PATH=tmp+':'+os.environ['PATH'], MC_HOST='localhost', MC_PORT='25565', SERVER_PORT='18992')
    def start():
        return subprocess.Popen(['bash', 'start.sh'],cwd=d,env=env,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
    assert start().wait(timeout=5)==1
    env['TUNNEL_TOKEN']=secrets.token_hex(32)
    for stop in ('stop','crash'):
        p=start()
        try:
            for _ in range(100):
                assert p.poll() is None
                try:
                    urllib.request.urlopen('http://127.0.0.1:18992/mcp',timeout=1)
                except urllib.error.HTTPError as e:
                    assert e.code==401
                    break
                except urllib.error.URLError:
                    time.sleep(.1)
            else:
                raise RuntimeError('API did not start')
            if stop=='crash':
                os.kill(int((d/'tunnel.pid').read_text()),15)
            output=p.communicate(b'stop\n' if stop=='stop' else b'',timeout=8)[0]
            assert env['TUNNEL_TOKEN'].encode() not in output
            assert p.returncode == (stop=='crash'),output
        finally:
            if p.poll() is None:
                p.terminate()
                p.wait(timeout=5)
        time.sleep(1)
print('PASS missing token, HTTP 401, console stop and tunnel failure')
