#!/bin/sh
# Tüm testler: çekirdek (STUN + UDP deliklama) + arayüz (node, sahte DOM)
set -e
cd "$(dirname "$0")"
echo "== çekirdek =="
rm -rf /tmp/obx-t && mkdir -p /tmp/obx-t
javac -nowarn -encoding UTF-8 -d /tmp/obx-t \
  app/src/dev/obrix/messages/Kripto.java \
  app/src/dev/obrix/messages/Json.java \
  app/src/dev/obrix/messages/Stun.java \
  app/src/dev/obrix/messages/Medya.java \
  tools/jvmtest/dev/obrix/messages/TestMedya.java
LANG=C.UTF-8 java -cp /tmp/obx-t dev.obrix.messages.TestMedya
echo
echo "== arayüz =="
node --check app/assets/ui/uygulama.js
node tools/jstest.js
