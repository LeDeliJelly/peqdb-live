"""Fetch the exact inspected website bundle for local adapter tests; never package it in the APK."""
from pathlib import Path
import hashlib,json,urllib.request
root=Path(__file__).resolve().parents[1]
config=json.loads((root/'app/assets/adapter.json').read_text())
path=root/'research/peqdb-index.js'
if not path.exists() or hashlib.sha256(path.read_bytes()).hexdigest()!=config['sha256']:
    with urllib.request.urlopen(config['upstream'],timeout=30) as response:data=response.read()
    assert hashlib.sha256(data).hexdigest()==config['sha256'],'Upstream changed: review the adapter before updating'
    path.parent.mkdir(exist_ok=True);path.write_bytes(data)
print('Verified inspected PEQDB bundle')
