def layout(templates):
    groups={k:[] for k in ('Lobby','Editor','Duels','Party','ClanWars','FFA','PrivateFFA')}
    for t in sorted(templates):
        kit,design,flag=t.stem.split('-')
        modes=[kit] if kit in ('Lobby','Editor') else ('FFA','PrivateFFA') if flag=='true' else ('Duels','Party','ClanWars')
        for mode in modes:
            groups[mode].append(t)
    for mode,items in groups.items():
        for n,t in enumerate(items):
            yield mode,t,(0 if mode=='Lobby' else 16+64*(n%128)),(0 if mode=='Lobby' else 16+64*(n//128))
