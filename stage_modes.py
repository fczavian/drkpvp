"""Refresh the disposable Paper universe while start.sh holds its lock."""
from pathlib import Path
import shutil
live=Path('dark-live')
marker=live/'.darkcore-runtime'
if live.is_symlink():
    raise SystemExit('Refusing linked universe')
if live.exists():
    if not marker.is_file() or marker.is_symlink() or marker.read_text()!='disposable':
        raise SystemExit('Refusing unmanaged universe')
else:
    live.mkdir()
    marker.write_text('disposable')
for mode in ('Lobby','Editor','Duels','Party','ClanWars','FFA','PrivateFFA'):
    dst=live/mode
    if dst.is_symlink():
        raise SystemExit('Refusing linked mode')
    if mode=='Lobby' and dst.exists():
        # Preserve UUID, player data, statistics and advancements across boots.
        for name in ('region','entities','poi'):
            folder=dst/name
            if folder.exists():
                shutil.rmtree(folder)
        shutil.copytree(Path('worlds/Lobby/region'),dst/'region')
    else:
        if dst.exists():
            shutil.rmtree(dst)
        shutil.copytree(Path('worlds')/mode,dst)
