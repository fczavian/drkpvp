import os, sys, json, pathlib
from minecraft_launcher_lib import fabric, command
root=pathlib.Path(os.environ['MC_GAME_DIR'])
version='fabric-loader-0.18.4-1.21.11'
stamp=root/('.installed-'+version)
if sys.argv[1]=='install':
    if not stamp.exists() or not (root/'versions'/version/(version+'.json')).exists():
        print('Installing Minecraft Java 1.21.11 and Fabric Loader 0.18.4', flush=True)
        fabric.install_fabric('1.21.11',root,'0.18.4',java='java')
        stamp.touch()
    sys.exit()
os.chdir(root)
target=(root/'practice-mcp/server.txt').read_text().strip()
options=json.load(sys.stdin)
options.update(executablePath='java',jvmArguments=['-Xmx3072M','-XX:ActiveProcessorCount=4'],
               quickPlayMultiplayer=target,customResolution=True,resolutionWidth='1280',resolutionHeight='720')
args=command.get_minecraft_command(version,str(root),options)
for flag in ('--clientId', '--xuid'):
    if flag in args:
        i=args.index(flag)
        if args[i+1].startswith('${'):
            del args[i:i+2]
if '--quickPlayMultiplayer' not in args:
    args.extend(['--quickPlayMultiplayer',target])
# Keep the session token off the process command line.
fd=os.memfd_create('darkmc-java')
os.set_inheritable(fd,True)
with os.fdopen(fd,'w',closefd=False) as f:
    for a in args[1:]:
        f.write(json.dumps(a,ensure_ascii=False)+'\n')
os.lseek(fd,0,0)
os.execvp('java',['java','@/proc/self/fd/'+str(fd)])
