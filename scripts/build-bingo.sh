#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Indique android.jar do SDK 35}"
: "${ANDROID_BUILD_TOOLS:?Indique a pasta do Android Build Tools}"
: "${ECJ_JAR:?Indique ecj.jar}"
S="$ANDROID_BUILD_TOOLS"
D=build/bingo
rm -rf "$D"
mkdir -p "$D"/{gen,classes,dex} dist
cp "$ANDROID_JAR" "$D/android-compile.jar"
zip -qd "$D/android-compile.jar" 'java/*' 'javax/*' 'jdk/*' 'org/xml/sax/*' 'org/w3c/dom/*' 'org/ietf/jgss/*' || true
"$S/aapt2" compile --dir app/res -o "$D/res.zip"
"$S/aapt2" link -I "$ANDROID_JAR" --manifest app/AndroidManifest.xml --java "$D/gen" -o "$D/unsigned.apk" "$D/res.zip"
mapfile -t sources < <(find app/src "$D/gen" -name '*.java')
java -jar "$ECJ_JAR" -17 -proc:none -classpath "$D/android-compile.jar" -d "$D/classes" "${sources[@]}"
mapfile -t classes < <(find "$D/classes" -name '*.class')
"$S/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$D/dex" "${classes[@]}"
(cd "$D/dex" && zip -q ../unsigned.apk classes*.dex)
"$S/zipalign" -f 4 "$D/unsigned.apk" "$D/aligned.apk"
key=build/bingo-test.keystore
if [[ ! -f "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storepass android -alias bingo-test -dname 'CN=Bingo Chamada Development' -keyalg RSA -keysize 2048 -validity 3650 >/dev/null
fi
"$S/apksigner" sign --ks "$key" --ks-pass pass:android --ks-key-alias bingo-test --out dist/Bingo_Chamada_0.1.2_teste.apk "$D/aligned.apk"
"$S/apksigner" verify --verbose dist/Bingo_Chamada_0.1.2_teste.apk
"$S/aapt2" dump badging dist/Bingo_Chamada_0.1.2_teste.apk | grep -E 'package:|sdkVersion|targetSdkVersion'
sha256sum dist/Bingo_Chamada_0.1.2_teste.apk
