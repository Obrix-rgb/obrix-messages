package dev.obrix.messages;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** Tüm mesajlar yalnızca cihazdaki SQLite dosyasında. */
public class Store extends SQLiteOpenHelper {
    private static Store I;

    public static void init(Context c) { if (I == null) I = new Store(c.getApplicationContext()); }
    public static boolean ready() { return I != null; }

    public Store(Context c) { super(c, "yanki.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS peers(fp TEXT PRIMARY KEY, nick TEXT, ip TEXT, port INTEGER, seen INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS msgs(id TEXT PRIMARY KEY, fp TEXT, ts INTEGER, dir INTEGER, body TEXT, state INTEGER)");
        db.execSQL("CREATE INDEX IF NOT EXISTS i_msgs_fp ON msgs(fp, ts)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int a, int b) {}

    public static void upsertPeer(String fp, String nick, String ip, int port) {
        if (I == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("fp", fp);
                v.put("nick", nick);
                v.put("ip", ip);
                v.put("port", port);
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

    public static void addMsg(String id, String fp, int dir, String body, int state) {
        if (I == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("id", id);
                v.put("fp", fp);
                v.put("ts", System.currentTimeMillis());
                v.put("dir", dir);
                v.put("body", body);
                v.put("state", state);
                I.getWritableDatabase().insertWithOnConflict("msgs", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            } catch (Exception e) {}
        }
    }

    public static void setState(String id, int state) {
        if (I == null) return;
        synchronized (I) {
            try {
                ContentValues v = new ContentValues();
                v.put("state", state);
                I.getWritableDatabase().update("msgs", v, "id=?", new String[]{id});
            } catch (Exception e) {}
        }
    }

    /** rows: [id, dir, body, ts, state] */
    public static List<Object[]> msgs(String fp) {
        List<Object[]> out = new ArrayList<>();
        if (I == null) return out;
        synchronized (I) {
            try (Cursor c = I.getReadableDatabase().rawQuery(
                    "SELECT id, dir, body, ts, state FROM msgs WHERE fp=? ORDER BY ts ASC", new String[]{fp})) {
                while (c.moveToNext()) {
                    out.add(new Object[]{c.getString(0), c.getInt(1), c.getString(2), c.getLong(3), c.getInt(4)});
                }
            } catch (Exception e) {}
        }
        return out;
    }
}
