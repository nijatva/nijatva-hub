package com.nijatva.hub;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * The hub's only data: an index of what other apps chose to publish. No original
 * content lives here — each app keeps its own database.
 */
final class HubDatabase extends SQLiteOpenHelper {

    private static final String NAME = "hub.db";
    private static final int VERSION = 1;

    static final String TABLE = "search_index";

    HubDatabase(Context context) {
        super(context, NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "package_name TEXT NOT NULL,"
                + "content_type TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "snippet TEXT,"
                + "content_uri TEXT NOT NULL,"
                + "modified_at INTEGER NOT NULL DEFAULT 0,"
                + "indexed_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE UNIQUE INDEX idx_uri ON " + TABLE + "(content_uri)");
        db.execSQL("CREATE INDEX idx_package ON " + TABLE + "(package_name)");
        db.execSQL("CREATE INDEX idx_modified ON " + TABLE + "(modified_at)");
        // FTS4 is present on every Android SQLite build; FTS5 is not guaranteed
        // before API 30, so it is not used here.
        db.execSQL("CREATE VIRTUAL TABLE search_fts USING fts4(title, snippet)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS search_fts");
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }
}
