# Obrix Messages

**Sunucusuz**, uçtan uca şifreli Android mesajlaşma. Sürüm **2.2.0** · paket `dev.obrix.messages` · minSdk 26 (Android 8).

Hiçbir sunucu, bulut ya da hesap servisi yoktur: mesajlar cihazda üretilir, uçtan uca şifrelenir ve yalnız cihazda saklanır.
Cihazlar birbirini **Tor `.onion` adresleri** üzerinden bulur; arada aktarıcı yoktur.

## İndirme
**[ObrixMessages-2.2.0.apk](https://github.com/Obrix-rgb/obrix-messages/releases/latest)**

## Özellikler
- Kullanıcı adı + şifre ile yerel hesap (PBKDF2-HMAC-SHA256, 200.000 tur); özel anahtar AES-256-GCM ile sarılı, yalnız cihazda.
- Uygulama açılır açılmaz **gömülü Tor** başlar: kalıcı v3 `.onion` adresi + SOCKS5 (127.0.0.1:9151).
- Davet kodu (`OBX4…`) ile kişi ekleme → karşı tarafa **mesaj isteği** gider, kabul edince yazışma açılır.
- Metin, fotoğraf, video, ses ve her tür dosya (200 MB'a kadar), grup sohbetleri + **kanallar**.
- Gruplara **üye ekleme**: kişi listesinden davet, davet koduyla davet, üye sayısı ve üyeler listesi.
- **Sesli ve görüntülü arama**: sinyalleşme Tor'dan, ses/görüntü **doğrudan internetten (UDP eşten eşe)** akar; STUN yalnız kendi dış adresini öğrenmek için kullanılır, veri oradan geçmez. Her paket ayrı AES-256-GCM.
- Kalıcı oturum (Android Keystore), karanlık tema, bildirimler, okundu/teslim, "yazıyor…".
- **Güncelleme**: GitHub Releases denetlenir; yeni sürüm varsa bildirim + engelleyici güncelleme ekranı.
  "GitHub'dan indir" tarayıcıda sürüm sayfasını açar; APK'yı sen indirip kurarsın. Uygulama kendisi APK
  indirip kurmaz ("bilinmeyen uygulama yükleme" izni istemez → Play Protect'ın "zararlı" engeli çıkmaz).

## Kurulum (Android)
1. APK'yı indir, dosya yöneticisinden dokun.
2. *Bilinmeyen kaynaklara izin ver* → aç.
3. Google Play Protect "Zararlı uygulama engellendi" derse **"Yine de yükleyin"**e bas
   ("Anladım" yalnızca pencereyi kapatır, kurmaz). Play Protect, Play dışından gelen
   bütün APK'lar için bu uyarıyı gösterebilir.
4. Eski sürüm farklı bir anahtarla imzalandıysa "Uygulama yüklenemedi" derse önce eskiyi kaldır.

## Şifreleme
| Katman | Yöntem |
|---|---|
| Kimlik | EC P-256; uid = SHA-256(açık anahtar) → `XXXXX-XXXXX` |
| Oturum | ECDH + iki taraflı taze nonce → HKDF-SHA256 (yönlü anahtarlar) |
| Çerçeve | AES-256-GCM, sayaç + rastgele nonce, yinelenen çerçeve reddi |
| İleri gizlilik | Her mesaj anahtarı tek kullanımlık (HMAC zinciri, atlama ≤ 512) |
| Disk | Mesaj metni ve dosya adı AES-256-GCM; anahtar paroladan türetilir, RAM'de |
| Medya | Ses 20 ms PCM paketleri ve görüntü parçaları ayrı ayrı AES-256-GCM |
| Taşıma | Tor v3 onion (mesajlar), UDP + deliklama (arama) |

## Derleme
```
./build.sh        # aapt2 + javac + D8 + zipalign + apksigner  →  ObrixMessages-<sürüm>.apk
./test.sh         # STUN/Medya (JVM) + arayüz (node) testleri
```
Gradle gerekmez. Ortam değişkenleri: `ANDROID_JAR_PATH`, `R8_JAR`.

## Tor
`lib/arm64-v8a/libtor.so` ve `lib/armeabi-v7a/libtor.so` Tor Project'in BSD-3 lisanslı tor ikilisidir
(Guardian Project derlemesi). Lisans: `app/assets/lisans-tor.txt`.

## Sınırlar
- Arama için iki tarafın da doğrudan UDP erişilebilir olması gerekir (IPv6 ya da NAT deliklama).
  İki taraf da simetrik NAT arkasındaysa arama kurulamaz — sunucu/aktarıcı (TURN) olmadan bu sınır aşılamaz.
- Tor'un gecikmesi gerçek zamanlı ses için uygun değildir; bu yüzden aramalar Tor'dan geçirilmez.
