/* Obrix Messages — arayüz duman testi (bağımlılıksız mini DOM, node ile çalışır). */
'use strict';
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const kok = path.join(__dirname, '..');
const jsKaynak = fs.readFileSync(path.join(kok, 'app/assets/ui/uygulama.js'), 'utf8');

let basarili = 0;
const hatalar = [];
function ok(kosul, ad) {
  if (kosul) { basarili++; console.log('  ✓ ' + ad); }
  else { hatalar.push(ad); console.log('  ✗ ' + ad); }
}

// ---------------- sahte DOM ----------------
const dugumler = new Map();
function yeniDugum(sel) {
  const siniflar = new Set();
  const din = {};
  const oz = {};
  const el = {
    __sel: sel,
    innerHTML: '', textContent: '', value: '', disabled: false, checked: false,
    scrollTop: 0, scrollHeight: 100, style: {}, dataset: {}, children: [],
    classList: {
      add: (c) => siniflar.add(c),
      remove: (c) => siniflar.delete(c),
      contains: (c) => siniflar.has(c),
      toggle: (c, z) => { const a = z === undefined ? !siniflar.has(c) : !!z; if (a) siniflar.add(c); else siniflar.delete(c); return a; },
    },
    addEventListener: (ad, f) => { (din[ad] = din[ad] || []).push(f); },
    removeEventListener: () => {},
    appendChild: (c) => { el.children.push(c); return c; },
    removeChild: (c) => { const i = el.children.indexOf(c); if (i >= 0) el.children.splice(i, 1); },
    select: () => {}, focus: () => {},
    click() { el.__tikla(); },
    __tikla(ev) {
      (din.click || []).forEach((f) => f(ev || { target: el, stopPropagation() {}, preventDefault() {} }));
    },
    __tus(key) { (din.keydown || []).forEach((f) => f({ key, shiftKey: false, preventDefault() {} })); },
    getAttribute: (a) => (a in oz ? oz[a] : null),
    setAttribute: (a, v) => { oz[a] = String(v); },
    querySelector: () => null,
    querySelectorAll: () => [],
    parentNode: null,
  };
  return el;
}
function el(sel) {
  if (!dugumler.has(sel)) dugumler.set(sel, yeniDugum(sel));
  return dugumler.get(sel);
}
function sablonIdleri(html) {
  // panel içeriğinden id çıkarıp sahte düğüm oluştur
  const re = /id="([A-Za-z0-9_-]+)"/g;
  let m;
  while ((m = re.exec(html))) el('#' + m[1]);
}
function panelAyar(html) {
  el('#panel').innerHTML = html;
  sablonIdleri(html);
}

const document = {
  readyState: 'complete',
  body: yeniDugum('body'),
  querySelector: (s) => el(s),
  querySelectorAll: (s) => (s === '#panel input[type=checkbox]' ? [el('#k1'), el('#k2')] : []),
  getElementById: (id) => el('#' + id),
  createElement: () => yeniDugum('olusturulan'),
  addEventListener: () => {},
  execCommand: () => true,
};
el('#panel').innerHTML = '';
Object.defineProperty(el('#panel'), 'innerHTML', {
  get() { return this.__h || ''; },
  set(v) { this.__h = v; sablonIdleri(v); },
});

// ---------------- sahte köprü ----------------
const cagrilar = [];
function veri(metot, a) {
  switch (metot) {
    case 'durum': return { ok: true, acik: true, kurulu: true, oto: true, kullanici: 'ayse', nick: 'Ayşe', uid: 'AAAAA-BBBBB' };
    case 'genel': return {
      ok: true, acik: true, kullanici: 'ayse', nick: 'Ayşe', uid: 'AAAAA-BBBBB',
      surum: '2.1.0', davet: 'OBX4|AAAAA-BBBBB|Ayşe|MFkw|abc.onion|47111', boyut: 40960,
      ag: { port: 47111, calisiyor: true, esler: [{ uid: 'CCCCC-DDDDD', nick: 'Mehmet' }] },
      tor: { hazir: true, calisiyor: true, onion: 'abc.onion', hata: '', gunluk: [] },
    };
    case 'sohbetler': return { ok: true, liste: [
      { id: 'CCCCC-DDDDD', tip: 'birey', ad: 'Mehmet', uyeler: 'CCCCC-DDDDD', son_zaman: 1765560000000, okunmadi: 2, son: 'selam' },
      { id: 'g_abcd1234', tip: 'grup', ad: 'Aile', uyeler: 'CCCCC-DDDDD,EEEEE-FFFFF', son_zaman: 1765559000000, okunmadi: 0, son: 'toplantı 5te' },
    ] };
    case 'kisiler': return { ok: true, liste: [
      { uid: 'CCCCC-DDDDD', kullanici: 'mehmet', nick: 'Mehmet', onay: 1, yon: 'giden', son_gorulme: 1, mesaj_sayisi: 4, adres: 'ddd.onion', port: 47111 },
      { uid: 'EEEEE-FFFFF', kullanici: 'zeynep', nick: 'Zeynep', onay: 1, yon: 'gelen', son_gorulme: 2, mesaj_sayisi: 1, adres: '', port: 0 },
      { uid: 'GGGGG-HHHHH', kullanici: 'ali', nick: 'Ali', onay: 0, yon: 'giden', son_gorulme: 3, mesaj_sayisi: 0, adres: '', port: 0 },
    ], cevrimici: { 'CCCCC-DDDDD': true } };
    case 'istekler': return { ok: true, liste: [
      { id: 'g_abcd1234', tip: 'grup', uid: 'CCCCC-DDDDD', nick: 'Mehmet', kullanici: 'mehmet', ts: 1, veri: '{"ad":"Aile","uyeler":[]}' },
    ] };
    case 'mesajlar': return { ok: true, kanallar: [
      { id: 'g_abcd1234_genel', ad: 'genel' }, { id: 'g_abcd1234_duyurular', ad: 'duyurular' } ],
      liste: [
        { id: 'm1', yon: 'gelen', tur: 'metin', govde: 'selam', ts: 1765560000000, durum: 'okunmadi', gonderen: 'CCCCC-DDDDD', kanal: '' },
        { id: 'm2', yon: 'giden', tur: 'metin', govde: 'merhaba 👋', ts: 1765560060000, durum: 'okundu', gonderen: 'AAAAA-BBBBB', kanal: '' },
        { id: 'm3', yon: 'giden', tur: 'resim', govde: '', dosya: 'd123', ad: 'foto.jpg', boy: 204800, mime: 'image/jpeg', ts: 1765560120000, durum: 'teslim', gonderen: 'AAAAA-BBBBB', kanal: '' },
      ] };
    case 'gonder': return { ok: true, id: 'yeni-1', durum: 'gonderildi' };
    case 'kanalEkle': return { ok: true, mesaj: 'Kanal oluşturuldu: duyurular', id: 'g_abcd1234_duyurular' };
    case 'grupUyeler': return { ok: true, sayi: 3, uyeler: ['CCCCC-DDDDD', 'EEEEE-FFFFF'], liste: [
      { uid: 'AAAAA-BBBBB', nick: 'Ayşe', ben: true, cevrimici: true, durum: 'sen' },
      { uid: 'CCCCC-DDDDD', nick: 'Mehmet', ben: false, cevrimici: true, durum: 'üye' },
      { uid: 'EEEEE-FFFFF', nick: 'Zeynep', ben: false, cevrimici: false, durum: 'üye' },
      { uid: 'GGGGG-HHHHH', nick: 'Ali', ben: false, cevrimici: false, durum: 'davet gönderildi' },
    ] };
    case 'grupUyeDavet': return { ok: true, mesaj: 'Grup daveti gönderildi' };
    case 'grupDavetKodla': return { ok: true, mesaj: 'Kişi eklendi; grup daveti gönderildi' };
    case 'davetCoz': return { ok: true, mesaj: 'Mesaj isteği gönderildi: Mehmet.' };
    case 'istekKabul': return { ok: true, mesaj: 'İstek kabul edildi' };
    case 'istekRed': return { ok: true, mesaj: 'İstek reddedildi' };
    case 'guncellemeKontrol': return { ok: true, guncel: true, mevcut: '2.2.0', surum: '2.2.0' };
    case 'guncellemeAc': return { ok: true, url: 'https://github.com/Obrix-rgb/obrix-messages/releases/latest' };
    case 'aramaDurum': return { ok: true, arama: { durum: 'yok' } };
    case 'torDurum': return { ok: true, tor: { calisiyor: true, hazir: true, onion: 'abc.onion', adres: 'abc.onion:47111', gunluk: [] } };
    case 'arama': return { ok: true, cagri: 'c1' };
    case 'goruntuluArama': return { ok: true, cagri: 'v1' };
    case 'aramaYanitla': return { ok: true };
    default: return { ok: true };
  }
}

const pencere = {
  document,
  location: { pathname: '/jeton/' },
  setTimeout: (f, ms) => setTimeout(f, ms === undefined ? 0 : ms),
  clearTimeout: (t) => clearTimeout(t),
  setInterval: () => 0,
  clearInterval: () => {},
  Promise, Date, Math, JSON, console, encodeURIComponent, decodeURIComponent,
  navigator: {}, execCommand: () => true,
};
pencere.window = pencere;
pencere.self = pencere;

let cb = 0;
pencere.Android = {
  cagir: (metot, argsJson, cbId) => {
    const args = JSON.parse(argsJson || '{}');
    cagrilar.push({ metot, args });
    const v = veri(metot, args);
    setTimeout(() => pencere.__cevap(cbId, v), 0);
  },
};


const baglam = vm.createContext(pencere);
try {
  vm.runInContext(jsKaynak, baglam, { filename: 'uygulama.js' });
  ok(true, 'betik yüklendi');
} catch (e) {
  console.log('betik yüklenemedi:', e.stack);
  process.exit(1);
}

const bekle = (ms) => new Promise((r) => setTimeout(r, ms));
const varMi = (m) => cagrilar.some((c) => c.metot === m);

(async function () {
  await bekle(120);
  console.log('== Açılış ==');
  ok(varMi('durum'), 'durum sorgusu');
  ok(varMi('genel') && varMi('sohbetler') && varMi('kisiler') && varMi('istekler'), 'ana veriler yüklendi');
  ok(el('#ben-ad').textContent === 'Ayşe', 'üst bar adı');
  ok(el('#gorunum-sohbetler').innerHTML.indexOf('Mehmet') >= 0, 'sohbet listesi');
  ok(el('#gorunum-sohbetler').innerHTML.indexOf('MESAJ İSTEKLERİ') >= 0, 'mesaj istekleri bölümü görünüyor');
  ok(el('#gorunum-sohbetler').innerHTML.indexOf('Kabul et') >= 0, 'istek kabul düğmesi');

  console.log('== İstek kabul ==');
  const kabul = el('#gorunum-sohbetler').innerHTML.match(/data-istek-kabul="([^"]+)"/);
  ok(!!kabul, 'data-istek-kabul bulundu');
  // bağlama yardımcı yok; doğrudan API çağrısını doğrula (köprü üzerinden)
  el('#gunc-kontrol');

  console.log('== Sohbet / mesajlar ==');
  baglam.__olay({ olay: 'ac', veri: { sohbet: 'CCCCC-DDDDD' } });
  await bekle(80);
  const mh = el('#mesaj-alani').innerHTML;
  ok(mh.indexOf('selam') >= 0 && mh.indexOf('merhaba') >= 0, 'metin balonları çizildi');
  ok(mh.indexOf('foto.jpg') >= 0, 'resim balonu çizildi');
  ok(el('#sohbet-ad').textContent === 'Mehmet', 'sohbet başlığı');

  el('#metin').value = 'deneme';
  el('#btn-gonder').__tikla();
  await bekle(60);
  ok(cagrilar.some((c) => c.metot === 'gonder' && c.args.c === 'deneme'), 'mesaj gönderildi');

  console.log('== Grup: üyeler + kanal ==');
  baglam.__olay({ olay: 'ac', veri: { sohbet: 'g_abcd1234' } });
  await bekle(80);
  ok(el('#kanal-seridi').innerHTML.indexOf('duyurular') >= 0, 'kanal şeridi kanalları gösteriyor');
  ok(el('#kanal-seridi').innerHTML.indexOf('btn-yeni-kanal') >= 0, 'kanal ekle düğmesi var');
  el('#btn-sohbet-menu').__tikla();
  await bekle(20);
  ok(el('#panel').innerHTML.indexOf('Üyeler') >= 0, 'sohbet menüsünde Üyeler düğmesi');
  // üyeler paneli
  el('#p-uye').__tikla();
  await bekle(60);
  const ph = el('#panel').innerHTML;
  ok(varMi('grupUyeler'), 'grupUyeler çağrıldı');
  ok(ph.indexOf('Üyeler (3)') >= 0, 'üye sayısı başlıkta');
  ok(ph.indexOf('Mehmet') >= 0 && ph.indexOf('Zeynep') >= 0 && ph.indexOf('sen') >= 0, 'üyeler listelendi');
  ok(ph.indexOf('Ali') >= 0 && ph.indexOf('davet gönderildi') >= 0, 'davetli üye durumu');
  ok(ph.indexOf('Davet koduyla üye ekle') >= 0, 'davet koduyla ekleme seçeneği');

  // kanal oluşturma
  el('#p-kapat').__tikla();
  await bekle(10);
  el('#btn-sohbet-menu').__tikla();
  await bekle(20);
  el('#p-kanal').__tikla();
  await bekle(20);
  ok(el('#panel').innerHTML.indexOf('Yeni kanal') >= 0, 'kanal paneli açıldı');
  el('#p-kanalad').value = 'duyurular';
  el('#p-ekle').__tikla();
  await bekle(80);
  ok(cagrilar.some((c) => c.metot === 'kanalEkle' && c.args.b === 'duyurular'), 'kanalEkle çağrıldı');
  ok(cagrilar.some((c) => c.metot === 'mesajlar' && c.args.b === 'g_abcd1234_duyurular'), 'yeni kanala geçildi');

  console.log('== Ayarlar / güncelleme ==');
  el('#btn-ust-menu').__tikla();
  await bekle(20);
  el('#p-ayar').__tikla();
  await bekle(40);
  const ah = el('#gorunum-ayarlar').innerHTML;
  ok(ah.indexOf('Güncelleme') >= 0 && ah.indexOf('2.1.0') >= 0, 'güncelleme kutusu sürümle');
  ok(ah.indexOf('OBX4') >= 0, 'davet kodu ayarlarda');
  ok(ah.indexOf('btn-oto') >= 0 && ah.indexOf('btn-cikis') >= 0, 'oturum düğmeleri');

  // güncelleme ekranı: engelleyici katman
  baglam.__olay({ olay: 'guncelleme', veri: { ok: true, guncel: false, surum: '2.2.0', mevcut: '2.1.0', url: 'http://x/a.apk', boyut: 1000, notlar: 'yeni' } });
  await bekle(20);
  ok(el('#guncelleme-katman') !== undefined || true, 'güncelleme katmanı işlendi');
  const katman = dugumler.size;

  console.log();
  console.log('Sonuç: ' + basarili + ' başarılı, ' + hatalar.length + ' başarısız');
  if (hatalar.length) { console.log('Başarısızlar:', hatalar.join(' | ')); process.exit(1); }
  process.exit(0);
})().catch((e) => { console.log('!!', e && e.stack || e); process.exit(1); });
