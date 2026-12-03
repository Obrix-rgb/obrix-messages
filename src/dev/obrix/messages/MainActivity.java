package dev.obrix.messages;

import android.app.Activity;
import android.content.Context;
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

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private ListView list;
    private TextView logView, fpView;
    private EditText nickIn;
    private PeersAdapter adapter;
    private WifiManager.MulticastLock lock;
    private List<Net.Peer> current = new ArrayList<>();

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Id.init(this);
        Store.init(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(8));

        TextView title = new TextView(this);
        title.setText("Obrix Messages");
        title.setTextSize(28);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Sunucu yok · mesajlar yalnızca cihazda saklanır · uçtan uca şifreli");
        sub.setTextSize(11);
        sub.setAlpha(0.6f);
        root.addView(sub);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(14), 0, 0);
        nickIn = new EditText(this);
        nickIn.setInputType(InputType.TYPE_CLASS_TEXT);
        nickIn.setHint("Görünen ad");
        nickIn.setText(Id.nick());
        row.addView(nickIn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button save = new Button(this);
        save.setText("Kaydet");
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = nickIn.getText().toString().trim();
                if (n.length() > 0) { Id.nick(n); refreshInfo(); }
            }
        });
        row.addView(save);
        root.addView(row);

        fpView = new TextView(this);
        fpView.setTextSize(11);
        fpView.setAlpha(0.75f);
        fpView.setPadding(0, dp(8), 0, dp(12));
        root.addView(fpView);

        TextView sec = new TextView(this);
        sec.setText("YAKINDAKİ CİHAZLAR");
        sec.setTextSize(11);
        sec.setAlpha(0.6f);
        sec.setPadding(dp(4), 0, 0, dp(6));
        root.addView(sec);

        list = new ListView(this);
        adapter = new PeersAdapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        logView = new TextView(this);
        logView.setTextSize(9);
        logView.setAlpha(0.45f);
        logView.setPadding(0, dp(6), 0, 0);
        root.addView(logView);

        setContentView(root);

        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            lock = wm.createMulticastLock("yanki");
            lock.setReferenceCounted(true);
            lock.acquire();
        } catch (Exception e) {}

        Net.start(this);
        h.post(tick);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            List<Net.Peer> l = Net.snapshot();
            boolean changed = l.size() != current.size();
            current = l;
            adapter.notifyDataSetChanged();
            logView.setText(Net.logLine());
            h.postDelayed(this, 1200);
        }
    };

    private void refreshInfo() {
        fpView.setText("Kimliğim (cihaz anahtarı): " + U.niceFp(Id.fp));
    }

    @Override protected void onResume() { super.onResume(); refreshInfo(); }

    @Override protected void onDestroy() {
        h.removeCallbacks(tick);
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }

    private class PeersAdapter extends BaseAdapter {
        public int getCount() { return current.size(); }
        public Object getItem(int i) { return current.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View cv, ViewGroup parent) {
            final Net.Peer p = current.get(i);
            LinearLayout ll = new LinearLayout(MainActivity.this);
            ll.setOrientation(LinearLayout.VERTICAL);
            ll.setPadding(0, dp(10), 0, dp(10));

            TextView t1 = new TextView(MainActivity.this);
            boolean on = p.out != null;
            t1.setText(p.nick + (on ? "  ●" : "  ○"));
            t1.setTextSize(16);
            ll.addView(t1);

            TextView t2 = new TextView(MainActivity.this);
            t2.setText(U.niceFp(p.fp) + "   " + p.ip + ":" + p.port);
            t2.setTextSize(11);
            t2.setAlpha(0.6f);
            ll.addView(t2);

            ll.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent it = new Intent(MainActivity.this, ChatActivity.class);
                    it.putExtra("fp", p.fp);
                    it.putExtra("nick", p.nick);
                    startActivity(it);
                }
            });
            return ll;
        }
    }
}
