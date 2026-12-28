from pathlib import Path
import hashlib
paths=[Path('proxy/velocity.jar'),*Path('proxy/plugins').glob('*.jar'),*Path('server/plugins').glob('*.jar'),*Path('server').glob('server*.jar')]
Path('runtime.sha256').write_text(''.join(hashlib.sha256(f.read_bytes()).hexdigest()+'  '+str(f)+'\n' for f in sorted(paths)))
