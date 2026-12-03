package dev.obrix.messages;

import android.app.Activity;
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

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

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

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(10));
        TextView t1 = new TextView(this);
        t1.setText(nick);
        t1.setTextSize(18);
        t1.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(t1);
        TextView t2 = new TextView(this);
        t2.setText(peerId != null ? ("internet  ·  " + peerId) : ("yakın ağ  ·  " + U.niceFp(key)));
        t2.setTextSize(10);
        t2.setAlpha(0.6f);
        header.addView(t2);
        root.addView(header);

        list = new ListView(this);
        adapter = new MsgAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(10), dp(6), dp(10), dp(10));
        input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint("Mesaj yaz…");
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button send = new Button(this);
        send.setText("Gönder");
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doSend(); }
        });
        row.addView(send);
        root.addView(row);

        setContentView(root);
        h.post(tick);
    }

    private void doSend() {
        final String body = input.getText().toString().trim();
        if (body.length() == 0) return;
        input.setText("");
        final String id = UUID.randomUUID().toString();
        Store.addMsg(id, key, 1, body, 0);
        reload(true);
        final String pid = peerId;
        new Thread(new Runnable() {
            public void run() {
                boolean ok;
                if (pid != null) ok = Relay.send(pid, id, body);
                else ok = Net.send(key, id, body);
                Store.setState(id, ok ? 1 : 3);
            }
        }, "obx-send").start();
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

    private class MsgAdapter extends BaseAdapter {
        public int getCount() { return data.size(); }
        public Object getItem(int i) { return data.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View cv, ViewGroup parent) {
            Object[] r = data.get(i);
            int dir = (Integer) r[1];
            int state = (Integer) r[4];
            String body = (String) r[2];

            LinearLayout wrap = new LinearLayout(ChatActivity.this);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(dir == 1 ? Gravity.END : Gravity.START);
            wrap.setPadding(dp(8), dp(3), dp(8), dp(3));

            TextView tv = new TextView(ChatActivity.this);
            String mark = "";
            if (dir == 1) mark = state == 0 ? "  ⏳" : (state == 1 ? "  ✓" : (state == 2 ? "  ✓✓" : "  ⚠"));
            tv.setText(body + mark);
            tv.setTextSize(15);
            tv.setPadding(dp(12), dp(8), dp(12), dp(8));
            tv.setTextColor(dir == 1 ? 0xFF0B3D2E : 0xFF111111);
            tv.setBackgroundColor(dir == 1 ? 0xFFD7F5E6 : 0xFFF1F1F1);
            wrap.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return wrap;
        }
    }
}
