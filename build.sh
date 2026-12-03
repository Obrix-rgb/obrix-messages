#!/bin/sh
# YANKI derleme hattı: javac -> d8 -> binary AXML manifest -> zip -> apksigner
# Gradle yok, aapt2 yok, indirilecek bir şey yok (Android SDK'daki d8/apksigner jar'ları kullanılır).
# Gerekli: JDK 17+, python3, android.jar (platform), d8.jar + apksigner.jar (build-tools)
set -e
cd "$(dirname "$0")"

VER=$(cat VERSION | tr -d ' \n')
PKG=dev.obrix.messages

# --- JDK ---
if [ -z "$JAVA_HOME" ] && [ -x /opt/jdk/bin/javac ]; then
  JAVA_HOME=/opt/jdk; export JAVA_HOME
fi
if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  PATH=$JAVA_HOME/bin:$PATH; export PATH
fi
command -v javac >/dev/null || { echo "HATA: JDK bulunamadı"; exit 1; }
command -v python3 >/dev/null || { echo "HATA: python3 bulunamadı"; exit 1; }

# --- Android SDK parçalarını bul ---
ANDROID_JAR=${ANDROID_JAR:-}
if [ -z "$ANDROID_JAR" ]; then
  for base in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" /opt/android "$HOME/Android/Sdk"; do
    [ -n "$base" ] || continue
    c=$(ls -d "$base"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)
    [ -n "$c" ] && { ANDROID_JAR=$c; break; }
  done
fi
[ -n "$ANDROID_JAR" ] || { echo "HATA: android.jar bulunamadı (ANDROID_HOME?)"; exit 1; }

find_jar() { # find_jar <dosya adı> <env-değeri>
  if [ -n "$2" ]; then echo "$2"; return; fi
  for base in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" /opt/android "$HOME/Android/Sdk"; do
    [ -n "$base" ] || continue
    c=$(ls -d "$base"/build-tools/*/lib/"$1" 2>/dev/null | sort -V | tail -1)
    [ -z "$c" ] && c=$(ls -d "$base"/*/lib/"$1" 2>/dev/null | sort -V | tail -1)
    [ -n "$c" ] && { echo "$c"; return; }
  done
}
D8=$(find_jar d8.jar "${D8_JAR:-}")
SIGNER=$(find_jar apksigner.jar "${APKSIGNER_JAR:-}")
[ -n "$D8" ] || { echo "HATA: d8.jar bulunamadı"; exit 1; }
[ -n "$SIGNER" ] || { echo "HATA: apksigner.jar bulunamadı"; exit 1; }

echo "sürüm     : $VER"
echo "android.jar: $ANDROID_JAR"
echo "d8        : $D8"
echo "apksigner : $SIGNER"

rm -rf build dist
mkdir -p build/classes build/dex dist

echo "[1/6] javac"
javac --release 11 -encoding UTF-8 -nowarn -d build/classes -cp "$ANDROID_JAR" $(find src -name '*.java')

echo "[2/6] d8"
java -Xmx512m -cp "$D8" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')

echo "[3/6] binary manifest (AXML) + simge + resources.arsc"
python3 tools/axml.py build/AndroidManifest.xml "$VER" "$PKG"
mkdir -p build/res/drawable
python3 -c "import sys; sys.path.insert(0,'tools'); import icon; print('  simge', icon.png('build/res/drawable/ic_launcher.png', 192), 'bayt')"
python3 -c "import sys; sys.path.insert(0,'tools'); import arsc; d=arsc.build([('drawable','ic_launcher','res/drawable/ic_launcher.png')]); open('build/resources.arsc','wb').write(d); print('  arsc', len(d), 'bayt')"

echo "[4/6] paketle"
python3 - "$VER" <<'PY'
import sys, zipfile, os
ver = sys.argv[1]
out = f"build/ObrixMessages-{ver}-unsigned.apk"
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.write("build/AndroidManifest.xml", "AndroidManifest.xml")
    z.write("build/resources.arsc", "resources.arsc")
    z.write("build/res/drawable/ic_launcher.png", "res/drawable/ic_launcher.png")
    z.write("build/dex/classes.dex", "classes.dex")
print("  ", out, os.path.getsize(out), "bayt")
PY

echo "[5/6] imzala"
KS=keystore.jks
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -alias yanki -keyalg RSA -keysize 2048 \
  -validity 10950 -storepass yanki123 -keypass yanki123 -dname "CN=YANKI, O=YANKI, C=TR"
java -jar "$SIGNER" sign --ks "$KS" --ks-pass pass:yanki123 --key-pass pass:yanki123 \
  --out "dist/ObrixMessages-$VER.apk" "build/ObrixMessages-$VER-unsigned.apk"
java -jar "$SIGNER" verify "dist/ObrixMessages-$VER.apk"

echo "[6/6] doğrulama"
python3 - "$VER" <<'PY'
import sys, zipfile
ver = sys.argv[1]
z = zipfile.ZipFile(f"dist/ObrixMessages-{ver}.apk")
print("  içerik:", z.namelist())
PY
ls -l dist/
