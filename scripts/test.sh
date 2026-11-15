#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/math-tests
java -jar .tools/ecj.jar -8 -proc:none -bootclasspath .tools/android-36/android.jar -d build/math-tests app/src/app/peqdblive/EqMath.java tests/EqMathOracle.java
node tests/compare-original.mjs
node tests/bridge.mjs
node tests/circle-integration.mjs
python3 scripts/prepare-adapter.py
node --check build/adapted.mjs
if [[ ! -f .tools/json-test.jar ]]; then
  python3 - <<'PY'
from pathlib import Path
import urllib.request,hashlib
with urllib.request.urlopen('https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar',timeout=30) as r:data=r.read()
assert hashlib.sha256(data).hexdigest()=='3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796'
Path('.tools/json-test.jar').write_bytes(data)
PY
fi
mkdir -p build/unit-classes
java -jar .tools/ecj.jar -8 -proc:none -nowarn -bootclasspath .tools/android-36/android.jar:.tools/android-16/core-lambda-stubs.jar -d build/unit-classes $(find app/src -name '*.java') tests/ExportOracle.java
java -cp .tools/json-test.jar:build/unit-classes:.tools/android-36/android.jar app.peqdblive.ExportOracle
