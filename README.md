# Obrix Messages — sunucusuz (serverless) yerel mesajlaşma

(eski adı: YANKI)

Sürüm: **0.1.0** · Paket: `dev.obrix.messages` · Uygulama adı: **Obrix Messages** · minSdk 24 (Android 7), targetSdk 34 · APK ~25 KB
Derleme: `sh build.sh` (JDK 17 + d8 + AXML yazıcı + apksigner; aapt/Gradle **yok**)

## Ne yapar
- Aynı Wi-Fi ağındaki (veya telefondan açılan hotspot'a bağlı) cihazlar birbirini **UDP broadcast** ile bulur (port 47101).
- Mesajlar **TCP 47100** üzerinden, cihazlar arasında **ECDH (P-256) ile anlaşılan AES-256-GCM** anahtarıyla şifreli gider.
- **Hiçbir sunucu yok**, **hiçbir hesap yok**, internet gerekmez (yalnız yerel ağ paketi gerekir).
- Mesajlar **sadece cihazdaki SQLite dosyasında** (`/data/data/dev.obrix.messages/databases/yanki.db`) tutulur. Uygulama silinince silinir.
- Kimlik: cihazda üretilen EC anahtar çifti; parmak izi = SHA-256(pub) ilk 16 hex. Sunucu olmadığı için "kayıt" yok.

## Dosya yapısı
```
src/dev/obrix/messages/
  Id.java          cihaz kimliği (EC P-256 anahtar çifti, SharedPreferences)
  Crypto.java      ECDH -> SHA-256 -> AES-256-GCM
  Store.java       SQLite (peers, msgs) — cihaz içi depo
  Net.java         UDP keşif + TCP mesaj kanalı + protokol
  MainActivity.java  keşfedilen cihazlar listesi
  ChatActivity.java  sohbet ekranı
tools/axml.py      AndroidManifest.xml'i binary AXML olarak üreten yazıcı
build.sh           derleme + imzalama hattı
```

## Protokol
```
UDP 47101  : "YANKI1 <fp16> <base64(nick)> <tcpPort>"  (4 sn'de bir broadcast + tek seferlik yanıt)
TCP 47100  : "HELLO <fp16> <base64(X509 pub)> <base64(nick)>"   (iki yön, bağlantı başında)
             "M <msgId> <base64(iv||AES-GCM(metin))>"
             "A <msgId>"        (teslim onayı -> ✓✓)
```

## Güvenlik notları (dürüst sınırlar)
- Anahtar değişimi **statik ECDH**: ileriye dönük gizlilik (forward secrecy) yok; anahtar çalınırsa eski mesajlar çözülebilir.
- Kimlik doğrulama **TOFU** (ilk görülen anahtara güven). Aynı ağdaki aktif bir saldırgan (MITM) parmak izleri elle karşılaştırılmadıkça araya girebilir. Sürüm 0.2 için: QR ile parmak izi doğrulama.
- Uygulama **yalnız açıkken** çalışır (servis yok) → arka planda keşif/mesaj yok.
- Alıcı çevrimdışıysa mesaj **gönderilemez** (store-and-forward yok); kuyruk sadece cihazda "⏳" olarak durur.

## İndirme
**[ObrixMessages-0.1.0.apk](https://github.com/Obrix-rgb/obrix-messages/releases/latest)** — Releases sayfasından indir.
sha256: `0885804a bd080542 95c888f0 309f2fcd 04a8a8bd 06138ff8 161d59f0 5542ac64`

## APK'yı GitHub üzerinden üretme
`.github/workflows/build.yml` her `main` push'unda ve elle çalıştırmada şunları yapar:
1. JDK 17 + Android SDK (d8/apksigner) hazırlar — Gradle **kullanılmaz**.
2. `sh build.sh` ile APK'yı derler, imzalar.
3. `YANKI-apk` adıyla artefakt yükler; `workflow_dispatch` veya `v*` etiketinde ayrıca **Release** oluşturup APK'yı ekler.

APK indirme: depo → **Releases** (veya Actions → son çalışma → Artifacts).
Sürümü artırmak için `VERSION` dosyasını değiştir (ör. `0.2.0`), commit'le — `versionCode` otomatik hesaplanır (`major*10000+minor*100+patch`).

İmza anahtarı `keystore.jks` (parola `yanki123`) depoda duruyor; böylece yeni sürümler eskisinin üzerine kurulabiliyor. Anahtarı değiştirirsen kullanıcılar uygulamayı silip yeniden kurmalı.

## Kurulum
1. APK'yı telefona indir, "bilinmeyen kaynaklara izin ver" de, kur.
2. İki telefonda da uygulamayı aç, görünen adı yaz, Kaydet.
3. İki cihaz aynı Wi-Fi'da / aynı hotspot'ta olsun. Birkaç saniye içinde liste dolar.
4. Cihaza dokun → sohbet. ✓ gönderildi, ✓✓ karşı taraf çözdü.

Sorun çıkarsa alttaki tek satırlık günlük ipucu verir: "Keşif dinleniyor", "Bağlantı kuruldu", "Bağlanamadı: …".
Modem "AP/client isolation" açıksa cihazlar birbirini görmez — hotspot ile test edin.

## Yol haritası
- 0.2: QR ile anahtar doğrulama, sohbet geçmişi listesi (ana ekran), uygulama simgesi/tema (aapt2 gerekir)
- 0.3: Wi-Fi Direct (modem olmadan cihazdan cihaza), grup sohbeti
- 0.4: çevrimdışı kuyruk + aynı ağdaki üçüncü cihaz üzerinden iletme (store-and-forward), dosya/fotoğraf
- Uzun vadeli: internet üzerinden sunucusuz mesaj = Tor/rendezvous veya mesh — "tam sunucusuz" mümkün değil, bir aktarım noktası şart.
