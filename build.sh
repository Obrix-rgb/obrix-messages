#!/bin/sh
# Obrix Messages derleme hattı — Gradle yok: aapt2 + javac + D8(r8.jar) + zipalign + apksigner.
set -e
cd "$(dirname "$0")"

ANDROID_JAR=${ANDROID_JAR_PATH:-/opt/sdk/platforms/android-34-ext12/android.jar}
R8_JAR=${R8_JAR:-/opt/and/r8.jar}
AAPT2=$(command -v aapt2)
ZIPALIGN=$(command -v zipalign)
APKSIGNER=$(command -v apksigner)

SURUM=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/AndroidManifest.xml | head -1)
KOD=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' app/AndroidManifest.xml | head -1)
CIKTI=${1:-/home/agora/ObrixMessages-$SURUM.apk}

rm -rf yap
mkdir -p yap/compiled yap/gen yap/classes yap/dex yap/stage

# Regresyon kapısı: decompile artığı (gövdesi boş bırakılmış) metot varsa derleme durur
if grep -rn "Method not decompiled" app/src >/dev/null 2>&1; then
  echo "!! decompile artığı metot var:"; grep -rn "Method not decompiled" app/src
  exit 1
fi

echo "==> aapt2 compile"
"$AAPT2" compile --dir app/res -o yap/compiled/res.zip

echo "==> aapt2 link"
"$AAPT2" link \
  -o yap/base.apk \
  -I "$ANDROID_JAR" \
  --manifest app/AndroidManifest.xml \
  -A app/assets \
  --java yap/gen \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code "$KOD" \
  --version-name "$SURUM" \
  --auto-add-overlay \
  yap/compiled/res.zip

echo "==> javac"
find app/src yap/gen -name '*.java' > yap/kaynaklar.txt
set +e
javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -classpath "$ANDROID_JAR" \
  -d yap/classes @yap/kaynaklar.txt > yap/javac.log 2>&1
JAVAC_KOD=$?
set -e
grep -v "^Note:" yap/javac.log | head -40 || true
if [ "$JAVAC_KOD" -ne 0 ]; then
  echo "!! javac başarısız (kod $JAVAC_KOD) — yap/javac.log"
  exit 1
fi
for c in MainActivity Cekirdek Ag Arama Medya Stun Kamera Kasa YerelSunucu Kopru Tor Depo Guncelleme; do
  if [ ! -f "yap/classes/dev/obrix/messages/$c.class" ]; then
    echo "!! eksik sınıf: $c"
    exit 1
  fi
done

echo "==> d8"
find yap/classes -name '*.class' > yap/siniflar.txt
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" \
  --output yap/dex @yap/siniflar.txt

echo "==> paketle"
cp yap/base.apk yap/unsigned.apk
( cd yap/dex && zip -q -X ../unsigned.apk classes.dex )

# gömülü Tor (PIE) — native kütüphane dizininden çalıştırılır
for abi in arm64-v8a armeabi-v7a; do
  if [ -f "app/src/main/jniLibs/$abi/libtor.so" ]; then
    mkdir -p "yap/stage/lib/$abi"
    cp "app/src/main/jniLibs/$abi/libtor.so" "yap/stage/lib/$abi/"
  fi
done
if [ -d yap/stage/lib ]; then
  ( cd yap/stage && zip -q -X -r ../unsigned.apk lib )
fi

"$ZIPALIGN" -p -f 4 yap/unsigned.apk yap/aligned.apk

echo "==> imzala"
if [ ! -f keys/obrix-messages.jks ]; then
  keytool -genkeypair -v -keystore keys/obrix-messages.jks \
    -storepass obrix2026 -keypass obrix2026 -alias obrixmessages \
    -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=Obrix Messages, OU=Obrix, O=Obrix, L=Adana, C=TR" 2>&1 | tail -3
fi

"$APKSIGNER" sign --ks keys/obrix-messages.jks --ks-pass pass:obrix2026 \
  --key-pass pass:obrix2026 --ks-key-alias obrixmessages \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$CIKTI" yap/aligned.apk

"$APKSIGNER" verify --print-certs "$CIKTI" | head -4
echo
echo "APK: $CIKTI"
ls -lh "$CIKTI" | awk '{print "boyut:", $5}'
sha256sum "$CIKTI"
