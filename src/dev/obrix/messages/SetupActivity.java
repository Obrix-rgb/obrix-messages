package dev.obrix.messages;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Hesap oluşturma: sunucu yok, hesap yalnız bu telefonda. */
public class SetupActivity extends Activity {
    private EditText nickIn, handleIn;
    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Id.init(this);
        Store.init(this);

        ScrollView sc = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(36), dp(22), dp(24));

        TextView t = new TextView(this);
        t.setText("Obrix Messages");
        t.setTextSize(30);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(t);

        TextView s = new TextView(this);
        s.setText("Hesap oluştur\n\nSunucu yok, kayıt sunucusu yok. Hesabın ve mesajların yalnızca bu telefonda durur. "
                + "Kimliğini oluşturan anahtar cihazda üretilir; kimseye gönderilmez.");
        s.setTextSize(13);
        s.setAlpha(0.75f);
        s.setPadding(0, dp(10), 0, dp(22));
        root.addView(s);

        nickIn = new EditText(this);
        nickIn.setHint("Görünen ad (ör. Ayşe)");
        nickIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nickIn.setText(android.os.Build.MODEL.substring(0, Math.min(12, android.os.Build.MODEL.length())));
        root.addView(nickIn);

        handleIn = new EditText(this);
        handleIn.setHint("Kullanıcı adı (isteğe bağlı, ör. ayse)");
        handleIn.setInputType(InputType.TYPE_CLASS_TEXT);
        root.addView(handleIn);

        Button create = new Button(this);
        create.setText("Hesap oluştur");
        create.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { create(); }
        });
        root.addView(create, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        Button restore = new Button(this);
        restore.setText("Yedek kodla geri yükle");
        restore.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { restore(); }
        });
        root.addView(restore);

        TextView note = new TextView(this);
        note.setText("\nKısa kimliğin (paylaşacağın ad): " + Id.pubId
                + "\nCihaz anahtarı parmak izi: " + U.niceFp(Id.fp));
        note.setTextSize(11);
        note.setAlpha(0.6f);
        root.addView(note);

        sc.addView(root);
        setContentView(sc);
    }

    private void create() {
        String n = nickIn.getText().toString().trim();
        if (n.length() == 0) { nickIn.setError("Ad gerekli"); return; }
        String h = handleIn.getText().toString().trim().replaceAll("[^A-Za-z0-9_.]", "");
        Id.setProfile(n, h);
        Id.setAccount(true);
        showCard();
    }

    private void restore() {
        final EditText e = new EditText(this);
        e.setHint("OBX1.… ile başlayan yedek kodu yapıştır");
        e.setMinLines(3);
        e.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this)
                .setTitle("Hesabı geri yükle")
                .setView(e)
                .setPositiveButton("Geri yükle", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (Id.importCode(e.getText().toString())) {
                            Id.setAccount(true);
                            showCard();
                        } else {
                            new AlertDialog.Builder(SetupActivity.this)
                                    .setMessage("Kod geçersiz.").setPositiveButton("Tamam", null).show();
                        }
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void showCard() {
        String msg = "Görünen ad: " + Id.nick()
                + "\nKısa kimliğin: " + Id.pubId
                + "\n\nBu kimliği arkadaşlarına ver; seni bu kimlikle ekleyebilirler."
                + "\n\nYedek kodun (telefon değişince hesabını geri yükler, gizli tut):\n" + Id.exportCode();
        new AlertDialog.Builder(this)
                .setTitle("Hesabın hazır")
                .setMessage(msg)
                .setPositiveButton("Devam", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(SetupActivity.this, MainActivity.class));
                        finish();
                    }
                })
                .setNeutralButton("Kopyala", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        U.copy(SetupActivity.this, Id.exportCode());
                        startActivity(new Intent(SetupActivity.this, MainActivity.class));
                        finish();
                    }
                })
                .setCancelable(false)
                .show();
    }
}
