package dev.obrix.messages;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Tüm mesajlar, kişiler ve dosya yolları yalnız cihazdaki SQLite dosyasında kalıcıdır. */
public class Store extends SQLiteOpenHelper {
    private static Store I;

    public static void init(Context c) { if (I == null) I = new Store(c.getApplicationContext()); }
    public static boolean ready() { return I != null; }

    public Store(Context c) { super(c, "obrix.db", null, 3); }

    @Override public void onCreate(SQLiteDatabase db) { create(db); }

    @Override public void onUpgrade(SQLiteDatabase db, int a, int b) {
        create(db);
        // 2 -> 3: dosya desteği
        try { db.execSQL("ALTER TABLE msgs ADD COLUMN kind INTEGER NOT NULL DEFAULT 0"); } catch (Exception e) {}
        try { db.execSQL("ALTER TABLE msgs ADD COLUMN path TEXT"); } catch (Exception e) {}
        try { db.execSQL("ALTER TABLE msgs ADD COLUMN fname TEXT"); } catch (Exception e) {}
    }

    private void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS peers(fp TEXT PRIMARY KEY, nick TEXT, ip TEXT, port INTEGER, seen INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS msgs(id TEXT PRIMARY KEY, fp TEXT, ts INTEGER, dir INTEGER, body TEXT, state INTEGER,"
                + " kind INTEGER NOT NULL DEFAULT 0, path TEXT, fname TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS i_msgs_fp ON msgs(fp, ts)");
        db.execSQL("CREATE TABLE IF NOT EXISTS contacts(id TEXT PRIMARY KEY, nick TEXT, pubkey TEXT, seen INTEGER)");
    }

    // ---------- yerel ağdaki cihazlar ----------
    public static void upsertPeer(String fp, String nick, String ip, int port) {
        if (I == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("fp", fp); v.put("nick", nick); v.put("ip", ip); v.put("port", port);
                v.put("seen", System.currentTimeMillis());
                I.getWritableDatabase().insertWithOnConflict("peers", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Exception e) {}
        }
    }

    public static String peerNick(String fp) {
        if (I == null) return null;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT nick FROM peers WHERE fp=?", new String[]{fp})) {
                if (c.moveToFirst()) return c.getString(0);
            } catch (Exception e) {}
        }
        return null;
    }

    public static String peerIp(String fp) {
        if (I == null) return null;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT ip, port FROM peers WHERE fp=?", new String[]{fp})) {
                if (c.moveToFirst()) return c.getString(0) + "|" + c.getInt(1);
            } catch (Exception e) {}
        }
        return null;
    }

    // ---------- internet kişileri ----------
    public static void upsertContact(String id, String nick, String pubkey) {
        if (I == null || id == null || id.length() == 0) return;
        String cid = Id.topicId(id);
        synchronized (I) {
            try {
                String oldNick = null, oldKey = null;
                try (Cursor c = I.getReadableDatabase().rawQuery(
                        "SELECT nick, pubkey FROM contacts WHERE id=?", new String[]{cid})) {
                    if (c.moveToFirst()) { oldNick = c.getString(0); oldKey = c.getString(1); }
                }
                boolean haveKey = pubkey != null && pubkey.length() > 0;
                boolean haveNick = nick != null && nick.length() > 0;
                ContentValues v = new ContentValues();
                v.put("id", cid);
                v.put("nick", haveNick ? nick : (oldNick == null ? "" : oldNick));
                v.put("pubkey", haveKey ? pubkey : (oldKey == null ? "" : oldKey));
                v.put("seen", System.currentTimeMillis());
                I.getWritableDatabase().insertWithOnConflict("contacts", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (Exception e) {}
        }
    }

    /** [id, nick, pubkey] */
    public static List<String[]> contacts() {
        List<String[]> out = new ArrayList<>();
        if (I == null) return out;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery(
                    "SELECT id, nick, pubkey FROM contacts ORDER BY seen DESC", null)) {
                while (c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
            } catch (Exception e) {}
        }
        return out;
    }

    public static String contactNick(String id) {
        if (I == null) return null;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT nick FROM contacts WHERE id=?",
                    new String[]{Id.topicId(id)})) {
                if (c.moveToFirst()) return c.getString(0);
            } catch (Exception e) {}
        }
        return null;
    }

    public static String contactKey(String id) {
        if (I == null) return null;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT pubkey FROM contacts WHERE id=?",
                    new String[]{Id.topicId(id)})) {
                if (c.moveToFirst()) return c.getString(0);
            } catch (Exception e) {}
        }
        return null;
    }

    // ---------- mesajlar ----------
    public static void addMsg(String id, String key, int dir, String body, int state) {
        addMsg(id, key, dir, body, state, 0, null, null);
    }

    public static void addMsg(String id, String key, int dir, String body, int state,
                              int kind, String path, String fname) {
        if (I == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("id", id); v.put("fp", key); v.put("ts", System.currentTimeMillis());
                v.put("dir", dir); v.put("body", body); v.put("state", state);
                v.put("kind", kind); v.put("path", path); v.put("fname", fname);
                I.getWritableDatabase().insertWithOnConflict("msgs", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            } catch (Exception e) {}
        }
    }

    public static void setState(String id, int state) {
        if (I == null || id == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("state", state);
                I.getWritableDatabase().update("msgs", v, "id=? AND dir=1", new String[]{id});
            } catch (Exception e) {}
        }
    }

    public static void setPath(String id, String path) {
        if (I == null || id == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("path", path);
                I.getWritableDatabase().update("msgs", v, "id=?", new String[]{id});
            } catch (Exception e) {}
        }
    }

    public static boolean exists(String id) {
        if (I == null || id == null) return false;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT 1 FROM msgs WHERE id=?", new String[]{id})) {
                return c.moveToFirst();
            } catch (Exception e) { return false; }
        }
    }

    /** Mesajın hangi sohbete ait olduğu (ack doğrulaması için). */
    public static String msgPeer(String id) {
        if (I == null || id == null) return null;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery("SELECT fp FROM msgs WHERE id=?", new String[]{id})) {
                if (c.moveToFirst()) return c.getString(0);
            } catch (Exception e) {}
        }
        return null;
    }

    /** rows: [id, dir, body, ts, state, kind, path, fname] */
    public static List<Object[]> msgs(String key) {
        List<Object[]> out = new ArrayList<>();
        if (I == null) return out;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery(
                    "SELECT id, dir, body, ts, state, kind, path, fname FROM msgs WHERE fp=? ORDER BY ts ASC",
                    new String[]{key})) {
                while (c.moveToNext()) {
                    out.add(new Object[]{c.getString(0), c.getInt(1), c.getString(2), c.getLong(3),
                            c.getInt(4), c.getInt(5), c.getString(6), c.getString(7)});
                }
            } catch (Exception e) {}
        }
        return out;
    }

    /** Sohbet listesi: [key, sonMesaj, sonZaman, adet] (tüm geçmiş, uygulama kapansa da durur). */
    public static List<Object[]> conversations() {
        List<Object[]> out = new ArrayList<>();
        if (I == null) return out;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery(
                    "SELECT fp, MAX(ts) AS t, COUNT(*) FROM msgs GROUP BY fp ORDER BY t DESC", null)) {
                while (c.moveToNext()) {
                    String key = c.getString(0);
                    long t = c.getLong(1);
                    int n = c.getInt(2);
                    String last = "";
                    try (Cursor c2 = I.getReadableDatabase().rawQuery(
                            "SELECT body, kind FROM msgs WHERE fp=? ORDER BY ts DESC LIMIT 1", new String[]{key})) {
                        if (c2.moveToFirst()) {
                            int kind = c2.getInt(1);
                            String body = c2.getString(0);
                            last = kind == 1 ? ("📎 " + (body == null ? "dosya" : body)) : (body == null ? "" : body);
                        }
                    }
                    out.add(new Object[]{key, last, t, n});
                }
            } catch (Exception e) {}
        }
        return out;
    }
}
