package dev.obrix.messages;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ChatActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private String key = "", nick = "", peerId = null;
    private ListView list;
    private EditText input;
    private MsgAdapter adapter;
    private final List<Object[]> data = new ArrayList<>();
    private String signature = "";

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Id.init(this);
        Store.init(this);
        if (b != null) {
            key = b.getString("key", ""); nick = b.getString("nick", ""); peerId = b.getString("peerId");
        } else {
            key = getIntent().getStringExtra("key");
            nick = getIntent().getStringExtra("nick");
            peerId = getIntent().getStringExtra("peerId");
        }
        if (key == null) key = "";
        if (nick == null) nick = "";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.vertical(Ui.BG_TOP, Ui.BG_BOT));

        // ---- başlık
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(Ui.header(this));
        header.setPadding(dp(18), dp(20), dp(18), dp(16));
        TextView t1 = new TextView(this);
        t1.setText(nick);
        t1.setTextSize(18);
        t1.setTextColor(0xFFFFFFFF);
        t1.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText((peerId != null ? "internet  ·  " + peerId : "yakın ağ  ·  " + U.niceFp(key))
                + "  ·  uçtan uca şifreli");
        t2.setTextSize(10);
        t2.setTextColor(0xFF9FB0D0);
        header.addView(t2);
        TextView legend = new TextView(this);
        legend.setText("✓ aktarıcıya ulaştı   ✓✓ karşı taraf açtı   ⚠ gönderilemedi");
        legend.setTextSize(9);
        legend.setTextColor(0xFF7C8CA8);
        legend.setPadding(0, dp(4), 0, 0);
        header.addView(legend);
        root.addView(header);

        // ---- mesajlar
        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(0);
        list.setBackgroundColor(0x00000000);
        adapter = new MsgAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- alt satır
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(12));
        row.setBackgroundColor(0xFFFFFFFF);

        Button attach = new Button(this);
        attach.setText("📎");
        attach.setTextSize(18);
        attach.setBackgroundColor(0x00000000);
        attach.setPadding(0, 0, 0, 0);
        attach.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile(); }
        });
        row.addView(attach, new LinearLayout.LayoutParams(dp(46), dp(46)));

        input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setHint("Mesaj yaz…");
        input.setMaxLines(4);
        input.setBackground(Ui.card(this));
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button send = new Button(this);
        send.setText("Gönder");
        send.setAllCaps(false);
        send.setTextColor(0xFFFFFFFF);
        send.setBackground(Ui.diagonal(Ui.ACCENT, Ui.ACCENT2));
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doSend(); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        sp.leftMargin = dp(8);
        row.addView(send, sp);
        root.addView(row);

        setContentView(root);
        h.post(tick);
    }

    private void doSend() {
        final String body = input.getText().toString().trim();
        if (body.length() == 0) return;
        input.setText("");
        // ntfy.sh tek mesaj sınırı 4 KB; uzun metni parçalara böl (her parça ayrı balon)
        if (body.length() > 900) {
            int i = 0;
            while (i < body.length()) {
                int end = Math.min(body.length(), i + 900);
                if (end < body.length()) {
                    int cut = body.lastIndexOf(' ', end);
                    if (cut > i + 300) end = cut;
                }
                sendOne(body.substring(i, end).trim());
                i = end;
            }
        } else {
            sendOne(body);
        }
    }

    private void sendOne(final String body) {
        final String id = UUID.randomUUID().toString();
        Store.addMsg(id, key, 1, body, 0);
        reload(true);
        final String pid = peerId;
        new Thread(new Runnable() {
            public void run() {
                boolean ok = pid != null ? Relay.send(pid, id, body) : Net.send(key, id, body);
                Store.setState(id, ok ? 1 : 3);
            }
        }, "obx-send").start();
    }

    // ---- dosya gönderme ----
    private void pickFile() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Dosya seç"), 1001);
        } catch (Exception e) {
            toast("Dosya seçici açılamadı");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 1001 || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String name = queryName(uri);
        byte[] bytes = null;
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > Relay.MAX_FILE) { in.close(); toast("Dosya çok büyük (en fazla ~1,9 MB)"); return; }
                bo.write(buf, 0, n);
            }
            in.close();
            bytes = bo.toByteArray();
        } catch (Exception e) {
            toast("Dosya okunamadı");
            return;
        }
        if (bytes == null || bytes.length == 0) { toast("Boş dosya"); return; }
        sendFile(name, bytes);
    }

    private void sendFile(String name, byte[] bytes) {
        final String id = UUID.randomUUID().toString();
        String label = name + " · " + Ui.human(bytes.length);
        Store.addMsg(id, key, 1, label, 0, 1, null, name);
        reload(true);
        final String pid = peerId;
        final String fname = name;
        final byte[] payload = bytes;
        final String mid = id;
        toast("Gönderiliyor: " + fname);
        new Thread(new Runnable() {
            public void run() {
                boolean ok = pid != null ? Relay.sendFile(pid, mid, fname, payload)
                        : Net.sendFile(key, mid, fname, payload);
                Store.setState(mid, ok ? 1 : 3);
            }
        }, "obx-file").start();
    }

    private String queryName(Uri uri) {
        String name = "dosya";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception e) {}
        if (name == null || name.length() == 0) name = "dosya";
        return name;
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            reload(false);
            h.postDelayed(this, 800);
        }
    };

    private void reload(boolean force) {
        List<Object[]> m = Store.msgs(key);
        StringBuilder sb = new StringBuilder();
        for (Object[] r : m) sb.append(r[0]).append(r[4]).append(';');
        String sig = m.size() + "|" + sb.toString();
        if (!force && sig.equals(signature)) return;
        boolean atBottom = list.getLastVisiblePosition() >= data.size() - 1;
        signature = sig;
        data.clear();
        data.addAll(m);
        adapter.notifyDataSetChanged();
        if (atBottom || force) list.setSelection(data.size() - 1);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("key", key);
        b.putString("nick", nick);
        b.putString("peerId", peerId);
    }

    @Override protected void onDestroy() {
        h.removeCallbacks(tick);
        super.onDestroy();
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void showFileInfo(String path, String fname) {
        final String p = path;
        new AlertDialog.Builder(this)
                .setTitle(fname == null ? "Dosya" : fname)
                .setMessage(path == null ? "Dosya kaydedilemedi (yalnız sohbet kaydı var)."
                        : ("Kayıt yeri:\n" + path + (android.os.Build.VERSION.SDK_INT >= 29
                        ? "\n\nİndirilenler/Obrix klasörüne de kopyalandı." : "")))
                .setPositiveButton("Kapat", null)
                .setNeutralButton("Yolu kopyala", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (p != null) U.copy(ChatActivity.this, p);
                    }
                })
                .show();
    }

    private class MsgAdapter extends BaseAdapter {
        public int getCount() { return data.size(); }
        public Object getItem(int i) { return data.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View cv, ViewGroup parent) {
            Object[] r = data.get(i);
            int dir = (Integer) r[1];
            int state = (Integer) r[4];
            int kind = (Integer) r[5];
            String body = (String) r[2];
            final String path = (String) r[6];
            final String fname = (String) r[7];

            LinearLayout wrap = new LinearLayout(ChatActivity.this);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(dir == 1 ? Gravity.END : Gravity.START);
            wrap.setPadding(dp(10), dp(3), dp(10), dp(3));

            LinearLayout bubble = new LinearLayout(ChatActivity.this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setBackground(Ui.bubble(ChatActivity.this, dir == 1, false));
            bubble.setPadding(dp(13), dp(9), dp(13), dp(7));

            TextView tv = new TextView(ChatActivity.this);
            tv.setTextSize(15);
            tv.setTextColor(Ui.INK);
            tv.setText(body == null ? "" : body);
            bubble.addView(tv);

            if (kind == 1 && path != null) {
                android.graphics.Bitmap bm = tryLoadImage(path);
                if (bm != null) {
                    ImageView iv = new ImageView(ChatActivity.this);
                    iv.setImageBitmap(bm);
                    iv.setAdjustViewBounds(true);
                    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    ip.topMargin = dp(6);
                    bubble.addView(iv, ip);
                } else {
                    TextView fl = new TextView(ChatActivity.this);
                    fl.setText("📎 dokun → kayıt yeri");
                    fl.setTextSize(11);
                    fl.setTextColor(Ui.ACCENT);
                    bubble.addView(fl);
                }
            } else if (kind == 1) {
                TextView fl = new TextView(ChatActivity.this);
                fl.setText("📎 aktarım bekliyor…");
                fl.setTextSize(11);
                fl.setTextColor(Ui.MUTED);
                bubble.addView(fl);
            }

            if (dir == 1) {
                TextView tk = new TextView(ChatActivity.this);
                tk.setText(Ui.tick(state));
                tk.setTextSize(11);
                tk.setTextColor(Ui.tickColor(state));
                tk.setGravity(Gravity.END);
                bubble.addView(tk);
            }

            bubble.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (fname != null) showFileInfo(path, fname);
                }
            });
            wrap.addView(bubble);
            return wrap;
        }
    }

    private android.graphics.Bitmap tryLoadImage(String path) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0) return null;
            int scale = 1;
            while (o.outWidth / scale > 640) scale *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = scale;
            return BitmapFactory.decodeFile(path, o);
        } catch (Exception e) {
            return null;
        }
    }
}
