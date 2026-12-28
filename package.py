import hashlib,pathlib,zipfile,re,os
from pathlib import Path
os.chdir(Path(__file__).resolve().parent)
files={}
for pattern in ('*.md','*.py','*.gradle','gradlew*','gradle/wrapper/*','src/main/**/*','src/check/**/*','world-base.dat','runtime.sha256','server/worlds.sha256','server/worlds/*/level.dat','server/worlds/*/region/*.mca','permissions.txt','run-test.sh','reports/*','downloads.json','server/paper*.jar','server/server.properties','server/bukkit.yml','server/start.sh','server/eula.txt','server/config/*.yml','server/plugins/*.jar','server/plugins/DarkCore/*.yml','server/plugins/DarkCore/templates/*.bin','server/plugins/CombatCore/config.yml','server/plugins/GrimAC/*.yml','server/plugins/LuckPerms/*.mv.db','server/plugins/LuckPerms/dark-groups-installed','server/plugins/LuckPerms/config.yml','server/plugins/LuckPerms/libs/*.jar','server/plugins/TAB/*.yml','proxy/velocity.jar','proxy/velocity.toml','proxy/start.sh','proxy/plugins/*.jar','proxy/plugins/veloauth/config.yml','proxy/plugins/veloauth/runtime/*.jar'):
    for f in Path('.').glob(pattern):
        if f.is_file() and f.name not in ('playerdata.yml','skincache.yml'):files[str(f)]=f
with zipfile.ZipFile('../DarkPvP-0.3.0.zip','w') as z:
    hashes=[]
    for name,p in sorted(files.items()):
        data=p.read_bytes()
        if name=='server/config/paper-global.yml':
            data=re.sub(rb'(?m)^    secret: .*$',b"    secret: ''",data)
            assert Path('proxy/forwarding.secret').read_bytes().strip() not in data
        info=zipfile.ZipInfo.from_file(p,name)
        z.writestr(info,data,compress_type=zipfile.ZIP_STORED if name.endswith('.jar') else zipfile.ZIP_DEFLATED)
        hashes.append(hashlib.sha256(data).hexdigest()+'  '+name)
    z.writestr('SHA256SUMS','\n'.join(hashes)+'\n')
with zipfile.ZipFile('../DarkPvP-0.3.0.zip') as z:assert z.testzip() is None
print('Verified archive',len(files),'files')
