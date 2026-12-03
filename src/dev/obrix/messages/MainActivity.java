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
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private ListView list;
    private TextView idView, logView;
    private Button tabNear, tabNet;
    private ItemAdapter adapter;
    private WifiManager.MulticastLock lock;
    private final List<Item> items = new ArrayList<>();
    private int tab = 0; // 0 yakın, 1 internet

    private static class Item {
        String key, title, sub, peerId;
        boolean online;
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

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
        root.setPadding(dp(16), dp(18), dp(16), dp(8));

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(Id.nick());
        title.setTextSize(22);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        names.addView(title);
        idView = new TextView(this);
        idView.setTextSize(12);
        idView.setAlpha(0.65f);
        names.addView(idView);
        headRow.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button my = new Button(this);
        my.setText("Hesabım");
        my.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showAccount(); } });
        headRow.addView(my);
        root.addView(headRow);

        LinearLayout tabRow = new LinearLayout(this);
        tabNear = new Button(this);
        tabNear.setText("Yakın ağ");
        tabNet = new Button(this);
        tabNet.setText("İnternet");
        tabNear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = 0; refreshTabs(); } });
        tabNet.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = 1; refreshTabs(); } });
        tabRow.addView(tabNear, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabRow.addView(tabNet, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(tabRow);

        Button add = new Button(this);
        add.setText("+ Kişi ekle (kısa kimlik ile)");
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { addContact(); } });
        root.addView(add);

        list = new ListView(this);
        adapter = new ItemAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        logView = new TextView(this);
        logView.setTextSize(9);
        logView.setAlpha(0.45f);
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

    private void refreshTabs() {
        tabNear.setAlpha(tab == 0 ? 1f : 0.5f);
        tabNet.setAlpha(tab == 1 ? 1f : 0.5f);
        idView.setText("Kimliğim: " + Id.pubId);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            rebuild();
            adapter.notifyDataSetChanged();
            logView.setText(tab == 0 ? Net.logLine() : Relay.logLine());
            h.postDelayed(this, 1200);
        }
    };

    private void rebuild() {
        items.clear();
        if (tab == 0) {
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
                it.sub = c[0].substring(0, Math.min(5, c[0].length())) + "-"
                        + (c[0].length() > 5 ? c[0].substring(5) : "") + "  ·  internet";
                it.online = true;
                items.add(it);
            }
        }
    }

    private void addContact() {
        final EditText e = new EditText(this);
        e.setHint("Kısa kimlik, ör. K3F92-QW7XZ");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(14)});
        new AlertDialog.Builder(this)
                .setTitle("Kişi ekle")
                .setMessage("Arkadaşının uygulamadaki kısa kimliğini yaz. Açık anahtarı internet "
                        + "aktarıcısından alınır; içerik yine uçtan uca şifreli kalır.")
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
                                            tab = 1; refreshTabs(); rebuild(); adapter.notifyDataSetChanged();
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

    private class ItemAdapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View cv, ViewGroup parent) {
            final Item it = items.get(i);
            LinearLayout ll = new LinearLayout(MainActivity.this);
            ll.setOrientation(LinearLayout.VERTICAL);
            ll.setPadding(0, dp(10), 0, dp(10));

            TextView t1 = new TextView(MainActivity.this);
            t1.setText(it.title + (it.online ? "  ●" : "  ○"));
            t1.setTextSize(16);
            ll.addView(t1);

            TextView t2 = new TextView(MainActivity.this);
            t2.setText(it.sub);
            t2.setTextSize(11);
            t2.setAlpha(0.6f);
            ll.addView(t2);

            ll.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent it2 = new Intent(MainActivity.this, ChatActivity.class);
                    it2.putExtra("key", it.key);
                    it2.putExtra("nick", it.title);
                    if (it.peerId != null) it2.putExtra("peerId", it.peerId);
                    startActivity(it2);
                }
            });
            return ll;
        }
    }
}
