"""Materialize the strictly versioned adapter for syntax and integration tests."""
from pathlib import Path
import hashlib,json
root=Path(__file__).resolve().parents[1]
source=(root/'research/peqdb-index.js').read_text()
config=json.loads((root/'app/assets/adapter.json').read_text())
assert hashlib.sha256(source.encode()).hexdigest()==config['sha256'],'Source version mismatch'
for patch in config['patches']:
    assert source.count(patch['from'])==1,patch['name']
    source=source.replace(patch['from'],patch['to'])
(root/'build').mkdir(exist_ok=True)
(root/'build/adapted.mjs').write_text((root/'app/assets/bridge.js').read_text()+'\n'+source)
print('Prepared',len(config['patches']),'verified adapter patches')
