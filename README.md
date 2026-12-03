# Obrix Messages — sunucusuz (serverless) yerel + internet mesajlaşma

(eski adı: YANKI) · sürüm **0.3.0** · paket `dev.obrix.messages` · minSdk 24 (Android 7) · APK ~54 KB

Sunucu **yok**: mesajlar cihazda üretilir, uçtan uca şifrelenir, yalnız cihazda saklanır.
Derleme **Gradle/aapt2 olmadan**: `javac` → `d8` → elle yazılan binary `AndroidManifest.xml` + `resources.arsc` → `apksigner`.

## İndirme
**[ObrixMessages-0.3.0.apk](https://github.com/Obrix-rgb/obrix-messages/releases/latest)**

## İnternet aktarıcısı: ne görür, ücretsiz mi?
ntfy.sh — **ücretsiz ve açık kaynak**; hesap gerekmez. Bizim kullanımımızda **içeriği göremez**:
mesaj ve dosyalar cihazda AES-256-GCM ile şifrelenir, aktarıcıya yalnızca şifreli blok gider (anahtarlar aktarıcıya hiç gitmez, ECDH ile iki cihaz arasında türetilir).

Görebildiği (üstveri): konu adları (kısa kimlikten türetilir → kim olduğun), IP adresin, mesaj boyutu ve zamanı, foto/dosya boyutu. Yani "kim, ne zaman, ne kadar" — ama "ne yazdı" değil.

Ücretsiz katman sınırları (ntfy.sh): **250 mesaj/gün**, **mesaj başına 4 KB**, **ek dosya 2 MB/dosya**, ziyaretçi başına toplam 20 MB, ekler **3 saat** sonra silinir, mesaj önbelleği **12 saat**, 500 MB/24s bant genişliği. Bunlar IP (ziyaretçi) bazlıdır.
Bu yüzden: tek mesaj sınırı için uzun metin otomatik parçalanır; dosya sınırı 1,9 MB (uygulama uyarır). Kendi sunucunu kurmak istersen `Relay.setBase()` ile adres değiştirilebilir.

## 0.3.0'da ne var
| Yenilik | Ayrıntı |
|---|---|
| **Dosya gönderme** | 📎 düğmesi, her tür dosya (≤1,9 MB). İnternette: dosya şifrelenir → aktarıcıya yüklenir → adres şifreli mesajla gider. Yakın ağda: TCP üzerinden şifreli. Alınan dosya uygulama dizinine kaydedilir, API 29+ ise **İndirilenler/Obrix** klasörüne de kopyalanır. Fotoğraflar sohbette küçük önizlemeyle görünür. |
| **Kalıcı geçmiş** | Ana ekranda **Sohbetler** sekmesi: tüm konuşmalar son mesaj + saat ile, SQLite'tan okunur. Uygulama kapansa/açılsa da mesajlar durur (veritabanı `obrix.db`, sürüm 3). |
| **Yeni tema** | Koyu gradyanlı başlık, yumuşak mavi zemin, yuvarlatılmış balonlar, renkli avatarlar, gri/mavi/green tik renkleri. |
| **Tik anlamı netleşti** | ⏳ kuyrukta · ✓ aktarıcıya ulaştı · ✓✓ **karşı taraf çözdü ve kaydetti** · ⚠ gönderilemedi. ✓✓ yalnız o sohbetin karşı tarafından gelen onayla verilir (başkası veremez). |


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
obxq-<kısaKimlik>   gelen kutusu        {"t":"d","i":msgId,"d":<b64 iv||AES-GCM>}
                                        {"t":"f","i":msgId,"u":<ek adresi>,"fn":ad,"s":boyut}
                                        {"t":"a","a":msgId}                     (onay)
obxf-<gönderen>-<alıcı>-<msgId>  şifreli dosya bloğu (ntfy eki olarak yüklenir)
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
  Relay.java         internet: ntfy POST/akış + dosya yükleme/indirme, ✓✓ onayı
  SetupActivity.java hesap oluşturma / geri yükleme
  MainActivity.java  sekmeler: Yakın ağ · İnternet, kişi ekleme, hesabım
  ChatActivity.java  sohbet + dosya seçme/önizleme
  Ui.java            tema (gradyanlar, balonlar, tik renkleri)
tools/axml.py        binary AndroidManifest.xml yazıcısı
tools/arsc.py        binary resources.arsc yazıcısı (tek paket, drawable)
tools/icon.py        PNG simge üreteci
build.sh             derleme + imzalama
```

## Dürüst sınırlar
- **İnternet modu bir aktarıcıya dayanır** (ntfy.sh). "Sunucu yok" burada "veri sunucusu yok" demek: aktarıcı şifreli paketi taşır, okuyamaz; ama **kimin ne zaman yazdığını** (üstveri) görür, konu adları açık anahtardan türetildiği için kimlikler görünür. Tamamen sunucusuz internet mesajlaşması (Tor/mesh) ayrı bir iş.
- İleriye dönük gizlilik yok (statik ECDH), kimlik doğrulama TOFU: parmak izlerini elle karşılaştırmadıkça aktif MITM'e karşı koruma yok. 0.3'te QR ile doğrulama planlı.
- Kısa kimliğini bilen herkes sana şifreli **çöp mesaj** gönderebilir (engelleme yok).
- Uygulama yalnız açıkken dinler; arka plan servisi yok. Çevrimdışıyken gelen mesaj/dosya, uygulama açıldığında `since` ile yakalanır (16 saat/12 saat penceresi; ekler 3 saat sonra silinir — dosya o pencereyi kaçırırsa inmez, "📎 aktarım bekliyor…" olarak kalır).
- Aktarıcıdaki ek adresi (`ntfy.sh/file/xxxx.bin`) tahmin edilemez ama teknik olarak herkese açıktır; içerik şifreli olduğu için okunamaz.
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
