# Obrix Messages — sunucusuz (serverless) yerel + internet mesajlaşma

(eski adı: YANKI) · sürüm **0.2.0** · paket `dev.obrix.messages` · minSdk 24 (Android 7) · APK ~41 KB

Sunucu **yok**: mesajlar cihazda üretilir, uçtan uca şifrelenir, yalnız cihazda saklanır.
Derleme **Gradle/aapt2 olmadan**: `javac` → `d8` → elle yazılan binary `AndroidManifest.xml` + `resources.arsc` → `apksigner`.

## İndirme
**[ObrixMessages-0.2.0.apk](https://github.com/Obrix-rgb/obrix-messages/releases/latest)**

## 0.2.0'da ne var
| Özellik | Durum |
|---|---|
| **Uygulama simgesi** | Var: konuşma balonu halkası, koyu zemin. `tools/icon.py` PNG'yi elle üretiyor, `tools/arsc.py` `resources.arsc`'yi elle yazıyor (aapt2 olmadan). |
| **Hesap oluşturma** | Var: ilk açılışta kurulum ekranı — görünen ad + kullanıcı adı, cihazda üretilen EC anahtarı, 10 karakterlik **kısa kimlik** (`K3F92-QW7XZ`), `OBX1.…` **yedek kodu** ile başka telefona geri yükleme. |
| **İnternet üzerinden mesajlaşma** | Var: herkese açık bir ntfy aktarıcısı üzerinden, içerik yine uçtan uca şifreli. |
| Yakın ağ modu | Korundu: aynı Wi-Fi/hotspot'ta UDP keşif + TCP, 4 sn'de bir duyuru. |

## Nasıl çalışıyor

### Yakın ağ (LAN)
```
UDP 47101  "YANKI1 <fp16> <b64 nick> <tcpPort>"   4 sn'de bir broadcast
TCP 47100  "HELLO <fp> <b64 pub> <b64 nick>"
           "M <msgId> <b64 iv||AES-GCM>"  →  "A <msgId>"  (✓✓)
```

### İnternet (aktarıcı = ntfy, varsayılan `https://ntfy.sh`)
```
obxi-<kısaKimlik>   açık anahtar kartı  {"t":"p","f":..,"n":ad,"k":<b64 pub>}
obxq-<kısaKimlik>   gelen kutusu        {"t":"d","i":msgId,"d":<b64 iv||AES-GCM>} / {"t":"a","a":msgId}
```
- Her cihaz kendi gelen kutusunu okur, kişinin açık anahtar kartını çekip **ECDH (P-256) → SHA-256 → AES-256-GCM** anahtarını kurar.
- Aktarıcı yalnızca şifreli metni taşır. Sunucu tarafında hesap, rehber, mesaj geçmişi **yok** (ntfy 12 saat tutar).
- Kişi ekleme: karşı tarafın kısa kimliğini yaz → anahtar kartı çekilir.

## Dosya yapısı
```
src/dev/obrix/messages/
  Id.java            kimlik + hesap + yedek kodu + kısa kimlik (base32)
  Crypto.java        ECDH → AES-256-GCM
  Store.java         SQLite: peers, contacts, msgs (yalnız cihazda)
  Net.java           yakın ağ: UDP keşif + TCP mesaj
  Relay.java         internet: ntfy POST + JSON akışı (since ile)
  SetupActivity.java hesap oluşturma / geri yükleme
  MainActivity.java  sekmeler: Yakın ağ · İnternet, kişi ekleme, hesabım
  ChatActivity.java  sohbet
tools/axml.py        binary AndroidManifest.xml yazıcısı
tools/arsc.py        binary resources.arsc yazıcısı (tek paket, drawable)
tools/icon.py        PNG simge üreteci
build.sh             derleme + imzalama
```

## Dürüst sınırlar
- **İnternet modu bir aktarıcıya dayanır** (ntfy.sh). "Sunucu yok" burada "veri sunucusu yok" demek: aktarıcı şifreli paketi taşır, okuyamaz; ama **kimin ne zaman yazdığını** (üstveri) görür, konu adları açık anahtardan türetildiği için kimlikler görünür. Tamamen sunucusuz internet mesajlaşması (Tor/mesh) ayrı bir iş.
- İleriye dönük gizlilik yok (statik ECDH), kimlik doğrulama TOFU: parmak izlerini elle karşılaştırmadıkça aktif MITM'e karşı koruma yok. 0.3'te QR ile doğrulama planlı.
- Kısa kimliğini bilen herkes sana şifreli **çöp mesaj** gönderebilir (engelleme yok).
- Uygulama yalnız açıkken dinler; arka plan servisi yok. Çevrimdışıyken gelen mesaj, uygulama açıldığında `since` ile yakalanır (ntfy 12 saat).
- Yedek kodu = özel anahtarın kendisi. Kopyalayan hesabı ele geçirir.

## Kurulum sorunları
- **"Uygulama yüklenmedi"**: Android 11+ (targetSdk≥30) `resources.arsc`'nin APK içinde **sıkıştırılmamış ve 4 bayta hizalı** olmasını zorunlu tutar. 0.2.0'da arsc deflate edilmişti → kurulum reddediliyordu. 0.2.1'de `tools/package.py` arsc'yi STORED + hizalı yazıyor.
- Paket adı `dev.obrix.messages`; 0.1.0 (`dev.yanki`) ayrı bir uygulama olarak görünür, onu elle kaldır.
- İmza anahtarı hep aynı (`keystore.jks`), bu yüzden yeni sürümler eskisinin üzerine kurulur.

## Derleme / yayın
- Yerel: `sh build.sh` (JDK 17 + `android.jar` + `d8.jar` + `apksigner.jar`; `ANDROID_HOME` ya da `/opt/android`).
- CI: `.github/workflows/build.yml` — `main` push → artefakt; `v*` etiketi → Release + APK.
- Sürüm: `VERSION` dosyası. `versionCode = major*10000 + minor*100 + patch`.

## Yol haritası
- 0.3: QR ile anahtar doğrulama, sohbet listesi (son mesaj + okunmadı), karanlık tema, bildirim
- 0.4: arka plan servisi, dosya/fotoğraf, kendinden imzalı grup
- 0.5: kendi aktarıcını barındırma (`Relay.base()` ayarlanabilir), Tor köprüsü
