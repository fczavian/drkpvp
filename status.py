"""Minecraft server-list status, no login."""
import json,socket,sys
def vi(n):
    return bytes([n]) if n<128 else bytes([(n&127)|128])+vi(n>>7)
def number(f):
    n=0
    for i in range(5):
        b=f.read(1)[0]
        n|=(b&127)<<(7*i)
        if b<128:return n
    raise ValueError('Bad VarInt')
def ping(port):
    with socket.create_connection(('127.0.0.1',port),timeout=8) as sock:
        handshake=b'\x00'+vi(774)+b'\x09localhost'+port.to_bytes(2,'big')+b'\x01'
        sock.sendall(vi(len(handshake))+handshake+b'\x01\x00')
        f=sock.makefile('rb')
        number(f)
        assert number(f)==0
        result=json.loads(f.read(number(f)))
        print(port,result['version'],result['players']['online'])
for port in sys.argv[1:]:ping(int(port))
