/* Obrix Messages — arayüz mantığı (çerçevesiz, bağımlılıksız) */
(function () {
  'use strict';

  var $ = function (s) { return document.querySelector(s); };
  var $$ = function (s) { return Array.prototype.slice.call(document.querySelectorAll(s)); };

  // ------------------------------------------------------------------ köprü
  var cbSayac = 0;
  var bekleyenCbs = {};
  var Android = window.Android;

  function cagir(metot, args) {
    return new Promise(function (coz, reddet) {
      var id = 'c' + (++cbSayac);
      bekleyenCbs[id] = coz;
      try {
        Android.cagir(metot, JSON.stringify(args || {}), id);
      } catch (e) {
        delete bekleyenCbs[id];
        reddet(e);
      }
      setTimeout(function () {
        if (bekleyenCbs[id]) { delete bekleyenCbs[id]; coz({ ok: false, hata: 'zaman aşımı' }); }
      }, 45000);
    });
  }
  window.__cevap = function (id, sonuc) {
    var f = bekleyenCbs[id];
    delete bekleyenCbs[id];
    if (f) f(sonuc || { ok: false, hata: 'boş yanıt' });
  };

  // ------------------------------------------------------------------ durum
  var S = {
    hazir: false,
    kullanici: '', nick: '', uid: '', davet: '', boyut: 0,
    sohbetler: [], kisiler: [], esler: [], cevrimici: {},
    sohbet: null, kanal: '', mesajlar: [], kanallar: [],
    istekler: [], tor: {}, agPort: 47111, guncelleme: null,
    arama: { durum: 'yok' },
    sonYazma: 0,
    yuzdeler: {}
  };

  // ------------------------------------------------------------------ yardımcı
  function kacis(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }
  function saat(ts) {
    var d = new Date(Number(ts) || Date.now());
    return ('0' + d.getHours()).slice(-2) + ':' + ('0' + d.getMinutes()).slice(-2);
  }
  function tarihEtiketi(ts) {
    var d = new Date(Number(ts) || Date.now());
    var bugun = new Date();
    var fark = Math.floor((new Date(bugun.getFullYear(), bugun.getMonth(), bugun.getDate()) -
      new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 86400000);
    if (fark === 0) return 'bugün';
    if (fark === 1) return 'dün';
    return d.getDate() + '.' + (d.getMonth() + 1) + '.' + d.getFullYear();
  }
  function bas(ad) {
    ad = String(ad || '?').trim();
    if (!ad) return '?';
    var p = ad.split(/\s+/);
    if (p.length > 1) return (p[0][0] + p[1][0]).toUpperCase();
    return ad.slice(0, 2).toUpperCase();
  }
  function renk(tohum) {
    var h = 0, s = String(tohum || 'x');
    for (var i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) % 360;
    return 'linear-gradient(135deg, hsl(' + h + ',62%,58%), hsl(' + ((h + 46) % 360) + ',68%,46%))';
  }
  function boyutYazi(n) {
    n = Number(n) || 0;
    if (n < 1024) return n + ' B';
    if (n < 1048576) return (n / 1024).toFixed(1) + ' KB';
    if (n < 1073741824) return (n / 1048576).toFixed(1) + ' MB';
    return (n / 1073741824).toFixed(2) + ' GB';
  }
  function medyaUrl(id) {
    var yol = location.pathname;
    if (yol.slice(-1) === '/') yol = yol.slice(0, -1);
    return yol + '/m/' + encodeURIComponent(id);
  }
  var toastZaman = 0;
  function toast(metin, sure) {
    var t = $('#toast');
    t.textContent = metin;
    t.classList.remove('gizli');
    clearTimeout(toastZaman);
    toastZaman = setTimeout(function () { t.classList.add('gizli'); }, sure || 2400);
  }

  function ekranGoster(ad) {
    ['giris', 'ana', 'sohbet'].forEach(function (e) {
      var d = document.getElementById('ekran-' + e);
      if (d) d.classList.toggle('gizli', e !== ad);
    });
  }

  function panel(html) {
    $('#panel').innerHTML = html;
    $('#katman').classList.remove('gizli');
  }
  function panelKapat() {
    $('#katman').classList.add('gizli');
    $('#panel').innerHTML = '';
  }
  $('#katman').addEventListener('click', function (ev) {
    if (ev.target.id === 'katman') panelKapat();
  });

  // ------------------------------------------------------------------ giriş
  var girisSekme = 'yeni';
  $$('#giris-sekme button').forEach(function (b) {
    b.addEventListener('click', function () {
      girisSekme = b.getAttribute('data-sekme');
      $$('#giris-sekme button').forEach(function (x) { x.classList.toggle('aktif', x === b); });
      $('#alan-yeni').classList.toggle('gizli', girisSekme !== 'yeni');
      $('#alan-mevcut').classList.toggle('gizli', girisSekme !== 'mevcut');
      $('#giris-hata').classList.add('gizli');
    });
  });
  function girisHata(metin) {
    var e = $('#giris-hata');
    e.textContent = metin;
    e.classList.remove('gizli');
  }

  $('#btn-kayit').addEventListener('click', function () {
    var k = $('#y-kullanici').value.trim();
    var n = $('#y-nick').value.trim();
    var s = $('#y-sifre').value;
    var s2 = $('#y-sifre2').value;
    if (!/^[A-Za-z0-9_.]{3,20}$/.test(k)) return girisHata('Kullanıcı adı 3-20 karakter; harf, rakam, _ ve . kullanılabilir.');
    if (s.length < 6) return girisHata('Şifre en az 6 karakter olmalı.');
    if (s !== s2) return girisHata('Şifreler birbiriyle aynı değil.');
    this.disabled = true;
    var btn = this;
    cagir('kayit', { a: k, b: n || k, c: s }).then(function (r) {
      btn.disabled = false;
      if (!r.ok) return girisHata(r.hata || 'Hesap oluşturulamadı');
      girisSonrasi(r);
    });
  });

  $('#btn-giris').addEventListener('click', function () {
    var k = $('#m-kullanici').value.trim();
    var s = $('#m-sifre').value;
    if (!s) return girisHata('Şifreni gir.');
    var btn = this;
    btn.disabled = true;
    cagir('giris', { a: k, b: s }).then(function (r) {
      btn.disabled = false;
      if (!r.ok) return girisHata(r.hata || 'Giriş yapılamadı');
      girisSonrasi(r);
    });
  });

  function girisSonrasi(r) {
    S.kullanici = r.kullanici || '';
    S.nick = r.nick || S.kullanici;
    S.uid = r.uid || '';
    ekranGoster('ana');
    yukleAna();
    cagir('guncellemeKontrol').then(function (g) {
      if (g && g.ok && g.guncel === false) guncellemeEkrani(g);
    });
  }

  // ------------------------------------------------------------------ ana ekran
  var gorunum = 'sohbetler';
  $$('#ana-sekmeler button').forEach(function (b) {
    b.addEventListener('click', function () {
      gorunum = b.getAttribute('data-gorunum');
      $$('#ana-sekmeler button').forEach(function (x) { x.classList.toggle('aktif', x === b); });
      ['sohbetler', 'kisiler', 'ayarlar'].forEach(function (g) {
        document.getElementById('gorunum-' + g).classList.toggle('gizli', g !== gorunum);
      });
      if (gorunum === 'ayarlar') ayarlariCiz();
    });
  });

  function yukleAna() {
    return Promise.all([
      cagir('genel'),
      cagir('sohbetler'),
      cagir('kisiler'),
      cagir('istekler')
    ]).then(function (r) {
      var g = r[0] || {};
      S.kullanici = g.kullanici || S.kullanici;
      S.nick = g.nick || S.nick;
      S.uid = g.uid || S.uid;
      S.davet = g.davet || '';
      S.boyut = g.boyut || 0;
      S.esler = (g.ag && g.ag.esler) || [];
      S.agPort = (g.ag && g.ag.port) || 47111;
      if (typeof S.sonHata === 'undefined') S.sonHata = g.sonHata || '';
      if (g.sonHata && !S.sonHataUyarildi) {
        S.sonHataUyarildi = true;
        toast('Önceki açılışta hata oluştu — Ayarlar → Tanı', 4000);
      }
      S.tor = g.tor || {};
      if (g.surum) S.surum = g.surum;
      if (typeof S.oto === 'undefined') S.oto = true;
      S.tor.adres = (g.tor && g.tor.onion)
        ? (g.tor.onion + ':' + ((g.ag && g.ag.port) || 47111)) : '';
      S.sohbetler = (r[1] && r[1].liste) || [];
      S.kisiler = (r[2] && r[2].liste) || [];
      S.cevrimici = (r[2] && r[2].cevrimici) || {};
      S.istekler = (r[3] && r[3].liste) || [];
      S.hazir = true;
      cizUst();
      cizSohbetler();
      cizKisiler();
      if (gorunum === 'ayarlar') ayarlariCiz();
    });
  }

  function cizUst() {
    $('#ben-avatar').textContent = bas(S.nick || S.kullanici);
    $('#ben-avatar').style.background = renk(S.uid);
    $('#ben-ad').textContent = S.nick || S.kullanici || '—';
    var cevrimiciSayi = 0;
    for (var k in S.cevrimici) if (S.cevrimici[k]) cevrimiciSayi++;
    var torDur = (S.tor && S.tor.hazir) ? 'Tor ✓ onion' :
      ((S.tor && S.tor.calisiyor) ? 'Tor başlıyor…' : 'Tor kapalı');
    $('#ben-durum').textContent = (S.nick || '') + ' · ' + torDur +
      (cevrimiciSayi > 0 ? ' · ' + cevrimiciSayi + ' çevrimiçi' : '');
  }

  function sohbetAdi(s) {
    if (s.ad && String(s.ad).trim()) return s.ad;
    var k = S.kisiler.filter(function (x) { return x.uid === s.id; })[0];
    return k ? (k.nick || k.kullanici) : s.id;
  }

  function grupAdi(i) {
    try {
      var v = JSON.parse(i.veri || '{}');
      return v.ad || 'Grup';
    } catch (e) { return 'Grup'; }
  }

  function onizleme(s) {
    if (s.son && String(s.son).trim()) return s.son;
    return 'Henüz mesaj yok';
  }

  function cizSohbetler() {
    var kap = $('#gorunum-sohbetler');
    var istekH = '';
    if (S.istekler.length) {
      istekH += '<div class="bos" style="padding:14px 20px 6px;text-align:left;color:#2ED3B7">' +
        'MESAJ İSTEKLERİ (' + S.istekler.length + ')</div>';
      S.istekler.forEach(function (i) {
        var grup = i.tip === 'grup';
        var baslik = grup ? 'Grup daveti' : 'Mesaj isteği';
        istekH += '<div class="kutu" style="margin:8px 12px;border-color:rgba(46,211,183,.35)">' +
          '<div class="satir" style="border:0;padding:4px 0">' +
          '<div class="avatar" style="background:' + renk(i.uid) + '">' +
          (grup ? '👥' : kacis(bas(i.nick))) + '</div>' +
          '<div class="satir-orta"><div class="satir-ad">' + kacis(i.nick || i.uid) + '</div>' +
          '<div class="satir-alt">' + kacis(baslik) + (grup ? ' · ' + kacis(grupAdi(i)) : '') +
          '</div></div></div>' +
          '<div class="dugme-satir" style="margin-top:8px">' +
          '<button class="mini" data-istek-red="' + kacis(i.id) + '">Reddet</button>' +
          '<button class="mini vurgulu" data-istek-kabul="' + kacis(i.id) + '">Kabul et</button>' +
          '</div></div>';
      });
    }
    if (!S.sohbetler.length && !S.istekler.length) {
      kap.innerHTML = '<div class="bos"><b>Henüz sohbet yok</b>' +
        'Birinin davet kodunu yapıştır: mesaj isteği gider, kabul edince yazışırsınız.<br>' +
        'Ayarlar → Davet kodum ile kendi kodunu paylaş.</div>';
      return;
    }
    var h = istekH;
    S.sohbetler.forEach(function (s) {
      var ad = sohbetAdi(s);
      var acik = s.tip === 'birey' && S.cevrimici[s.id];
      h += '<div class="satir" data-sohbet="' + kacis(s.id) + '">' +
        '<div class="avatar" style="background:' + (s.tip === 'grup' ? 'linear-gradient(135deg,#7C6BF7,#3B82F6)' : renk(s.id)) + '">' +
        (s.tip === 'grup' ? '👥' : kacis(bas(ad))) + '</div>' +
        '<div class="satir-orta">' +
        '<div class="satir-ad">' + kacis(ad) + (acik ? ' <span class="nokta acik"></span>' : '') +
        (s.tip === 'grup' ? ' <span class="etiket">grup</span>' : '') + '</div>' +
        '<div class="satir-alt">' + kacis(onizleme(s)) + '</div></div>' +
        '<div class="satir-sag"><div class="satir-saat">' + (s.son_zaman ? saat(s.son_zaman) : '') + '</div>' +
        (s.okunmadi > 0 ? '<div class="rozet">' + s.okunmadi + '</div>' : '') +
        '</div></div>';
    });
    kap.innerHTML = h;
    $$('#gorunum-sohbetler [data-istek-kabul]').forEach(function (el) {
      el.addEventListener('click', function () {
        var id = el.getAttribute('data-istek-kabul');
        cagir('istekKabul', { a: id }).then(function (r) {
          if (!r.ok) return toast(r.hata || 'Kabul edilemedi');
          toast(r.mesaj || 'İstek kabul edildi');
          yukleAna().then(function () { if (r.gid) sohbetAc(r.gid, ''); });
        });
      });
    });
    $$('#gorunum-sohbetler [data-istek-red]').forEach(function (el) {
      el.addEventListener('click', function () {
        cagir('istekRed', { a: el.getAttribute('data-istek-red') }).then(function (r) {
          toast(r.ok ? 'İstek reddedildi' : (r.hata || 'Reddedilemedi'));
          yukleAna();
        });
      });
    });
    $$('#gorunum-sohbetler .satir').forEach(function (el) {
      var id = el.getAttribute('data-sohbet');
      el.addEventListener('click', function () {
        if (el.__uzunBasildi) { el.__uzunBasildi = false; return; }
        sohbetAc(id, '');
      });
      uzunBas(el, function () { sohbetMenu(id); });
    });
  }

  function cizKisiler() {
    var kap = $('#gorunum-kisiler');
    var h = '';
    if (S.kisiler.length) {
      h += '<div class="bos" style="padding:14px 20px 4px;text-align:left;color:#8C9BB0">' +
        'KİŞİLER</div>';
      S.kisiler.forEach(function (k) {
        var acik = !!S.cevrimici[k.uid];
        var onay = Number(k.onay);
        var durum = onay === 1 ? (acik ? 'çevrimiçi' : 'çevrimdışı')
          : (k.yon === 'giden' ? 'istek gönderildi · yanıt bekleniyor' : 'istek geldi');
        h += '<div class="satir" data-kisi="' + kacis(k.uid) + '">' +
          '<div class="avatar" style="background:' + renk(k.uid) + '">' + kacis(bas(k.nick || k.kullanici)) + '</div>' +
          '<div class="satir-orta"><div class="satir-ad">' + kacis(k.nick || k.kullanici) +
          (onay === 0 ? ' <span class="etiket">istek</span>' : '') + '</div>' +
          '<div class="satir-alt">' + kacis(durum) + '</div></div>' +
          '<div class="satir-sag">' +
          (onay === 1 ? '<button class="mini vurgulu" data-yaz="' + kacis(k.uid) + '">Yaz</button>' : '') +
          '</div></div>';
      });
    } else {
      h = '<div class="bos"><b>Kimse yok</b>' +
        'Birinin davet kodunu yapıştır: mesaj isteği gönderilir; karşı taraf kabul edince yazışırsınız.</div>';
    }
    h += '<div style="padding:0 12px 12px"><button class="mini" id="kisi-ekle-btn" ' +
      'style="width:100%;padding:13px">＋ Davet koduyla kişi ekle</button></div>';
    h += '<div class="kutu"><h4>İpucu</h4><div class="bilgi">' +
      'Kişiler internet üzerinden Tor (.onion) ile buluşur; yerel ağ gerekmez. ' +
      'Davet kodu kişinin kimliğini, açık anahtarını ve Tor adresini taşır.</div></div>';
    kap.innerHTML = h;
    $$('#gorunum-kisiler [data-kisi]').forEach(function (el) {
      var id = el.getAttribute('data-kisi');
      el.addEventListener('click', function () {
        if (el.__uzunBasildi) { el.__uzunBasildi = false; return; }
        sohbetAc(id, '');
      });
      uzunBas(el, function () { kisiMenu(id); });
    });
    $$('#gorunum-kisiler [data-yaz]').forEach(function (el) {
      el.addEventListener('click', function (ev) {
        ev.stopPropagation();
        sohbetAc(el.getAttribute('data-yaz'), '');
      });
    });
    var ke = document.getElementById('kisi-ekle-btn');
    if (ke) ke.addEventListener('click', davetEklePaneli);
  }

  // ------------------------------------------------------------------ ayarlar
  function ayarlariCiz() {
    var h = '';
    h += '<div class="kutu"><h4>Tor · internet üzerinden</h4>' + torOzet() + '</div>';
    h += '<div class="kutu"><h4>Hesabım</h4>' +
      '<div class="dikey-satir"><span>Görünen ad</span><span class="deger">' + kacis(S.nick) + '</span></div>' +
      '<div class="dikey-satir"><span>Kullanıcı adı</span><span class="deger">' + kacis(S.kullanici) + '</span></div>' +
      '<div class="dikey-satir"><span>Kimlik</span><span class="deger">' + kacis(S.uid) + '</span></div>' +
      '<div class="dikey-satir"><span>Veri boyutu</span><span class="deger">' + boyutYazi(S.boyut) + '</span></div>' +
      '</div>';

    h += '<div class="kutu"><h4>Davet kodu</h4>' +
      '<div class="bilgi">Kişinin bu kodu bir kez yapıştırması yeterli; sonra doğrudan yazışabilirsiniz.</div>' +
      '<div class="kod" id="ben-davet">' + kacis(S.davet || '—') + '</div>' +
      '<div class="dugme-satir"><button class="mini" id="btn-davet-kopyala">Kopyala</button>' +
      '<button class="mini" id="btn-davet-paylas">Paylaş</button></div></div>';

    h += '<div class="kutu"><h4>Bağlantı</h4>' +
      '<div class="bilgi">Sunucu yok. Mesajlar Tor (.onion) üzerinden, uçtan uca şifreli gider: ' +
      'her cihaz kendi onion adresini dinler, karşı taraf o adrese bağlanır. Kayıtlı kişi sayısı: ' +
      '<b>' + S.kisiler.length + '</b>.</div>' +
      '<div class="dugme-satir"><button class="mini" id="btn-gunluk">Ağ günlüğü</button></div></div>';

    h += '<div class="kutu"><h4>Güncelleme</h4>' +
      '<div class="dikey-satir"><span>Sürüm</span><span class="deger">' +
      kacis(S.surum || '—') + '</span></div>' +
      '<div class="bilgi" id="gunc-durum">' +
      (S.guncelleme ? kacis(guncellemeMetni(S.guncelleme)) : 'Güncelleme denetimi yapılmadı.') +
      '</div><div class="dugme-satir">' +
      '<button class="mini" id="btn-gunc-kontrol">Güncellemeyi denetle</button>' +
      '<button class="mini vurgulu" id="btn-gunc-kur" style="display:' +
      (S.guncelleme && S.guncelleme.guncel === false ? 'block' : 'none') + '">İndir ve kur</button>' +
      '</div></div>';

    var oto = !!S.oto;
    h += '<div class="kutu"><h4>Oturum</h4>' +
      '<div class="bilgi">' + (oto
        ? 'Uygulama kapansa da oturum açık kalır: anahtar cihazın donanım destekli ' +
          'keystore\'unda saklanır, şifren tekrar sorulmaz.'
        : 'Her açılışta şifre sorulur.') + '</div>' +
      '<div class="dikey-satir"><span>Kapanınca oturumu koru</span>' +
      '<button class="mini" id="btn-oto">' + (oto ? 'Açık · kapat' : 'Kapalı · aç') + '</button></div>' +
      '<div class="dugme-satir"><button class="mini" id="btn-kilitle2">Kilitle</button>' +
      '<button class="mini tehlike" id="btn-cikis">Çıkış yap</button></div></div>';

    h += '<div class="kutu"><h4>Tanı</h4><div class="bilgi">' +
      (S.sonHata
        ? 'Önceki açılışta bir hata oluştu. Ayrıntı için “Son hata”ya bas.'
        : 'Son açılışlar temiz.') + '</div>' +
      '<div class="dugme-satir"><button class="mini" id="btn-son-hata">Son hata</button></div></div>';

    h += '<div class="kutu"><h4>Güvenlik</h4><div class="bilgi">' +
      'Şifren PBKDF2-HMAC-SHA256 (200.000 tur) ile anahtara çevrilir; özel anahtarın AES-256-GCM ile ' +
      'sarılıp yalnız bu cihazda saklanır. Her mesaj tek kullanımlık anahtarla (zincir) şifrelenir: ' +
      'geçmiş mesajlar sonradan çözülemez.</div>' +
      '<div class="dugme-satir"><button class="mini tehlike" id="btn-kilitle">Kilitle</button>' +
      '<button class="mini tehlike" id="btn-hesap-sil">Hesabı sil</button></div></div>';

    $('#gorunum-ayarlar').innerHTML = h;

    $('#btn-davet-kopyala').addEventListener('click', function () { kopyala(S.davet); });
    var tb = document.getElementById('btn-tor');
    if (tb) tb.addEventListener('click', function () {
      if (S.tor && S.tor.calisiyor) {
        cagir('torDurdur').then(function () { toast('Tor durduruldu'); setTimeout(ayarlariCiz, 600); });
      } else {
        toast('Tor başlatılıyor… (30–60 sn sürebilir)');
        cagir('torBaslat').then(function () { setTimeout(ayarlariCiz, 2500); });
      }
    });
    var tg = document.getElementById('btn-tor-gunluk');
    if (tg) tg.addEventListener('click', function () {
      cagir('torDurum').then(function (r) {
        var satirlar = (r.tor && r.tor.gunluk) || [];
        var s = satirlar.slice(-80).join('\n') || 'kayıt yok';
        panel('<h3>Tor günlüğü</h3><div class="kod" style="max-height:50vh">' + kacis(s) + '</div>' +
          '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
        $('#p-kapat').addEventListener('click', panelKapat);
      });
    });
    var ta = document.getElementById('btn-tor-adres');
    if (ta) ta.addEventListener('click', function () {
      var adres = (S.tor && S.tor.adres) || '';
      if (!adres) return toast('Tor henüz hazır değil');
      kopyala(adres);
    });
    $('#btn-davet-paylas').addEventListener('click', function () {
      var t = document.createElement('textarea');
      t.value = S.davet;
      document.body.appendChild(t);
      t.select();
      try { document.execCommand('copy'); toast('Davet kodu kopyalandı'); } catch (e) { toast('Kopyalanamadı'); }
      document.body.removeChild(t);
    });
    var sh = document.getElementById('btn-son-hata');
    if (sh) sh.addEventListener('click', function () {
      var t = S.sonHata || 'Kayıtlı hata yok.';
      panel('<h3>Son hata</h3><div class="kod" style="max-height:50vh">' + kacis(t) + '</div>' +
        '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
      document.getElementById('p-kapat').addEventListener('click', panelKapat);
    });
    var gk = document.getElementById('btn-gunc-kontrol');
    if (gk) gk.addEventListener('click', function () {
      toast('Güncelleme denetleniyor…');
      cagir('guncellemeKontrol').then(function (r) {
        S.guncelleme = r;
        if (gorunum === 'ayarlar') ayarlariCiz();
        if (r && r.ok && r.guncel === false) guncellemeEkrani(r);
        else if (r && r.ok) toast('Güncelsin: ' + (r.mevcut || S.surum || ''));
        else toast(r && r.hata ? ('Denetlenemedi: ' + r.hata) : 'Denetlenemedi');
      });
    });
    var gk2 = document.getElementById('btn-gunc-kur');
    if (gk2) gk2.addEventListener('click', function () {
      if (S.guncelleme) guncellemeEkrani(S.guncelleme);
    });
    $('#btn-gunluk').addEventListener('click', function () {
      cagir('gunluk').then(function (r) {
        var s = (r.satirlar || []).slice(-60).join('\n') || 'kayıt yok';
        panel('<h3>Ağ günlüğü</h3><div class="kod" style="max-height:50vh">' + kacis(s) + '</div>' +
          '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
        $('#p-kapat').addEventListener('click', panelKapat);
      });
    });
    var bo = document.getElementById('btn-oto');
    if (bo) bo.addEventListener('click', function () {
      var yeni = !S.oto;
      cagir('otoGirisAyarla', { acik: yeni }).then(function (r) {
        S.oto = yeni && r.ok;
        toast(r.mesaj || (yeni ? 'Açıldı' : 'Kapatıldı'));
        ayarlariCiz();
      });
    });
    var bc = document.getElementById('btn-cikis');
    if (bc) bc.addEventListener('click', function () {
      onayPaneli('Çıkış yap', 'Oturum kapanır ve şifre tekrar sorulur. ' +
        'Mesajlar cihazda kalır.', 'Çıkış', function () {
        cagir('cikis').then(function () {
          S.oto = false;
          ekranGoster('giris');
          girisEkrani({ kurulu: true, kullanici: S.kullanici });
        });
      });
    });
    var bk2 = document.getElementById('btn-kilitle2');
    if (bk2) bk2.addEventListener('click', function () {
      cagir('cikis').then(function () {
        S.oto = false;
        ekranGoster('giris');
        girisEkrani({ kurulu: true, kullanici: S.kullanici });
        toast('Kilitlendi — şifreyle aç');
      });
    });
    $('#btn-kilitle').addEventListener('click', function () {
      cagir('cikis').then(function () {
        panelKapat();
        S.oto = false;
        ekranGoster('giris');
        girisEkrani({ kurulu: true, kullanici: S.kullanici });
      });
    });
    $('#btn-hesap-sil').addEventListener('click', hesapSilPaneli);
  }

  function torOzet() {
    var t = S.tor || {};
    if (!t.calisiyor) {
      return '<div class="bilgi">Tor kapalı. Uygulama açılınca Tor kendiliğinden başlar: ' +
        'bir <b>.onion</b> adresi açar ve tüm mesajlar internet üzerinden, <b>aradaki hiçbir sunucu olmadan</b> ' +
        'şifreli gider. Wi-Fi şart değil; mobil veri de yeter.</div>' +
        (t.hata ? '<div class="ipucu" style="color:#FFB3AE">' + kacis(t.hata) + '</div>' : '') +
        '<div class="dugme-satir"><button class="birincil" id="btn-tor">Tor\'u başlat</button>' +
        '<button class="mini" id="btn-tor-gunluk">Günlük</button></div>';
    }
    var hazir = !!t.hazir;
    return '<div class="bilgi">' + (hazir
      ? '✓ Tor hazır. Arkadaşların bu <b>.onion</b> adresiyle sana her yerden ulaşır:'
      : '⏳ Tor başlıyor… (devre kurulumu 30–60 sn)') + '</div>' +
      '<div class="kod" id="tor-adres">' + kacis((t.adres || 'henüz yok')) + '</div>' +
      (t.hata ? '<div class="ipucu" style="color:#FFB3AE">' + kacis(t.hata) + '</div>' : '') +
      '<div class="dugme-satir"><button class="mini" id="btn-tor-adres">Adresi kopyala</button>' +
      '<button class="mini" id="btn-tor-gunluk">Günlük</button>' +
      '<button class="mini tehlike" id="btn-tor">Durdur</button></div>';
  }

  function guncellemeMetni(g) {
    if (!g) return '';
    if (g.ok === false) return 'Denetlenemedi: ' + (g.hata || 'bilinmeyen hata');
    if (g.guncel) return 'Güncelsin (' + (g.mevcut || S.surum || '') + ').';
    return 'Yeni sürüm hazır: ' + (g.surum || '?') + ' — güncellenmeden kullanılamaz.';
  }

  var guncKatman = null;

  function guncellemeEkrani(g) {
    S.guncelleme = g;
    var eski = document.getElementById('guncelleme-katman');
    if (eski && eski.parentNode) eski.parentNode.removeChild(eski);
    if (g.guncel !== false) return;
    var k = document.createElement('div');
    k.id = 'guncelleme-katman';
    k.style.cssText = 'position:fixed;inset:0;z-index:999;background:#0B0F14;' +
      'display:flex;flex-direction:column;justify-content:center;padding:26px;gap:14px;' +
      'font-family:-apple-system,Roboto,sans-serif;color:#E9EFF7';
    k.innerHTML =
      '<div style="font-size:13px;letter-spacing:.6px;color:#2ED3B7;font-weight:800">GÜNCELLEME GEREKLİ</div>' +
      '<div style="font-size:26px;font-weight:800;line-height:1.15">Obrix Messages ' +
      kacis(g.surum || '') + '</div>' +
      '<div style="font-size:14px;color:#8C9BB0">Mevcut sürüm: ' + kacis(g.mevcut || S.surum || '') +
      '<br>Yeni sürüm yüklenmeden uygulama kullanılamaz.</div>' +
      '<div style="background:#151D28;border:1px solid rgba(255,255,255,.08);border-radius:14px;' +
      'padding:14px;font-size:13.5px;line-height:1.5;max-height:38vh;overflow:auto;white-space:pre-wrap">' +
      kacis(g.notlar || 'Yeni sürüm yayında.') + '</div>' +
      '<div id="gunc-yuzde" style="font-size:13px;color:#8C9BB0">' +
      (g.boyut ? ('Boyut: ' + boyutYazi(g.boyut)) : '') + '</div>' +
      '<button class="birincil" id="gunc-indir">GitHub\'dan indir</button>' +
      '<div style="font-size:12.5px;color:#8C9BB0;line-height:1.5">' +
      '1) Butona bas → tarayıcıda sürüm sayfası açılır.<br>' +
      '2) APK\'yı indir ve dokun.<br>' +
      '3) Google Play Protect “Zararlı uygulama engellendi” derse <b>“Yine de yükleyin”</b>e bas ' +
      '(“Anladım” sadece pencereyi kapatır, kurmaz). İzin istenirse “Bilinmeyen kaynaklara izin ver”.<br>' +
      '4) Kurunca uygulama yeni sürümle açılır.</div>' +
      '<button class="mini" id="gunc-tekrar">Tekrar dene</button>';
    document.body.appendChild(k);
    guncKatman = k;
    var indir = document.getElementById('gunc-indir');
    indir.addEventListener('click', function () {
      cagir('guncellemeAc', { a: g.url }).then(function (r) {
        document.getElementById('gunc-yuzde').textContent =
          r.ok ? 'İndirme sayfası tarayıcıda açıldı.' : (r.hata || 'Tarayıcı açılamadı');
      });
    });
    document.getElementById('gunc-tekrar').addEventListener('click', function () {
      cagir('guncellemeKontrol').then(function (r) {
        if (r && r.ok && r.guncel === false) guncellemeEkrani(r);
        else toast('Güncelsin');
      });
    });
  }

  function kopyala(metin) {
    var t = document.createElement('textarea');
    t.value = metin || '';
    t.style.position = 'fixed'; t.style.opacity = '0';
    document.body.appendChild(t);
    t.select();
    try { document.execCommand('copy'); toast('Kopyalandı'); } catch (e) { toast('Kopyalanamadı'); }
    document.body.removeChild(t);
  }

  function ipPaneli() {
    panel('<h3>IP ile bağlan</h3>' +
      '<div class="ipucu">Yalnız tanılama içindir: karşı tarafın IP adresini elle girin.</div>' +
      '<label>IP adresi</label><input id="p-ip" placeholder="192.168.1.42" inputmode="decimal">' +
      '<label>Port</label><input id="p-port" value="47111" inputmode="numeric">' +
      '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
      '<button class="birincil" id="p-tamam">Bağlan</button></div>');
    $('#p-iptal').addEventListener('click', panelKapat);
    $('#p-tamam').addEventListener('click', function () {
      var ip = $('#p-ip').value.trim(), port = parseInt($('#p-port').value, 10) || 47111;
      if (!ip) return toast('IP gir');
      cagir('ipBaglan', { a: ip, port: port }).then(function (r) {
        panelKapat();
        toast(r.mesaj || r.hata || 'Deneniyor');
        setTimeout(yukleAna, 1800);
      });
    });
  }

  function hesapSilPaneli() {
    panel('<h3>Hesabı sil</h3>' +
      '<div class="ipucu">Bu cihazdaki <b>tüm</b> mesajlar, kişiler, medya ve anahtarlar silinir. ' +
      'Geri alınamaz. Onaylamak için şifreni gir.</div>' +
      '<label>Şifre</label><input id="p-sifre" type="password">' +
      '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
      '<button class="birincil" id="p-sil" style="background:#F0524B;color:#fff">Kalıcı sil</button></div>');
    $('#p-iptal').addEventListener('click', panelKapat);
    $('#p-sil').addEventListener('click', function () {
      cagir('hesabiSil', { a: $('#p-sifre').value }).then(function (r) {
        if (!r.ok) return toast(r.hata || 'Silinemedi');
        panelKapat();
        ekranGoster('giris');
        toast('Hesap ve tüm veriler silindi');
      });
    });
  }

  /** Uzun basma algısı (mobil): 500 ms basılı tutunca tetikler. */
  function uzunBas(el, cb) {
    var zaman = 0;
    el.addEventListener('touchstart', function () {
      zaman = setTimeout(function () {
        el.__uzunBasildi = true;
        if (navigator.vibrate) { try { navigator.vibrate(12); } catch (e) {} }
        cb();
      }, 500);
    }, { passive: true });
    var iptal = function () { clearTimeout(zaman); };
    el.addEventListener('touchend', iptal);
    el.addEventListener('touchmove', iptal);
    el.addEventListener('touchcancel', iptal);
    el.addEventListener('contextmenu', function (ev) { ev.preventDefault(); el.__uzunBasildi = true; cb(); });
  }

  function onayPaneli(baslik, metin, dugme, cb) {
    panel('<h3>' + kacis(baslik) + '</h3><div class="ipucu">' + kacis(metin) + '</div>' +
      '<div class="dugme-satir"><button id="p-iptal">Vazgeç</button>' +
      '<button class="birincil" id="p-onay" style="background:#F0524B;color:#fff">' +
      kacis(dugme) + '</button></div>');
    document.getElementById('p-iptal').addEventListener('click', panelKapat);
    document.getElementById('p-onay').addEventListener('click', function () {
      panelKapat();
      cb();
    });
  }

  /** Sohbet satırı menüsü: temizle ya da kişiyi/grupu tamamen sil. */
  function sohbetMenu(id) {
    var s = S.sohbetler.filter(function (x) { return x.id === id; })[0] ||
      { id: id, tip: 'birey', ad: '' };
    var grup = s.tip === 'grup';
    panel('<h3>' + kacis(sohbetAdi(s)) + '</h3>' +
      '<div class="ipucu">' + (grup
        ? 'Grup, kanalları ve tüm mesajları silinir.'
        : 'Kişi ve bu kişiyle olan tüm mesajlar silinir.') + ' Geri alınamaz.</div>' +
      '<div class="satir" id="p-ac"><div class="satir-orta"><div class="satir-ad">Sohbeti aç</div></div></div>' +
      '<div class="satir" id="p-temizle"><div class="satir-orta"><div class="satir-ad">Mesajları temizle</div>' +
      '<div class="satir-alt">Kişi listede kalır, konuşma silinir</div></div></div>' +
      '<div class="satir" id="p-sil"><div class="satir-orta"><div class="satir-ad" ' +
      'style="color:#FFB3AE">' + (grup ? 'Grubu sil' : 'Kişiyi sil') + '</div>' +
      '<div class="satir-alt">Listeden tamamen kaldır</div></div></div>' +
      '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
    document.getElementById('p-kapat').addEventListener('click', panelKapat);
    document.getElementById('p-ac').addEventListener('click', function () {
      panelKapat();
      sohbetAc(id, '');
    });
    document.getElementById('p-temizle').addEventListener('click', function () {
      panelKapat();
      onayPaneli('Mesajları temizle', 'Bu sohbetteki tüm mesajlar silinecek.', 'Temizle', function () {
        cagir('sohbetSil', { a: id }).then(function (r) {
          toast(r.ok ? 'Mesajlar temizlendi' : (r.hata || 'Temizlenemedi'));
          if (S.sohbet === id) mesajlariYukle(true);
          yukleAna();
        });
      });
    });
    document.getElementById('p-sil').addEventListener('click', function () {
      panelKapat();
      onayPaneli(grup ? 'Grubu sil' : 'Kişiyi sil',
        (grup ? 'Grup' : 'Kişi') + ' ve tüm mesajlar bu cihazdan kalıcı olarak silinecek.',
        'Sil', function () {
          cagir('sohbetTamSil', { a: id }).then(function (r) {
            toast(r.mesaj || r.hata || 'Silindi');
            if (S.sohbet === id) { S.sohbet = null; ekranGoster('ana'); }
            yukleAna();
          });
        });
    });
  }

  /** Kişiler listesindeki satır menüsü. */
  function kisiMenu(uid) {
    var k = S.kisiler.filter(function (x) { return x.uid === uid; })[0] || { uid: uid, nick: uid };
    panel('<h3>' + kacis(k.nick || k.kullanici || uid) + '</h3>' +
      '<div class="dikey-satir"><span>Kimlik</span><span class="deger">' + kacis(uid) + '</span></div>' +
      '<div class="satir" id="p-ac"><div class="satir-orta"><div class="satir-ad">Sohbeti aç</div></div></div>' +
      '<div class="satir" id="p-sil"><div class="satir-orta"><div class="satir-ad" ' +
      'style="color:#FFB3AE">Kişiyi sil</div><div class="satir-alt">Mesajlar da silinir</div></div></div>' +
      '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
    document.getElementById('p-kapat').addEventListener('click', panelKapat);
    document.getElementById('p-ac').addEventListener('click', function () {
      panelKapat();
      sohbetAc(uid, '');
    });
    document.getElementById('p-sil').addEventListener('click', function () {
      panelKapat();
      onayPaneli('Kişiyi sil', 'Kişi ve tüm mesajları bu cihazdan silinecek.', 'Sil', function () {
        cagir('kisiSil', { a: uid }).then(function (r) {
          toast(r.mesaj || r.hata || 'Silindi');
          yukleAna();
        });
      });
    });
  }

  // ------------------------------------------------------------------ yeni sohbet / grup
  $('#fab').addEventListener('click', function () {
    var h = '<h3>Yeni sohbet</h3>' +
      '<div class="dugme-satir" style="margin-top:0;margin-bottom:12px">' +
      '<button id="p-kullanici-ekle">Davet koduyla ekle</button></div>';
    var kayitli = S.kisiler;
    if (kayitli.length) {
      kayitli.forEach(function (k) {
        h += '<div class="satir" data-yeni="' + kacis(k.uid) + '">' +
          '<div class="avatar kucuk" style="background:' + renk(k.uid) + '">' +
          kacis(bas(k.nick || k.kullanici)) + '</div>' +
          '<div class="satir-orta"><div class="satir-ad">' + kacis(k.nick || k.kullanici) + '</div>' +
          '<div class="satir-alt">' + kacis(k.uid) + '</div></div></div>';
      });
    } else {
      h += '<div class="ipucu">Kayıtlı kişi yok. Karşı tarafın davet kodunu yapıştır; ' +
        'ona mesaj isteği gider, kabul edince yazışabilirsin.</div>';
    }
    h += '<div class="dugme-satir"><button id="p-grup">👥 Grup oluştur</button>' +
      '<button class="birincil" id="p-davet-ekle">Davet kodu ekle</button></div>';
    panel(h);
    $$('#panel [data-yeni]').forEach(function (el) {
      el.addEventListener('click', function () {
        panelKapat();
        sohbetAc(el.getAttribute('data-yeni'), '');
      });
    });
    $('#p-grup').addEventListener('click', grupPaneli);
    $('#p-davet-ekle').addEventListener('click', davetEklePaneli);
    $('#p-kullanici-ekle').addEventListener('click', davetEklePaneli);
  });

  function davetEklePaneli() {
    panel('<h3>Davet koduyla kişi ekle</h3>' +
      '<div class="ipucu">Karşı tarafın <b>Ayarlar → Davet kodum</b> ekranındaki kodu yapıştır. ' +
      'Eklediğinde ona bir <b>mesaj isteği</b> gider; kabul edince yazışabilirsiniz.</div>' +
      '<label>Davet kodu</label>' +
      '<textarea class="kod" id="p-kod" placeholder="OBX4… (kodu yapıştır)"></textarea>' +
      '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
      '<button class="birincil" id="p-ekle">İstek gönder</button></div>');
    $('#p-iptal').addEventListener('click', panelKapat);
    $('#p-ekle').addEventListener('click', function () {
      var kod = ($('#p-kod').value || '').trim();
      if (!kod) return toast('Kod boş');
      cagir('davetCoz', { a: kod }).then(function (r) {
        if (!r.ok) return toast(r.hata || 'Eklenemedi');
        panelKapat();
        toast(r.mesaj || 'Mesaj isteği gönderildi');
        yukleAna();
      });
    });
  }

  function grupPaneli() {
    var h = '<h3>Yeni grup</h3><label>Grup adı</label>' +
      '<input id="p-grupad" placeholder="ör. Aile, Proje Ekibi">' +
      '<label>Üyeler (davet gönderilir)</label>';
    var kabul = S.kisiler.filter(function (k) { return Number(k.onay) === 1; });
    if (!kabul.length) h += '<div class="ipucu">Henüz kabul edilmiş kişi yok. Önce davet koduyla kişi ekle.</div>';
    kabul.forEach(function (k) {
      h += '<div class="secim" data-uid="' + kacis(k.uid) + '">' +
        '<input type="checkbox" value="' + kacis(k.uid) + '">' +
        '<div class="avatar kucuk" style="background:' + renk(k.uid) + '">' +
        kacis(bas(k.nick || k.kullanici)) + '</div>' +
        '<div style="flex:1">' + kacis(k.nick || k.kullanici) + '</div></div>';
    });
    h += '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
      '<button class="birincil" id="p-olustur">Oluştur</button></div>';
    panel(h);
    $$('#panel .secim').forEach(function (el) {
      el.addEventListener('click', function (ev) {
        var k = el.querySelector('input');
        if (ev.target !== k) k.checked = !k.checked;
        el.classList.toggle('secilmis', k.checked);
      });
    });
    $('#p-iptal').addEventListener('click', panelKapat);
    $('#p-olustur').addEventListener('click', function () {
      var ad = $('#p-grupad').value.trim();
      if (!ad) return toast('Grup adı gir');
      var uyeler = $$('#panel input[type=checkbox]').filter(function (c) { return c.checked; })
        .map(function (c) { return c.value; });
      cagir('grupOlustur', { a: ad, uyeler: uyeler }).then(function (r) {
        if (!r.ok) return toast(r.hata || 'Oluşturulamadı');
        panelKapat();
        toast('Grup oluşturuldu; davetler gönderildi');
        yukleAna().then(function () { if (r.id) sohbetAc(r.id, ''); });
      });
    });
  }

  // ------------------------------------------------------------------ sohbet
  var kaydirmaKilidi = false;

  function sohbetAc(id, kanal) {
    S.sohbet = id;
    S.kanal = kanal || '';
    S.mesajlar = [];
    ekranGoster('sohbet');
    var s = S.sohbetler.filter(function (x) { return x.id === id; })[0];
    if (!s) s = { id: id, tip: 'birey', ad: '' };
    $('#sohbet-ad').textContent = sohbetAdi(s);
    $('#sohbet-avatar').textContent = s.tip === 'grup' ? '👥' : bas(sohbetAdi(s));
    $('#sohbet-avatar').style.background = s.tip === 'grup'
      ? 'linear-gradient(135deg,#7C6BF7,#3B82F6)' : renk(id);
    $('#btn-arama').classList.toggle('gizli', s.tip !== 'birey');
    guncelleSohbetDurum();
    mesajlariYukle(true).then(function () {
      kanallariCiz(s);
    });
    cagir('okundu', { a: id, b: S.kanal });
  }

  function guncelleSohbetDurum() {
    if (!S.sohbet) return;
    var cev = S.cevrimici[S.sohbet];
    var d = $('#sohbet-durum');
    if (S.sohbet.substring(0, 2) === 'g_') {
      d.textContent = 'grup · uçtan uca şifreli';
      d.className = 'durum';
    } else {
      d.textContent = cev ? 'çevrimiçi' : 'çevrimdışı · ağda bekleniyor';
      d.className = 'durum' + (cev ? ' cevrimici' : '');
    }
  }

  function kanallariCiz(s) {
    var serit = $('#kanal-seridi');
    if (!s || s.tip !== 'grup') {
      serit.classList.add('gizli');
      return;
    }
    var kanallar = S.kanallar.length ? S.kanallar : [{ id: S.sohbet + '_genel', ad: 'genel' }];
    var h = '<button class="cip' + (!S.kanal || S.kanal === kanallar[0].id ? ' aktif' : '') +
      '" data-kanal="">genel</button>';
    kanallar.forEach(function (k) {
      if (k.ad === 'genel') return;
      h += '<button class="cip' + (S.kanal === k.id ? ' aktif' : '') + '" data-kanal="' +
        kacis(k.id) + '">' + kacis(k.ad) + '</button>';
    });
    h += '<button class="cip" id="btn-yeni-kanal">＋ kanal</button>';
    serit.innerHTML = h;
    serit.classList.remove('gizli');
    $$('#kanal-seridi [data-kanal]').forEach(function (b) {
      b.addEventListener('click', function () {
        S.kanal = b.getAttribute('data-kanal') || '';
        kanallariCiz(s);
        mesajlariYukle(true);
      });
    });
    var yk = $('#btn-yeni-kanal');
    if (yk) yk.addEventListener('click', kanalPaneli);
  }

  function kanalPaneli() {
    panel('<h3>Yeni kanal</h3>' +
      '<div class="ipucu">Gruplar konu başlıklarına ayrılır (ör. genel, duyurular, proje-x). ' +
      'Her kanalın mesajları ayrı akar; tüm üyeler görür.</div>' +
      '<label>Kanal adı</label><input id="p-kanalad" placeholder="ör. duyurular">' +
      '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
      '<button class="birincil" id="p-ekle">Oluştur</button></div>');
    $('#p-iptal').addEventListener('click', panelKapat);
    $('#p-ekle').addEventListener('click', function () {
      var ad = $('#p-kanalad').value.trim();
      if (!ad) return toast('Ad gir');
      cagir('kanalEkle', { a: S.sohbet, b: ad }).then(function (r) {
        if (!r.ok) return toast(r.hata || 'Eklenemedi');
        panelKapat();
        toast(r.mesaj || 'Kanal oluşturuldu');
        S.kanal = r.id || '';
        mesajlariYukle(true);
      });
    });
  }

  function mesajlariYukle(alta) {
    if (!S.sohbet) return Promise.resolve();
    return cagir('mesajlar', { a: S.sohbet, b: S.kanal, limit: 120 }).then(function (r) {
      S.mesajlar = (r && r.liste) || [];
      S.kanallar = (r && r.kanallar) || [];
      cizMesajlar();
      kanallariCiz(S.sohbetler.filter(function (x) { return x.id === S.sohbet; })[0] ||
        { id: S.sohbet, tip: (S.sohbet && S.sohbet.substring(0, 2) === 'g_') ? 'grup' : 'birey' });
      if (alta) altaKaydir(true);
    });
  }

  function cizMesajlar() {
    var kap = $('#mesaj-alani');
    if (!S.mesajlar.length) {
      kap.innerHTML = '<div class="bos"><b>Mesaj yok</b>İlk mesajı sen yaz. ' +
        'Sohbet metinleri cihazda şifreli saklanır.</div>';
      return;
    }
    var h = '';
    var gun = '';
    var grupMu = S.sohbet && S.sohbet.substring(0, 2) === 'g_';
    S.mesajlar.forEach(function (m) {
      var g = tarihEtiketi(m.ts);
      if (g !== gun) {
        gun = g;
        h += '<div class="gun">' + kacis(g) + '</div>';
      }
      h += balon(m, grupMu);
    });
    kap.innerHTML = h;
    $$('#mesaj-alani img[data-buyuk]').forEach(function (i) {
      i.addEventListener('click', function () {
        panel('<div style="text-align:center"><img src="' + i.getAttribute('src') +
          '" style="max-width:100%;border-radius:12px"></div>' +
          '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
        $('#p-kapat').addEventListener('click', panelKapat);
      });
    });
  }

  function balon(m, grupMu) {
    var giden = m.yon === 'giden';
    var ic = '';
    if (grupMu && !giden && m.gonderen) {
      var k = S.kisiler.filter(function (x) { return x.uid === m.gonderen; })[0];
      ic += '<div class="gonderen">' + kacis(k ? (k.nick || k.kullanici) : m.gonderen) + '</div>';
    }
    var tur = m.tur || 'metin';
    if (tur === 'resim') {
      ic += '<img data-buyuk="1" loading="lazy" src="' + medyaUrl(m.dosya) + '" alt="' +
        kacis(m.ad || 'resim') + '">';
      if (m.govde) ic += kacis(m.govde);
    } else if (tur === 'video') {
      ic += '<video controls preload="metadata" src="' + medyaUrl(m.dosya) + '"></video>';
      if (m.govde) ic += kacis(m.govde);
    } else if (tur === 'ses') {
      ic += '<audio controls preload="none" style="width:220px" src="' + medyaUrl(m.dosya) + '"></audio>';
    } else if (tur === 'dosya') {
      ic += '<a class="dosya-kart" href="' + medyaUrl(m.dosya) + '" target="_blank" download>' +
        '<span class="simg">📎</span><span class="dsag"><span class="dad">' + kacis(m.ad || 'dosya') +
        '</span><span class="dboy">' + boyutYazi(m.boy) + '</span></span></a>';
      if (m.govde) ic += kacis(m.govde);
    } else {
      ic += kacis(m.govde || '');
    }
    var tik = '';
    if (giden) {
      if (m.durum === 'okundu') tik = '<span class="tik okundu">✓✓</span>';
      else if (m.durum === 'teslim' || m.durum === 'gonderildi') tik = '<span class="tik">✓✓</span>';
      else if (m.durum === 'gonderiliyor') {
        var y = S.yuzdeler[m.dosya];
        tik = '<span class="tik">' + (y != null ? y + '%' : '…') + '</span>';
      } else tik = '<span class="tik">◌</span>';
    }
    return '<div class="balon ' + (giden ? 'giden' : 'gelen') + '">' + ic +
      '<div class="meta">' + saat(m.ts) + tik + '</div></div>';
  }

  function altaKaydir(hemen) {
    var kap = $('#mesaj-alani');
    if (!kap) return;
    setTimeout(function () { kap.scrollTop = kap.scrollHeight; }, hemen ? 0 : 60);
  }

  // ------------------------------------------------------------------ gönderme
  var metinKutu = $('#metin');
  function metinBoyutla() {
    metinKutu.style.height = 'auto';
    metinKutu.style.height = Math.min(116, metinKutu.scrollHeight) + 'px';
  }
  metinKutu.addEventListener('input', function () {
    metinBoyutla();
    var simdi = Date.now();
    if (simdi - S.sonYazma > 2500 && S.sohbet) {
      S.sonYazma = simdi;
      cagir('yaziyor', { a: S.sohbet, b: S.kanal, on: true });
    }
  });
  metinKutu.addEventListener('keydown', function (ev) {
    if (ev.key === 'Enter' && !ev.shiftKey) {
      ev.preventDefault();
      gonder();
    }
  });
  $('#btn-gonder').addEventListener('click', gonder);

  function gonder() {
    var metin = metinKutu.value.trim();
    if (!metin || !S.sohbet) return;
    metinKutu.value = '';
    metinBoyutla();
    var gecici = {
      id: 'tmp' + Date.now(), yon: 'giden', tur: 'metin', govde: metin,
      ts: Date.now(), durum: 'bekliyor', gonderen: S.uid
    };
    S.mesajlar.push(gecici);
    cizMesajlar();
    altaKaydir();
    cagir('gonder', { a: S.sohbet, b: S.kanal, c: metin }).then(function (r) {
      if (!r.ok) {
        toast(r.hata || 'Gönderilemedi');
        S.mesajlar = S.mesajlar.filter(function (x) { return x.id !== gecici.id; });
        cizMesajlar();
        return;
      }
      gecici.id = r.id;
      gecici.durum = r.durum || 'gonderildi';
      cizMesajlar();
      altaKaydir();
    });
  }

  $('#btn-ekle').addEventListener('click', function () {
    cagir('dosyaSec', { a: S.sohbet, b: S.kanal }).then(function (r) {
      if (r && !r.ok) toast(r.hata || 'Açılamadı');
    });
  });

  $('#btn-geri').addEventListener('click', function () {
    ekranGoster('ana');
    S.sohbet = null;
    yukleAna();
  });

  $('#btn-arama').addEventListener('click', function () {
    aramaYap(false);
  });

  $('#btn-video').addEventListener('click', function () {
    aramaYap(true);
  });

  function aramaYap(video) {
    if (!S.sohbet) return;
    S.bekleyenVideo = !!video;
    toast(video ? 'Görüntülü aranıyor…' : 'Aranıyor…');
    cagir(video ? 'goruntuluArama' : 'arama', { a: S.sohbet }).then(function (r) {
      if (r.ok) return;
      if (r.hata === 'MIKROFON_IZNI' || r.hata === 'KAMERA_IZNI') {
        cagir('aramaIzinIste', { video: !!video }).then(function () {
          cagir(video ? 'goruntuluArama' : 'arama', { a: S.sohbet }).then(function (r2) {
            if (!r2.ok) toast(r2.hata || 'Arama başlatılamadı');
          });
        });
        return;
      }
      toast(r.hata || 'Arama başlatılamadı');
    });
  }

  $('#btn-sohbet-menu').addEventListener('click', function () {
    var s = S.sohbetler.filter(function (x) { return x.id === S.sohbet; })[0] ||
      { id: S.sohbet, tip: 'birey', ad: '' };
    var grup = s.tip === 'grup';
    var h = '<h3>' + kacis(sohbetAdi(s)) + '</h3>' +
      '<div class="dikey-satir"><span>Kimlik</span><span class="deger">' + kacis(s.id) + '</span></div>' +
      '<div class="dikey-satir"><span>Tür</span><span class="deger">' +
      (grup ? 'grup (üye sayısı ' + String(s.uyeler || '').split(',').filter(Boolean).length + ')' : 'birebir') +
      '</span></div>';
    if (grup) {
      h += '<div class="dugme-satir"><button id="p-uye">👥 Üyeler (' +
        (String(s.uyeler || '').split(',').filter(Boolean).length + 1) + ')</button>' +
        '<button id="p-kanal">＋ Kanal</button></div>';
    }
    h += '<div class="dugme-satir"><button class="tehlike" id="p-temizle" ' +
      'style="color:#FFB3AE;border-color:rgba(240,82,75,.4)">Sohbeti temizle</button>' +
      '<button class="tehlike" id="p-kisi-sil" ' +
      'style="color:#FFB3AE;border-color:rgba(240,82,75,.4)">' +
      (grup ? 'Grubu sil' : 'Kişiyi sil') + '</button></div>';
    panel(h);
    if (grup) {
      $('#p-kanal').addEventListener('click', function () { panelKapat(); kanalPaneli(); });
      $('#p-uye').addEventListener('click', uyePaneli);
    }
    $('#p-temizle').addEventListener('click', function () {
      cagir('sohbetSil', { a: S.sohbet }).then(function (r) {
        panelKapat();
        toast(r.mesaj || 'Temizlendi');
        mesajlariYukle(true);
      });
    });
    var ks = document.getElementById('p-kisi-sil');
    if (ks) ks.addEventListener('click', function () {
      var silinen = S.sohbet;
      panelKapat();
      onayPaneli(grup ? 'Grubu sil' : 'Kişiyi sil',
        'Bu sohbet ve tüm mesajlar bu cihazdan kalıcı olarak silinecek.', 'Sil', function () {
          cagir('sohbetTamSil', { a: silinen }).then(function (r) {
            toast(r.mesaj || r.hata || 'Silindi');
            S.sohbet = null;
            ekranGoster('ana');
            yukleAna();
          });
        });
    });
  });

  function uyePaneli() {
    cagir('grupUyeler', { a: S.sohbet }).then(function (r) {
      if (!r.ok) return toast(r.hata || 'Üyeler alınamadı');
      var liste = r.liste || [];
      var uyeSet = {};
      (r.uyeler || []).forEach(function (u) { uyeSet[u] = true; });
      var h = '<h3>Üyeler (' + (r.sayi || liste.length) + ')</h3>';
      liste.forEach(function (m) {
        h += '<div class="satir">' +
          '<div class="avatar kucuk" style="background:' + renk(m.uid) + '">' +
          kacis(bas(m.nick || m.uid)) + '</div>' +
          '<div class="satir-orta"><div class="satir-ad">' + kacis(m.nick || m.uid) +
          (m.ben ? ' <span class="etiket">sen</span>' : '') + '</div>' +
          '<div class="satir-alt">' + kacis(m.uid) + ' · ' + kacis(m.durum || '') + '</div></div>' +
          (m.cevrimici && !m.ben ? '<span class="nokta acik"></span>' : '') + '</div>';
      });
      h += '<label style="margin-top:14px">Gruba üye ekle (davet gönderilir)</label>';
      var aday = S.kisiler.filter(function (k) {
        return Number(k.onay) === 1 && !uyeSet[k.uid] && k.uid !== S.uid;
      });
      if (!aday.length) {
        h += '<div class="ipucu">Eklenebilecek kişi yok — tüm kişiler ya grupta ya da henüz davet bekliyor.</div>';
      }
      aday.forEach(function (k) {
        h += '<div class="satir" data-ekle="' + kacis(k.uid) + '">' +
          '<div class="avatar kucuk" style="background:' + renk(k.uid) + '">' +
          kacis(bas(k.nick || k.kullanici)) + '</div>' +
          '<div class="satir-orta"><div class="satir-ad">' + kacis(k.nick || k.kullanici) + '</div>' +
          '<div class="satir-alt">' + kacis(k.uid) + '</div></div>' +
          '<button class="mini vurgulu">＋ Davet</button></div>';
      });
      h += '<div class="satir" id="p-kodlu"><div class="satir-orta">' +
        '<div class="satir-ad">Davet koduyla üye ekle</div>' +
        '<div class="satir-alt">Kodu yapıştır: kişi eklenir + grup daveti gider</div></div></div>';
      h += '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>';
      panel(h);
      $$('#panel [data-ekle]').forEach(function (el) {
        el.addEventListener('click', function () {
          var uid = el.getAttribute('data-ekle');
          cagir('grupUyeDavet', { a: S.sohbet, b: uid }).then(function (x) {
            toast(x.ok ? (x.mesaj || 'Davet gönderildi') : (x.hata || 'Gönderilemedi'));
            if (x.ok) uyePaneli();
          });
        });
      });
      document.getElementById('p-kodlu').addEventListener('click', function () {
        panel('<h3>Davet koduyla üye ekle</h3>' +
          '<div class="ipucu">Kişinin davet kodunu yapıştır. Kişi eklenir ve gruba davet gönderilir ' +
          '(önce mesaj isteğini kabul etmesi gerekir).</div>' +
          '<textarea class="kod" id="p-kod" placeholder="OBX4…"></textarea>' +
          '<div class="dugme-satir"><button id="p-iptal">İptal</button>' +
          '<button class="birincil" id="p-ekle2">Ekle ve davet et</button></div>');
        document.getElementById('p-iptal').addEventListener('click', panelKapat);
        document.getElementById('p-ekle2').addEventListener('click', function () {
          var kod = (document.getElementById('p-kod').value || '').trim();
          if (!kod) return toast('Kod boş');
          cagir('grupDavetKodla', { a: S.sohbet, b: kod }).then(function (x) {
            if (!x.ok) return toast(x.hata || 'Eklenemedi');
            panelKapat();
            toast(x.mesaj || 'Grup daveti gönderildi');
            yukleAna();
          });
        });
      });
      document.getElementById('p-kapat').addEventListener('click', panelKapat);
    });
  }

  // üst menü
  $('#btn-ust-menu').addEventListener('click', function () {
    panel('<h3>Menü</h3>' +
      '<div class="ipucu">Kimlik: <b>' + kacis(S.uid) + '</b></div>' +
      '<div class="satir" id="p-davet"><div class="satir-orta"><div class="satir-ad">Davet kodum</div>' +
      '<div class="satir-alt">Kopyala ve paylaş</div></div></div>' +
      '<div class="satir" id="p-davet-ekle"><div class="satir-orta">' +
      '<div class="satir-ad">Kişi ekle</div>' +
      '<div class="satir-alt">Davet kodu yapıştır; mesaj isteği gönderilir</div></div></div>' +
      '<div class="satir" id="p-ayar"><div class="satir-orta"><div class="satir-ad">Ayarlar</div>' +
      '<div class="satir-alt">Güvenlik, veri, hesap</div></div></div>' +
      '<div class="dugme-satir"><button id="p-kapat">Kapat</button></div>');
    $('#p-kapat').addEventListener('click', panelKapat);
    $('#p-davet').addEventListener('click', function () {
      panel('<h3>Davet kodum</h3><div class="ipucu">Bu kodu güvendiğin kişiye gönder.</div>' +
        '<div class="kod">' + kacis(S.davet) + '</div>' +
        '<div class="dugme-satir"><button id="p-kopyala">Kopyala</button>' +
        '<button class="birincil" id="p-kapat">Tamam</button></div>');
      $('#p-kopyala').addEventListener('click', function () { kopyala(S.davet); });
      $('#p-kapat').addEventListener('click', panelKapat);
    });
    $('#p-davet-ekle').addEventListener('click', davetEklePaneli);
    $('#p-ayar').addEventListener('click', function () {
      panelKapat();
      gorunum = 'ayarlar';
      $$('#ana-sekmeler button').forEach(function (x) {
        x.classList.toggle('aktif', x.getAttribute('data-gorunum') === 'ayarlar');
      });
      ['sohbetler', 'kisiler', 'ayarlar'].forEach(function (g) {
        document.getElementById('gorunum-' + g).classList.toggle('gizli', g !== 'ayarlar');
      });
      ayarlariCiz();
    });
  });

  // ------------------------------------------------------------------ arama katmanı
  function aramaCiz(a) {
    S.arama = a || { durum: 'yok' };
    var kat = $('#arama-katman');
    if (!a || a.durum === 'yok' || a.durum === 'bitti') {
      kat.classList.add('gizli');
      if (a && a.durum === 'bitti' && a.mesaj) toast(a.mesaj);
      return;
    }
    kat.classList.remove('gizli');
    var ad = a.nick || a.uid || '';
    $('#arama-avatar').textContent = bas(ad);
    $('#arama-avatar').style.background = renk(a.uid || ad);
    $('#arama-ad').textContent = ad;
    var d = 'bağlanıyor…';
    if (a.durum === 'giden') d = a.video ? 'Görüntülü arıyor…' : 'Çalıyor…';
    if (a.durum === 'gelen') d = a.video ? 'Gelen görüntülü arama' : 'Gelen arama';
    if (a.durum === 'bagli') {
      var s = Number(a.sure) || 0;
      d = ('0' + Math.floor(s / 60)).slice(-2) + ':' + ('0' + (s % 60)).slice(-2);
      if (a.mesaj) d += ' · ' + a.mesaj;
    }
    $('#arama-durum').textContent = d;
    $('#arama-not').textContent = a.video
      ? 'Uçtan uca şifreli · görüntü + ses'
      : 'Uçtan uca şifreli · eşten eşe';
    $('#btn-kamera').classList.toggle('gizli', !a.video);
    $('#btn-kamera').classList.toggle('secili', S.kameraAcik !== false);
    $('#btn-sessiz').classList.toggle('secili', !!S.mikrofonKapali);
    if (a.durum === 'gelen') {
      $('#btn-sessiz').innerHTML = '✓<span>Kabul</span>';
      $('#btn-kapat').innerHTML = '✕<span>Reddet</span>';
    } else {
      $('#btn-sessiz').innerHTML = '🔇<span>Sessiz</span>';
      $('#btn-kapat').innerHTML = '✕<span>Kapat</span>';
    }
  }

  /** Kabul: izin eksikse istenir, sonra tekrar denenir. Red yalnız kullanıcı reddederse. */
  function aramaKabul() {
    var v = !!(S.arama && S.arama.video);
    cagir('aramaYanitla', { kabul: true }).then(function (r) {
      if (r.ok) {
        S.arama.durum = 'bagli';
        aramaCiz(S.arama);
        return;
      }
      if (r.hata === 'MIKROFON_IZNI' || r.hata === 'KAMERA_IZNI') {
        toast('İzin isteniyor…');
        cagir('aramaIzinIste', { video: v }).then(function () {
          setTimeout(function () {
            cagir('aramaYanitla', { kabul: true }).then(function (r2) {
              if (r2.ok) {
                S.arama.durum = 'bagli';
                aramaCiz(S.arama);
              } else {
                toast(r2.hata === 'MIKROFON_IZNI' ? 'Mikrofon izni verilmedi'
                  : (r2.hata || 'Kabul edilemedi'));
              }
            });
          }, 700);
        });
        return;
      }
      toast(r.hata || 'Kabul edilemedi');
    });
  }

  $('#btn-kapat').addEventListener('click', function () {
    if (S.arama && S.arama.durum === 'gelen') {
      cagir('aramaYanitla', { kabul: false }).then(function () { aramaCiz({ durum: 'yok' }); });
    } else if (S.arama && S.arama.durum === 'giden') {
      cagir('aramaBitir').then(function () { aramaCiz({ durum: 'yok' }); });
    } else {
      cagir('aramaBitir').then(function () { aramaCiz({ durum: 'yok' }); });
    }
  });
  $('#btn-sessiz').addEventListener('click', function () {
    if (S.arama && S.arama.durum === 'gelen') {
      aramaKabul();
      return;
    }
    if (S.arama && S.arama.durum !== 'yok') {
      S.mikrofonKapali = !S.mikrofonKapali;
      cagir('mikrofon', { acik: !S.mikrofonKapali });
      this.classList.toggle('secili', S.mikrofonKapali);
    }
  });
  $('#btn-kamera').addEventListener('click', function () {
    if (!S.arama || S.arama.durum === 'yok' || S.arama.durum === 'gelen') return;
    S.kameraAcik = S.kameraAcik === false;
    cagir('kamera', { acik: S.kameraAcik });
    this.classList.toggle('secili', S.kameraAcik);
  });
  $('#btn-hoparlor').addEventListener('click', function () {
    this.classList.toggle('secili');
    toast(this.classList.contains('secili') ? 'Hoparlör açık' : 'Hoparlör kapalı');
  });

  // ------------------------------------------------------------------ olaylar
  window.__olay = function (paket) {
    if (!paket || !paket.olay) return;
    var o = paket.olay, v = paket.veri;
    if (o === 'giris') {
      if (v && v.acik) girisSonrasi(v);
    } else if (o === 'kilit') {
      ekranGoster('giris');
    } else if (o === 'yenile') {
      if (!$('#ekran-ana').classList.contains('gizli')) yukleAna();
    } else if (o === 'mesaj') {
      if (v && v.sohbet === S.sohbet && (v.kanal || '') === (S.kanal || '')) {
        var varMi = false;
        for (var i = 0; i < S.mesajlar.length; i++) if (S.mesajlar[i].id === v.id) varMi = true;
        if (!varMi) {
          S.mesajlar.push(v);
          cizMesajlar();
          altaKaydir();
        }
      }
      if (!$('#ekran-ana').classList.contains('gizli')) yukleAna();
      if (v && v.yon === 'gelen' && v.sohbet === S.sohbet) {
        cagir('okundu', { a: S.sohbet, b: S.kanal });
      }
    } else if (o === 'mesajDurum') {
      for (var j = 0; j < S.mesajlar.length; j++) {
        if (S.mesajlar[j].id === v.id) { S.mesajlar[j].durum = v.durum; cizMesajlar(); }
      }
    } else if (o === 'okunduHepsi') {
      mesajlariYukle(false);
    } else if (o === 'durum') {
      if (Array.isArray(v)) {
        S.cevrimici = {};
        v.forEach(function (x) { S.cevrimici[x.uid] = !!x.cevrimici; });
      }
      guncelleSohbetDurum();
      cizUst();
    } else if (o === 'yaziyor') {
      if (v && v.sohbet === S.sohbet) {
        var y = $('#yaziyor');
        y.textContent = (v.nick || '') + ' yazıyor…';
        y.classList.toggle('gizli', !v.on);
        if (v.on) { clearTimeout(S.yazZaman); S.yazZaman = setTimeout(function () { y.classList.add('gizli'); }, 4000); }
      }
    } else if (o === 'ilerleme') {
      if (v) {
        S.yuzdeler[v.dosya] = v.yuzde;
        cizMesajlar();
      }
    } else if (o === 'arama') {
      aramaCiz(v);
      if (v && v.durum === 'gelen') toast((v.nick || '') + ' arıyor');
    } else if (o === 'tor') {
      S.tor = v || {};
      S.tor.adres = (v && v.onion) ? (v.onion + ':' + ((S.agPort) || 47111)) : (v.adres || '');
      if (v && v.adres) S.tor.adres = v.adres;
      if (gorunum === 'ayarlar') ayarlariCiz();
      yukleAna();
    } else if (o === 'istek') {
      toast(String(v || 'Yeni istek'));
      yukleAna();
    } else if (o === 'toast') {
      toast(String(v || ''));
    } else if (o === 'guncelleme') {
      if (v && v.durum === 'indiriliyor') {
        var gy = document.getElementById('gunc-yuzde');
        if (gy) gy.textContent = 'İndiriliyor… ' + (v.yuzde >= 0 ? v.yuzde + '%' : '');
        return;
      }
      if (v && v.ok === false && v.guncel === false) {
        S.guncelleme = v;
        guncellemeEkrani(v);
      } else if (v && v.ok) {
        S.guncelleme = v;
        if (v.guncel === false) guncellemeEkrani(v);
      }
    } else if (o === 'hata') {
      toast(String(v || 'Hata'));
    } else if (o === 'izin') {
      var m = String(v || '');
      if (m.indexOf('mikrofon-verildi') === 0) {
        var videoIste = S.arama && S.arama.durum === 'gelen' ? !!S.arama.video : S.bekleyenVideo;
        if (S.arama && S.arama.durum === 'gelen') {
          aramaKabul();
        } else if (videoIste) {
          cagir('goruntuluArama', { a: S.sohbet }).then(function (r) {
            if (!r.ok) toast(r.hata || 'Arama başlatılamadı');
          });
        }
      } else {
        toast('Mikrofon izni verilmedi');
      }
    } else if (o === 'ac') {
      if (v && v.sohbet) sohbetAc(v.sohbet, '');
    }
  };

  // ------------------------------------------------------------------ geri tuşu
  window.__geri = function () {
    if (!$('#katman').classList.contains('gizli')) { panelKapat(); return true; }
    if (!$('#arama-katman').classList.contains('gizli')) {
      cagir('aramaBitir'); aramaCiz({ durum: 'yok' }); return true;
    }
    if (!$('#ekran-sohbet').classList.contains('gizli')) {
      ekranGoster('ana');
      S.sohbet = null;
      yukleAna();
      return true;
    }
    return false;
  };

  // ------------------------------------------------------------------ açılış
  function girisEkrani(r) {
    ekranGoster('giris');
    if (r && r.kurulu) {
      var btn = document.querySelector('#giris-sekme button[data-sekme=mevcut]');
      if (btn) btn.click();
      if (r.kullanici) $('#m-kullanici').value = r.kullanici;
    }
  }

  function acilis() {
    cagir('durum').then(function (r) {
      S.oto = !!(r && r.oto);
      if (r && r.acik) {
        girisSonrasi(r);
        return;
      }
      // Uygulama kapandığında oturum korunur: saklanan anahtarla sessiz giriş
      if (r && r.kurulu && r.oto) {
        cagir('otoGiris').then(function (r2) {
          if (r2 && r2.ok) girisSonrasi(r2);
          else girisEkrani(r);
        });
        return;
      }
      girisEkrani(r);
    });
    // arama durumu geri yüklemesi
    cagir('aramaDurum').then(function (r) {
      if (r && r.arama && r.arama.durum && r.arama.durum !== 'yok') aramaCiz(r.arama);
    });
    // hafif döngü: ana ekranda listeleri tazele
    setInterval(function () {
      if (!$('#ekran-ana').classList.contains('gizli') && S.hazir) {
        cagir('kisiler').then(function (r) {
          if (!r || !r.liste) return;
          S.kisiler = r.liste;
          S.esler = r.esler || S.esler;
          S.cevrimici = r.cevrimici || S.cevrimici;
          cizUst();
        });
      }
      if (S.arama && S.arama.durum === 'bagli') {
        S.arama.sure = (S.arama.sure || 0) + 1;
        var d = ('0' + Math.floor(S.arama.sure / 60)).slice(-2) + ':' +
          ('0' + (S.arama.sure % 60)).slice(-2);
        $('#arama-durum').textContent = d;
      }
    }, 4000);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', acilis);
  } else {
    acilis();
  }
})();
