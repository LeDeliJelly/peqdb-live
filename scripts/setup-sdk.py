"""Download official SDK archives in verified byte ranges; no system installation."""
import concurrent.futures as cf
import hashlib
import os
from pathlib import Path
import time
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1] / '.tools'
ITEMS = [
    ('platform-36_r02.zip', 65878410, '2c1a80dd4d9f7d0e6dd336ec603d9b5c55a6f576'),
    ('build-tools_r36_linux.zip', 63737259, 'b0b6376977657e8ad9b969bacf4093601da2c6fb'),
]

def part(item, start, end):
    name, size, sha = item
    path = ROOT / (name + f'.{start}.part')
    if path.exists() and path.stat().st_size == end-start+1:
        return path
    for attempt in range(4):
        try:
            req = urllib.request.Request('https://dl.google.com/android/repository/' + name,
                headers={'Range': f'bytes={start}-{end}'})
            with urllib.request.urlopen(req, timeout=40) as r:
                if r.status != 206:
                    raise RuntimeError(f'Range ignored: {r.status}')
                path.write_bytes(r.read())
            if path.stat().st_size != end-start+1:
                raise RuntimeError('Truncated byte range')
            print(name, start, 'done', flush=True)
            return path
        except Exception as e:
            if attempt == 3: raise
            print(name, start, 'retry', str(e), flush=True)
            time.sleep(1)

ROOT.mkdir(exist_ok=True)
with cf.ThreadPoolExecutor(max_workers=24) as pool:
    pending = {}
    for item in ITEMS:
        name, size, sha = item
        if (ROOT/name).exists() and hashlib.sha1((ROOT/name).read_bytes()).hexdigest()==sha:
            continue
        step = 1024*1024
        pending[name] = [pool.submit(part,item,s,min(size-1,s+step-1)) for s in range(0,size,step)]
    for name, size, sha in ITEMS:
        path = ROOT / name
        if name in pending:
            with path.open('wb') as out:
                for f in pending[name]:
                    out.write(f.result().read_bytes())
        assert hashlib.sha1(path.read_bytes()).hexdigest() == sha, 'SDK checksum mismatch'
        with zipfile.ZipFile(path) as z: z.extractall(ROOT)
        print('VERIFIED AND EXTRACTED',name,flush=True)
        for part_path in ROOT.glob(name + '.*.part'): part_path.unlink()

# Eclipse JDT compiler: keeps this build usable with a Java runtime alone.
ecj_path=ROOT / 'ecj.jar'
ecj_sha='47bda183cd94a8bdb704f5b35690224f75b7d2fb563c8b8f9bbcfab987c3029b'
if not ecj_path.exists() or hashlib.sha256(ecj_path.read_bytes()).hexdigest()!=ecj_sha:
    with urllib.request.urlopen('https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.41.0/ecj-3.41.0.jar',timeout=60) as response:
        data=response.read()
    assert hashlib.sha256(data).hexdigest()==ecj_sha,'Compiler checksum mismatch'
    ecj_path.write_bytes(data)
print('Toolchain ready',flush=True)
