package dev.obrix.messages;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private ListView list;
    private TextView idView, logView, emptyView;
    private Button tabChats, tabNear, tabNet;
    private ItemAdapter adapter;
    private WifiManager.MulticastLock lock;
    private final List<Item> items = new ArrayList<>();
    private int tab = 0; // 0 sohbetler, 1 yakın ağ, 2 internet

    private static class Item {
        String key, title, sub, peerId;
        boolean online;
        long ts;
    }

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Id.init(this);
        Store.init(this);
        if (!Id.hasAccount()) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.vertical(Ui.BG_TOP, Ui.BG_BOT));

        // başlık
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.header(this));
        head.setPadding(dp(20), dp(26), dp(20), dp(18));
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Obrix Messages");
        title.setTextSize(22);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        names.addView(title);
        idView = new TextView(this);
        idView.setTextSize(11);
        idView.setTextColor(0xFF9FB0D0);
        names.addView(idView);
        headRow.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button my = new Button(this);
        my.setText("Hesabım");
        my.setAllCaps(false);
        my.setTextSize(12);
        my.setTextColor(0xFFDCE6FF);
        my.setBackground(Ui.chip(this, false));
        my.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showAccount(); } });
        headRow.addView(my, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)));
        head.addView(headRow);

        // sekmeler
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(14), 0, 0);
        tabChats = chipButton("Sohbetler", 0);
        tabNear = chipButton("Yakın ağ", 1);
        tabNet = chipButton("İnternet", 2);
        tabs.addView(tabChats, weight());
        tabs.addView(tabNear, weight());
        tabs.addView(tabNet, weight());
        head.addView(tabs);
        root.addView(head);

        // kişi ekle
        Button add = new Button(this);
        add.setText("+  Kişi ekle (kısa kimlik)");
        add.setAllCaps(false);
        add.setTextSize(13);
        add.setTextColor(Ui.ACCENT);
        add.setBackgroundColor(0x00000000);
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { addContact(); } });
        root.addView(add);

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(0);
        list.setBackgroundColor(0x00000000);
        list.setPadding(dp(10), 0, dp(10), dp(6));
        list.setClipToPadding(false);
        adapter = new ItemAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        emptyView = new TextView(this);
        emptyView.setText("Henüz sohbet yok.\nKişi ekle ya da aynı ağdaki bir cihazın görünmesini bekle.");
        emptyView.setTextColor(Ui.MUTED);
        emptyView.setTextSize(13);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView);

        logView = new TextView(this);
        logView.setTextSize(9);
        logView.setTextColor(Ui.MUTED);
        logView.setPadding(dp(14), 0, dp(14), dp(6));
        root.addView(logView);

        setContentView(root);

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            lock = wm.createMulticastLock("obrix");
            lock.setReferenceCounted(true);
            lock.acquire();
        } catch (Exception e) {}

        Net.start(this);
        Relay.start(this);
        refreshTabs();
        h.post(tick);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, dp(36), 1f);
    }

    private Button chipButton(String text, final int which) {
        Button bt = new Button(this);
        bt.setText(text);
        bt.setAllCaps(false);
        bt.setTextSize(12);
        bt.setTextColor(0xFFFFFFFF);
        bt.setPadding(0, 0, 0, 0);
        bt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tab = which; refreshTabs(); rebuild(); adapter.notifyDataSetChanged(); }
        });
        return bt;
    }

    private void refreshTabs() {
        tabChats.setBackground(Ui.chip(this, tab == 0));
        tabNear.setBackground(Ui.chip(this, tab == 1));
        tabNet.setBackground(Ui.chip(this, tab == 2));
        idView.setText("Kimliğim: " + Id.pubId + "  ·  tüm mesajlar yalnız bu cihazda");
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            rebuild();
            adapter.notifyDataSetChanged();
            logView.setText(tab == 1 ? Net.logLine() : Relay.logLine());
            h.postDelayed(this, 1200);
        }
    };

    private void rebuild() {
        items.clear();
        Set<String> seen = new HashSet<>();

        if (tab == 0) {
            // kalıcı geçmiş: uygulama kapansa da duran sohbetler
            for (Object[] c : Store.conversations()) {
                String key = (String) c[0];
                Item it = new Item();
                it.key = key;
                it.ts = (Long) c[2];
                if (key.startsWith("net:")) {
                    String pid = key.substring(4);
                    it.peerId = pid;
                    String n = Store.contactNick(pid);
                    it.title = (n == null || n.length() == 0) ? pid : n;
                    it.sub = (String) c[1];
                    it.online = true;
                } else {
                    String n = Store.peerNick(key);
                    it.title = (n == null || n.length() == 0) ? U.niceFp(key) : n;
                    it.sub = c[1] + "  ·  yakın ağ";
                    Net.Peer p = Net.peer(key);
                    it.online = p != null && p.out != null;
                }
                if (it.sub == null || it.sub.length() == 0) it.sub = "—";
                items.add(it);
                seen.add(key);
            }
            // henüz mesajı olmayan kişiler
            for (String[] c : Store.contacts()) {
                String key = "net:" + c[0];
                if (seen.contains(key)) continue;
                Item it = new Item();
                it.key = key;
                it.peerId = c[0];
                it.title = (c[1] == null || c[1].length() == 0) ? c[0] : c[1];
                it.sub = "yeni sohbet · internet";
                it.online = true;
                items.add(it);
            }
        } else if (tab == 1) {
            for (Net.Peer p : Net.snapshot()) {
                Item it = new Item();
                it.key = p.fp;
                it.title = p.nick;
                it.sub = U.niceFp(p.fp) + "  ·  " + p.ip;
                it.online = p.out != null;
                items.add(it);
            }
        } else {
            for (String[] c : Store.contacts()) {
                Item it = new Item();
                it.key = "net:" + c[0];
                it.peerId = c[0];
                it.title = (c[1] == null || c[1].length() == 0) ? c[0] : c[1];
                it.sub = c[0] + "  ·  internet";
                it.online = true;
                items.add(it);
            }
        }
        emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void addContact() {
        final EditText e = new EditText(this);
        e.setHint("Kısa kimlik, ör. K3F92-QW7XZ");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(14)});
        new AlertDialog.Builder(this)
                .setTitle("Kişi ekle")
                .setMessage("Arkadaşının uygulamadaki kısa kimliğini yaz. Açık anahtarı internet "
                        + "aktarıcısından alınır; mesajlar uçtan uca şifreli kalır.")
                .setView(e)
                .setPositiveButton("Ekle", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String id = Id.topicId(e.getText().toString());
                        if (id.length() != 10) {
                            toast("Kimlik 10 karakter olmalı (XXXXX-XXXXX).");
                            return;
                        }
                        final String fid = id;
                        new Thread(new Runnable() {
                            public void run() {
                                String k = Relay.fetchKey(fid);
                                final boolean ok = k != null;
                                runOnUiThread(new Runnable() {
                                    public void run() {
                                        if (ok) {
                                            tab = 0; refreshTabs(); rebuild(); adapter.notifyDataSetChanged();
                                            toast("Kişi eklendi.");
                                        } else {
                                            toast("Kimlik bulunamadı. Karşı taraf uygulamayı bir kez açmış olmalı.");
                                        }
                                    }
                                });
                            }
                        }, "obx-add").start();
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void showAccount() {
        String msg = "Görünen ad: " + Id.nick()
                + (Id.handle().length() > 0 ? "  (@" + Id.handle() + ")" : "")
                + "\n\nKısa kimliğin:\n" + Id.pubId
                + "\n\nCihaz anahtarı parmak izi:\n" + U.niceFp(Id.fp)
                + "\n\nİnternet aktarıcısı:\n" + Relay.base()
                + "\n\nYedek kod (gizli tut):\n" + Id.exportCode();
        new AlertDialog.Builder(this)
                .setTitle("Hesabım")
                .setMessage(msg)
                .setPositiveButton("Kapat", null)
                .setNeutralButton("Kimliği kopyala", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { U.copy(MainActivity.this, Id.pubId); }
                })
                .setNegativeButton("Yedeği kopyala", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { U.copy(MainActivity.this, Id.exportCode()); }
                })
                .show();
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        h.removeCallbacks(tick);
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }

    private String when(long ts) {
        if (ts <= 0) return "";
        long now = System.currentTimeMillis();
        if (now - ts < 24L * 3600 * 1000) return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(ts));
        return new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(ts));
    }

    private class ItemAdapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View cv, ViewGroup parent) {
            final Item it = items.get(i);
            LinearLayout outer = new LinearLayout(MainActivity.this);
            outer.setOrientation(LinearLayout.VERTICAL);
            outer.setPadding(0, 0, 0, dp(8));

            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Ui.card(MainActivity.this));
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            outer.addView(card, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // avatar
            TextView av = new TextView(MainActivity.this);
            String ini = (it.title == null || it.title.length() == 0) ? "?"
                    : it.title.substring(0, 1).toUpperCase(Locale.getDefault());
            av.setText(ini);
            av.setTextSize(16);
            av.setTextColor(0xFFFFFFFF);
            av.setGravity(Gravity.CENTER);
            av.setBackground(Ui.diagonal(0xFF3E6DF2, 0xFF7B5CFA));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(40), dp(40));
            ap.rightMargin = dp(12);
            card.addView(av, ap);

            LinearLayout mid = new LinearLayout(MainActivity.this);
            mid.setOrientation(LinearLayout.VERTICAL);

            LinearLayout line1 = new LinearLayout(MainActivity.this);
            line1.setOrientation(LinearLayout.HORIZONTAL);
            TextView t1 = new TextView(MainActivity.this);
            t1.setText(it.title);
            t1.setTextSize(15);
            t1.setTextColor(Ui.INK);
            t1.setTypeface(null, android.graphics.Typeface.BOLD);
            t1.setMaxLines(1);
            t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line1.addView(t1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (it.ts > 0) {
                TextView tm = new TextView(MainActivity.this);
                tm.setText(when(it.ts));
                tm.setTextSize(10);
                tm.setTextColor(Ui.MUTED);
                line1.addView(tm);
            }
            mid.addView(line1);

            LinearLayout line2 = new LinearLayout(MainActivity.this);
            line2.setOrientation(LinearLayout.HORIZONTAL);
            TextView t2 = new TextView(MainActivity.this);
            t2.setText(it.sub);
            t2.setTextSize(12);
            t2.setTextColor(Ui.MUTED);
            t2.setMaxLines(1);
            t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line2.addView(t2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView dot = new TextView(MainActivity.this);
            dot.setText(it.online ? "●" : "○");
            dot.setTextSize(10);
            dot.setTextColor(it.online ? 0xFF17A673 : 0xFFB9C2D6);
            line2.addView(dot);
            mid.addView(line2);

            card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i2 = new Intent(MainActivity.this, ChatActivity.class);
                    i2.putExtra("key", it.key);
                    i2.putExtra("nick", it.title);
                    if (it.peerId != null) i2.putExtra("peerId", it.peerId);
                    startActivity(i2);
                }
            });
            return outer;
        }
    }
}
