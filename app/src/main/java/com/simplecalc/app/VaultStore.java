package com.simplecalc.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

/** Encrypted media + pinned-apps store. Everything sits in the app's private files dir. */
public class VaultStore {
    private static VaultStore instance;

    private final Context ctx;
    private final File dirData;
    private final File dirThumb;
    private final File fileIndex;
    private final File fileApps;

    private SecretKey key;
    private JSONArray index = new JSONArray();
    private JSONArray apps = new JSONArray();

    public static class Item {
        public String id = "";
        public String name = "";
        public String mime = "";
        public String kind = "image";
        public long size = 0;
        public long added = 0;
        public long dur = 0;

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("mime", mime);
            o.put("kind", kind);
            o.put("size", size);
            o.put("added", added);
            o.put("dur", dur);
            return o;
        }

        static Item from(JSONObject o) {
            Item it = new Item();
            it.id = o.optString("id");
            it.name = o.optString("name");
            it.mime = o.optString("mime");
            it.kind = o.optString("kind", "image");
            it.size = o.optLong("size");
            it.added = o.optLong("added");
            it.dur = o.optLong("dur");
            return it;
        }
    }

    public static synchronized VaultStore get(Context c) {
        if (instance == null) instance = new VaultStore(c.getApplicationContext());
        return instance;
    }

    private VaultStore(Context c) {
        ctx = c;
        File base = new File(c.getFilesDir(), "vault");
        dirData = new File(base, "d");
        dirThumb = new File(base, "t");
        dirData.mkdirs();
        dirThumb.mkdirs();
        fileIndex = new File(base, "i.bin");
        fileApps = new File(base, "a.bin");
    }

    public synchronized void open(SecretKey k) {
        key = k;
        index = readArray(fileIndex);
        apps = readArray(fileApps);
    }

    public synchronized boolean isOpen() {
        return key != null;
    }

    public synchronized void lock() {
        key = null;
        index = new JSONArray();
        apps = new JSONArray();
    }

    public synchronized SecretKey key() {
        return key;
    }

    private void requireOpen() {
        if (key == null) throw new IllegalStateException("locked");
    }

    private JSONArray readArray(File f) {
        if (!f.exists()) return new JSONArray();
        try {
            byte[] plain = Crypto.decryptBytes(f, key);
            return new JSONArray(new String(plain, "UTF-8"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void writeArray(File f, JSONArray arr) throws Exception {
        Crypto.encryptBytes(arr.toString().getBytes("UTF-8"), f, key);
    }

    public synchronized List<Item> list(String kind) {
        List<Item> out = new ArrayList<>();
        if (key == null) return out;
        for (int i = 0; i < index.length(); i++) {
            Item it = Item.from(index.optJSONObject(i));
            if (kind == null || kind.equals(it.kind)) out.add(it);
        }
        return out;
    }

    public synchronized Item find(String id) {
        for (int i = 0; i < index.length(); i++) {
            Item it = Item.from(index.optJSONObject(i));
            if (it.id.equals(id)) return it;
        }
        return null;
    }

    public synchronized int count(String kind) {
        return list(kind).size();
    }

    // ---------- media ----------

    public synchronized Item add(Uri uri) throws Exception {
        requireOpen();
        String name = displayName(uri);
        String mime = ctx.getContentResolver().getType(uri);
        if (mime == null) mime = guessMime(name);
        String kind = mime != null && mime.startsWith("video") ? "video" : "image";
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 20);

        File dataFile = new File(dirData, id + ".bin");
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new IllegalStateException("open failed");
        try {
            Crypto.encryptStream(in, dataFile, key);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }

        Item it = new Item();
        it.id = id;
        it.name = name;
        it.mime = mime == null ? "application/octet-stream" : mime;
        it.kind = kind;
        it.size = dataFile.length();
        it.added = System.currentTimeMillis();

        try {
            Bitmap bmp = null;
            if ("image".equals(kind)) {
                byte[] plain = Crypto.decryptBytes(dataFile, key);
                bmp = decodeScaled(plain, 512);
            } else if (it.size < 250L * 1024 * 1024) {
                File tmp = new File(ctx.getCacheDir(), "v_" + id + ".tmp");
                try {
                    Crypto.decryptToFile(dataFile, tmp, key);
                    MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                    mmr.setDataSource(tmp.getAbsolutePath());
                    String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if (d != null) {
                        try { it.dur = Long.parseLong(d); } catch (Exception ignored) {}
                    }
                    bmp = mmr.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    mmr.release();
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
            if (bmp != null) {
                saveThumb(id, bmp);
                bmp.recycle();
            }
        } catch (Throwable ignored) {
            // a missing thumbnail never blocks an import
        }

        index.put(it.toJson());
        writeArray(fileIndex, index);
        return it;
    }

    private void saveThumb(String id, Bitmap bmp) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos);
        Crypto.encryptBytes(bos.toByteArray(), new File(dirThumb, id + ".bin"), key);
    }

    public synchronized Bitmap thumb(String id) {
        File f = new File(dirThumb, id + ".bin");
        if (!f.exists() || key == null) return null;
        try {
            byte[] plain = Crypto.decryptBytes(f, key);
            return BitmapFactory.decodeByteArray(plain, 0, plain.length);
        } catch (Throwable t) {
            return null;
        }
    }

    public synchronized byte[] bytes(String id) throws Exception {
        requireOpen();
        return Crypto.decryptBytes(new File(dirData, id + ".bin"), key);
    }

    public synchronized void copyTo(String id, File out) throws Exception {
        requireOpen();
        Crypto.decryptToFile(new File(dirData, id + ".bin"), out, key);
    }

    public synchronized void delete(String id) {
        requireOpen();
        //noinspection ResultOfMethodCallIgnored
        new File(dirData, id + ".bin").delete();
        //noinspection ResultOfMethodCallIgnored
        new File(dirThumb, id + ".bin").delete();
        JSONArray next = new JSONArray();
        for (int i = 0; i < index.length(); i++) {
            JSONObject o = index.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) next.put(o);
        }
        index = next;
        try { writeArray(fileIndex, index); } catch (Exception ignored) {}
    }

    /** Writes the decrypted copy into the phone gallery (Pictures/Calculator or Movies/Calculator). */
    public synchronized void export(Item it) throws Exception {
        requireOpen();
        boolean video = "video".equals(it.kind);
        File src = new File(dirData, it.id + ".bin");
        String name = it.name == null || it.name.isEmpty()
                ? it.id + (video ? ".mp4" : ".jpg") : it.name;
        String mime = it.mime == null || it.mime.isEmpty()
                ? (video ? "video/mp4" : "image/jpeg") : it.mime;

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES) + "/Calculator");
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            ContentResolver cr = ctx.getContentResolver();
            Uri target = cr.insert(collection, cv);
            if (target == null) throw new IllegalStateException("insert failed");
            OutputStream os = cr.openOutputStream(target);
            if (os == null) throw new IllegalStateException("open failed");
            try {
                Crypto.decryptStream(src, os, key);
            } finally {
                os.close();
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(target, done, null, null);
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES), "Calculator");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("no dir");
            File out = new File(dir, name);
            FileOutputStream fos = new FileOutputStream(out);
            try {
                Crypto.decryptStream(src, fos, key);
            } finally {
                fos.close();
            }
            MediaScannerConnection.scanFile(ctx, new String[]{out.getAbsolutePath()}, null, null);
        }
    }

    // ---------- pinned apps ----------

    public synchronized List<String> pinnedApps() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < apps.length(); i++) {
            String p = apps.optString(i, "");
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    public synchronized void pin(String pkg) {
        if (key == null || pkg == null) return;
        List<String> cur = pinnedApps();
        if (cur.contains(pkg)) return;
        apps.put(pkg);
        try { writeArray(fileApps, apps); } catch (Exception ignored) {}
    }

    public synchronized void unpin(String pkg) {
        if (key == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < apps.length(); i++) {
            String p = apps.optString(i, "");
            if (!p.equals(pkg)) next.put(p);
        }
        apps = next;
        try { writeArray(fileApps, apps); } catch (Exception ignored) {}
    }

    // ---------- helpers ----------

    private String displayName(Uri uri) {
        String name = null;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        if (name == null || name.isEmpty()) {
            name = "file_" + System.currentTimeMillis();
        }
        return name;
    }

    private static String guessMime(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".3gp") || n.endsWith(".webm")) return "video/mp4";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private static Bitmap decodeScaled(byte[] data, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= maxSide && o.outHeight / (sample * 2) >= maxSide) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o2);
    }
}
