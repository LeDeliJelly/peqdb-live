#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK_PLATFORM="${SDK_PLATFORM:-$PWD/.tools/android-36}"
SDK_BUILD="${SDK_BUILD:-$PWD/.tools/android-16}"
rm -rf build/classes build/dex
mkdir -p build/classes build/dex build/apk dist
chmod +x "$SDK_BUILD"/{aapt,aapt2,d8,zipalign,apksigner}
java -jar .tools/ecj.jar -8 -proc:none -bootclasspath "$SDK_PLATFORM/android.jar:$SDK_BUILD/core-lambda-stubs.jar" -d build/classes $(find app/src -name '*.java')
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile
root=Path('build/classes')
with ZipFile('build/classes.jar','w') as z:
    for f in root.rglob('*.class'): z.write(f,f.relative_to(root))
PY
"$SDK_BUILD/d8" --lib "$SDK_PLATFORM/android.jar" --min-api 29 --output build/dex build/classes.jar
"$SDK_BUILD/aapt" package -f -M app/AndroidManifest.xml -I "$SDK_PLATFORM/android.jar" -A app/assets -F build/unsigned.apk
cp build/unsigned.apk build/with-dex.apk
(cd build/dex && zip -q -u ../with-dex.apk classes*.dex)
"$SDK_BUILD/zipalign" -f -p 4 build/with-dex.apk build/aligned.apk
if [[ ! -f .tools/development.keystore ]]; then
  keytool -genkeypair -keystore .tools/development.keystore -storepass android -keypass android -alias peqdb-live -dname 'CN=PEQDB Live Local Development' -keyalg RSA -keysize 2048 -validity 10000 -noprompt
fi
"$SDK_BUILD/apksigner" sign --ks .tools/development.keystore --ks-pass pass:android --out dist/peqdb-live.apk build/aligned.apk
"$SDK_BUILD/apksigner" verify --verbose dist/peqdb-live.apk
echo "Built $PWD/dist/peqdb-live.apk"
