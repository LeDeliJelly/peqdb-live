#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/probe-classes build/probe-dex
java -jar .tools/ecj.jar -8 -proc:none -bootclasspath .tools/android-36/android.jar:.tools/android-16/core-lambda-stubs.jar -d build/probe-classes app/src/app/peqdblive/AudioProbe.java app/src/app/peqdblive/Probe.java
python3 - <<'PY'
import zipfile,pathlib
root=pathlib.Path('build/probe-classes')
with zipfile.ZipFile('build/probe.jar','w') as z:
 for f in root.rglob('*.class'):z.write(f,f.relative_to(root))
PY
.tools/android-16/d8 --lib .tools/android-36/android.jar --min-api 28 --output build/probe-dex build/probe.jar
python3 - <<'PY'
import zipfile
with zipfile.ZipFile('build/probe-dex.jar','w') as z:z.write('build/probe-dex/classes.dex','classes.dex')
PY
adb -s "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the phone}" push build/probe-dex.jar /data/local/tmp/peqdb-probe.jar
