#!/bin/bash
cd "$(dirname "$0")"
source env.sh
export SIGNING_DIR="${SIGNING_DIR:-$PWD}"
if [ -f .signing-dir ]; then
 export SIGNING_DIR="$(cat .signing-dir)"
 test -r "$SIGNING_DIR/signing.p12" && test -r "$SIGNING_DIR/signing.pass" || { echo "无法找到原签名文件，已停止构建以避免误换签名" >&2; exit 1; }
fi
if ! test -e "$SIGNING_DIR/signing.p12"; then
 umask 077
 openssl rand -hex 24 > "$SIGNING_DIR/signing.pass"
 export KEY_PASS=$(cat "$SIGNING_DIR/signing.pass")
 keytool -genkeypair -storetype PKCS12 -keystore "$SIGNING_DIR/signing.p12" -storepass:env KEY_PASS -alias usview -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=US View local'
fi
export KEY_PASS=$(cat "$SIGNING_DIR/signing.pass")
rm -rf out/classes
mkdir -p out/classes
mkdir -p local/assets; cp local/key local/assets/key
$B/aapt2 compile --dir res -o out/res.zip
$B/aapt2 link -A local/assets -o out/main.apk -I $B/android.jar --manifest AndroidManifest.xml out/res.zip
javac -encoding UTF-8 -Xlint:none -source 8 -target 8 -cp "$B/*" -d out/classes src/*.java
jar cf out/app.jar -C out/classes .
java -cp $B/r8.jar com.android.tools.r8.D8 --release --lib $B/android.jar --min-api 28 --output out/app out/app.jar
(cd out/app; zip -q -0 ../main.apk classes*.dex)
java -cp $B/sig.jar Sign.java
shasum -a 256 USView.apk
