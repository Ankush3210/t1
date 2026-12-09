package com.ankush.lingostudio.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class LingoDatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "lingo_studio.db";
    private static final int DB_VERSION = 1;

    public static class HistoryEntry {
        public final long id;
        public final String mode;
        public final String langPair;
        public final String srcText;
        public final String dstText;
        public final long timestamp;

        public HistoryEntry(long id, String mode, String langPair, String srcText, String dstText, long timestamp) {
            this.id = id;
            this.mode = mode;
            this.langPair = langPair;
            this.srcText = srcText;
            this.dstText = dstText;
            this.timestamp = timestamp;
        }
    }

    public static class PhraseEntry {
        public final long id;
        public final String term;
        public final String translation;
        public final int mastery;

        public PhraseEntry(long id, String term, String translation, int mastery) {
            this.id = id;
            this.term = term;
            this.translation = translation;
            this.mastery = mastery;
        }
    }

    public LingoDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE translation_history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "mode TEXT," +
                "lang_pair TEXT," +
                "src_text TEXT," +
                "dst_text TEXT," +
                "created_at INTEGER)");

        db.execSQL("CREATE TABLE saved_phrases (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "term TEXT," +
                "translation TEXT," +
                "mastery INTEGER DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS translation_history");
        db.execSQL("DROP TABLE IF EXISTS saved_phrases");
        onCreate(db);
    }

    public void insertHistory(String mode, String langPair, String srcText, String dstText) {
        if (srcText == null || srcText.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("mode", mode);
        cv.put("lang_pair", langPair);
        cv.put("src_text", srcText.trim());
        cv.put("dst_text", dstText != null ? dstText.trim() : "");
        cv.put("created_at", System.currentTimeMillis());
        db.insert("translation_history", null, cv);
    }

    public List<HistoryEntry> queryHistory(String filter) {
        List<HistoryEntry> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sel = null;
        String[] args = null;
        if (filter != null && !filter.trim().isEmpty()) {
            sel = "src_text LIKE ? OR dst_text LIKE ?";
            String q = "%" + filter.trim() + "%";
            args = new String[]{q, q};
        }
        try (Cursor c = db.query("translation_history", null, sel, args, null, null, "id DESC", "100")) {
            while (c.moveToNext()) {
                list.add(new HistoryEntry(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("mode")),
                        c.getString(c.getColumnIndexOrThrow("lang_pair")),
                        c.getString(c.getColumnIndexOrThrow("src_text")),
                        c.getString(c.getColumnIndexOrThrow("dst_text")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                ));
            }
        }
        return list;
    }

    public void deleteHistory(long id) {
        getWritableDatabase().delete("translation_history", "id=?", new String[]{String.valueOf(id)});
    }

    public void insertPhrase(String term, String translation) {
        if (term == null || term.trim().isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("term", term.trim());
        cv.put("translation", translation != null ? translation.trim() : "");
        cv.put("mastery", 0);
        db.insert("saved_phrases", null, cv);
    }

    public List<PhraseEntry> getAllPhrases() {
        List<PhraseEntry> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("saved_phrases", null, null, null, null, null, "id DESC")) {
            while (c.moveToNext()) {
                list.add(new PhraseEntry(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("term")),
                        c.getString(c.getColumnIndexOrThrow("translation")),
                        c.getInt(c.getColumnIndexOrThrow("mastery"))
                ));
            }
        }
        return list;
    }

    public void incrementMastery(long id) {
        getWritableDatabase().execSQL("UPDATE saved_phrases SET mastery = MIN(5, mastery + 1) WHERE id = ?", new Object[]{id});
    }
}
