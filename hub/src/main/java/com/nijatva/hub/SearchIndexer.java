package com.nijatva.hub;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.List;

/**
 * Writes and reads the index. An app pushes what it wants searchable; the hub never
 * reaches into an app's database.
 */
final class SearchIndexer {

    private final HubDatabase helper;

    SearchIndexer(Context context) {
        this.helper = new HubDatabase(context);
    }

    /** Insert or replace one entry. Returns false when the row is not usable. */
    boolean upsert(String pkg, String type, String title, String snippet, String uri, long modifiedAt) {
        if (pkg == null || title == null || uri == null) return false;
        if (title.length() > 500) title = title.substring(0, 500);
        if (snippet != null && snippet.length() > 1000) snippet = snippet.substring(0, 1000);
        ContentValues v = new ContentValues();
        v.put("package_name", pkg);
        v.put("content_type", type == null ? "document" : type);
        v.put("title", title);
        v.put("snippet", snippet);
        v.put("content_uri", uri);
        v.put("modified_at", modifiedAt);
        v.put("indexed_at", System.currentTimeMillis());
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = db.insertWithOnConflict(HubDatabase.TABLE, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        return id != -1;
    }

    /** Remove one entry, and the whole package when uri is null. */
    int remove(String pkg, String uri) {
        SQLiteDatabase db = helper.getWritableDatabase();
        if (uri == null) return db.delete(HubDatabase.TABLE, "package_name=?", new String[]{pkg});
        return db.delete(HubDatabase.TABLE, "package_name=? AND content_uri=?", new String[]{pkg, uri});
    }

    /** Prefix search over the index. One query, no IPC per keystroke. */
    Cursor query(String q, int limit) {
        SQLiteDatabase db = helper.getReadableDatabase();
        String like = (q == null ? "" : q.trim()) + "%";
        return db.query(HubDatabase.TABLE,
                new String[]{"package_name", "content_type", "title", "snippet", "content_uri", "modified_at"},
                "title LIKE ? OR snippet LIKE ?",
                new String[]{like, like},
                null, null,
                "modified_at DESC",
                String.valueOf(Math.max(1, Math.min(limit, 50))));
    }

    /** How many items this app has published, for the per-app quota. */
    int countFor(String pkg) {
        SQLiteDatabase db = helper.getReadableDatabase();
        android.database.Cursor c = null;
        try {
            c = db.rawQuery("SELECT COUNT(*) FROM " + HubDatabase.TABLE + " WHERE package_name=?",
                    new String[]{pkg});
            return c != null && c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            if (c != null) c.close();
        }
    }

    void close() {
        helper.close();
    }
}
