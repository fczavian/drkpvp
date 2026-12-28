import hashlib,json,pathlib,subprocess,concurrent.futures,zipfile
root=pathlib.Path(__file__).parent
def fetch(row):
    name,version,url,digest=row
    target=root/'cache'/url.split('/')[-1].replace('%20',' ')
    target.parent.mkdir(exist_ok=True)
    data=subprocess.run(['curl','-fsSL','--max-time','60',url],capture_output=True).stdout
    if hashlib.new('sha256' if len(digest)==64 else 'sha512',data).hexdigest()!=digest:
        print(name,'unverified',len(data))
        return False
    target.write_bytes(data)
    with zipfile.ZipFile(target) as jar:
        assert jar.testzip() is None
    print(name,version,'verified')
    return True
with concurrent.futures.ThreadPoolExecutor(5) as pool:
    raise SystemExit(int(not all(list(pool.map(fetch,json.loads((root/'downloads.json').read_text()))))))
