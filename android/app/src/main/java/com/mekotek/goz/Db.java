package com.mekotek.goz;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Local SQLite repository. No account, server or internet connection is required. */
public class Db extends SQLiteOpenHelper {
    private static final String NAME = "mekotek_goz.db";
    private static final int VERSION = 2;
    private static Db instance;
    private final Context app;

    public static synchronized Db getInstance(Context context) {
        if (instance == null) instance = new Db(context.getApplicationContext());
        return instance;
    }

    private Db(Context context) {
        super(context, NAME, null, VERSION);
        this.app = context;
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE machines (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "code TEXT DEFAULT ''," +
                "location TEXT DEFAULT ''," +
                "description TEXT DEFAULT ''," +
                "notes TEXT DEFAULT ''," +
                "cover_path TEXT," +
                "created_at INTEGER NOT NULL," +
                "updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE parts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "machine_id INTEGER NOT NULL REFERENCES machines(id) ON DELETE CASCADE," +
                "name TEXT NOT NULL," +
                "code TEXT DEFAULT ''," +
                "description TEXT DEFAULT ''," +
                "usage_info TEXT DEFAULT ''," +
                "maintenance_info TEXT DEFAULT ''," +
                "criticality TEXT DEFAULT 'Normal'," +
                "cover_path TEXT," +
                "created_at INTEGER NOT NULL," +
                "updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE samples (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "entity_type TEXT NOT NULL," +
                "entity_id INTEGER NOT NULL," +
                "image_path TEXT NOT NULL," +
                "features BLOB," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_samples_entity ON samples(entity_type, entity_id)");
        db.execSQL("CREATE TABLE recognitions (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "entity_type TEXT NOT NULL," +
                "entity_id INTEGER DEFAULT 0," +
                "title TEXT DEFAULT ''," +
                "subtitle TEXT DEFAULT ''," +
                "details TEXT DEFAULT ''," +
                "image_path TEXT," +
                "confidence REAL DEFAULT 0," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_recognitions_created ON recognitions(created_at DESC)");
        createProductionChecks(db);
    }

    private static void createProductionChecks(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS production_checks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "entity_type TEXT NOT NULL," +
                "entity_id INTEGER DEFAULT 0," +
                "title TEXT DEFAULT ''," +
                "machine_info TEXT DEFAULT ''," +
                "product_code TEXT DEFAULT ''," +
                "status TEXT DEFAULT 'Uygun'," +
                "note TEXT DEFAULT ''," +
                "image_path TEXT," +
                "confidence REAL DEFAULT 0," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checks_created ON production_checks(created_at DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checks_product ON production_checks(product_code)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) createProductionChecks(db);
    }

    private static String s(Cursor c, String column) {
        int i = c.getColumnIndex(column);
        return i < 0 || c.isNull(i) ? "" : c.getString(i);
    }

    private static long l(Cursor c, String column) {
        int i = c.getColumnIndex(column);
        return i < 0 || c.isNull(i) ? 0L : c.getLong(i);
    }

    private static int i(Cursor c, String column) {
        int i = c.getColumnIndex(column);
        return i < 0 || c.isNull(i) ? 0 : c.getInt(i);
    }

    private Models.Machine readMachine(Cursor c) {
        Models.Machine m = new Models.Machine();
        m.id = l(c, "id");
        m.name = s(c, "name");
        m.code = s(c, "code");
        m.location = s(c, "location");
        m.description = s(c, "description");
        m.notes = s(c, "notes");
        m.coverPath = s(c, "cover_path");
        m.createdAt = l(c, "created_at");
        m.updatedAt = l(c, "updated_at");
        m.partCount = i(c, "part_count");
        m.sampleCount = i(c, "sample_count");
        return m;
    }

    private Models.Part readPart(Cursor c) {
        Models.Part p = new Models.Part();
        p.id = l(c, "id");
        p.machineId = l(c, "machine_id");
        p.name = s(c, "name");
        p.code = s(c, "code");
        p.description = s(c, "description");
        p.usageInfo = s(c, "usage_info");
        p.maintenanceInfo = s(c, "maintenance_info");
        p.criticality = s(c, "criticality");
        p.coverPath = s(c, "cover_path");
        p.createdAt = l(c, "created_at");
        p.updatedAt = l(c, "updated_at");
        p.sampleCount = i(c, "sample_count");
        p.machineName = s(c, "machine_name");
        p.machineCode = s(c, "machine_code");
        p.machineLocation = s(c, "machine_location");
        return p;
    }

    public long saveMachine(Models.Machine m) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("name", clean(m.name));
        v.put("code", clean(m.code));
        v.put("location", clean(m.location));
        v.put("description", clean(m.description));
        v.put("notes", clean(m.notes));
        v.put("cover_path", m.coverPath);
        v.put("updated_at", now);
        if (m.id > 0) {
            getWritableDatabase().update("machines", v, "id=?", new String[]{String.valueOf(m.id)});
            return m.id;
        }
        v.put("created_at", now);
        m.id = getWritableDatabase().insert("machines", null, v);
        return m.id;
    }

    public long savePart(Models.Part p) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("machine_id", p.machineId);
        v.put("name", clean(p.name));
        v.put("code", clean(p.code));
        v.put("description", clean(p.description));
        v.put("usage_info", clean(p.usageInfo));
        v.put("maintenance_info", clean(p.maintenanceInfo));
        v.put("criticality", p.criticality == null || p.criticality.length() == 0 ? "Normal" : p.criticality);
        v.put("cover_path", p.coverPath);
        v.put("updated_at", now);
        if (p.id > 0) {
            getWritableDatabase().update("parts", v, "id=?", new String[]{String.valueOf(p.id)});
            return p.id;
        }
        v.put("created_at", now);
        p.id = getWritableDatabase().insert("parts", null, v);
        return p.id;
    }

    public Models.Machine getMachine(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT m.*, " +
                "(SELECT COUNT(*) FROM parts p WHERE p.machine_id=m.id) part_count," +
                "(SELECT COUNT(*) FROM samples s WHERE s.entity_type='machine' AND s.entity_id=m.id) sample_count " +
                "FROM machines m WHERE m.id=?", new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? readMachine(c) : null;
        } finally {
            c.close();
        }
    }

    public Models.Part getPart(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT p.*, m.name machine_name,m.code machine_code,m.location machine_location," +
                "(SELECT COUNT(*) FROM samples s WHERE s.entity_type='part' AND s.entity_id=p.id) sample_count " +
                "FROM parts p JOIN machines m ON m.id=p.machine_id WHERE p.id=?",
                new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? readPart(c) : null;
        } finally {
            c.close();
        }
    }

    public List<Models.Machine> listMachines(String query) {
        List<Models.Machine> out = new ArrayList<Models.Machine>();
        String sql = "SELECT m.*, " +
                "(SELECT COUNT(*) FROM parts p WHERE p.machine_id=m.id) part_count," +
                "(SELECT COUNT(*) FROM samples s WHERE s.entity_type='machine' AND s.entity_id=m.id) sample_count " +
                "FROM machines m";
        String[] args = null;
        if (query != null && query.trim().length() > 0) {
            sql += " WHERE m.name LIKE ? OR m.code LIKE ? OR m.location LIKE ?";
            String q = "%" + query.trim() + "%";
            args = new String[]{q, q, q};
        }
        sql += " ORDER BY m.updated_at DESC, m.name COLLATE NOCASE";
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) out.add(readMachine(c));
        } finally {
            c.close();
        }
        return out;
    }

    public List<Models.Part> listParts(long machineId) {
        List<Models.Part> out = new ArrayList<Models.Part>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT p.*,m.name machine_name,m.code machine_code,m.location machine_location," +
                "(SELECT COUNT(*) FROM samples s WHERE s.entity_type='part' AND s.entity_id=p.id) sample_count " +
                "FROM parts p JOIN machines m ON m.id=p.machine_id WHERE p.machine_id=? " +
                "ORDER BY p.name COLLATE NOCASE", new String[]{String.valueOf(machineId)});
        try {
            while (c.moveToNext()) out.add(readPart(c));
        } finally {
            c.close();
        }
        return out;
    }

    public List<Models.Part> listAllParts() {
        List<Models.Part> out = new ArrayList<Models.Part>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT p.*,m.name machine_name,m.code machine_code,m.location machine_location," +
                "(SELECT COUNT(*) FROM samples s WHERE s.entity_type='part' AND s.entity_id=p.id) sample_count " +
                "FROM parts p JOIN machines m ON m.id=p.machine_id " +
                "ORDER BY m.name COLLATE NOCASE,p.name COLLATE NOCASE", null);
        try {
            while (c.moveToNext()) out.add(readPart(c));
        } finally {
            c.close();
        }
        return out;
    }

    public void deleteMachine(long id) {
        List<String> paths = new ArrayList<String>();
        Models.Machine m = getMachine(id);
        if (m != null && notEmpty(m.coverPath)) paths.add(m.coverPath);
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT image_path FROM samples WHERE (entity_type='machine' AND entity_id=?) OR " +
                "(entity_type='part' AND entity_id IN (SELECT id FROM parts WHERE machine_id=?))",
                new String[]{String.valueOf(id), String.valueOf(id)});
        try {
            while (c.moveToNext()) paths.add(c.getString(0));
        } finally {
            c.close();
        }
        c = getReadableDatabase().rawQuery("SELECT cover_path FROM parts WHERE machine_id=?",
                new String[]{String.valueOf(id)});
        try {
            while (c.moveToNext()) if (c.getString(0) != null) paths.add(c.getString(0));
        } finally {
            c.close();
        }
        getWritableDatabase().delete("samples",
                "(entity_type='machine' AND entity_id=?) OR (entity_type='part' AND entity_id IN " +
                "(SELECT id FROM parts WHERE machine_id=?))",
                new String[]{String.valueOf(id), String.valueOf(id)});
        getWritableDatabase().delete("machines", "id=?", new String[]{String.valueOf(id)});
        for (String path : paths) ImageTools.deleteFile(path);
    }

    public void deletePart(long id) {
        List<String> paths = new ArrayList<String>();
        Models.Part p = getPart(id);
        if (p != null && notEmpty(p.coverPath)) paths.add(p.coverPath);
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT image_path FROM samples WHERE entity_type='part' AND entity_id=?",
                new String[]{String.valueOf(id)});
        try {
            while (c.moveToNext()) paths.add(c.getString(0));
        } finally {
            c.close();
        }
        getWritableDatabase().delete("samples", "entity_type='part' AND entity_id=?",
                new String[]{String.valueOf(id)});
        getWritableDatabase().delete("parts", "id=?", new String[]{String.valueOf(id)});
        for (String path : paths) ImageTools.deleteFile(path);
    }

    public long addSample(String type, long entityId, String imagePath, byte[] features) {
        ContentValues v = new ContentValues();
        v.put("entity_type", type);
        v.put("entity_id", entityId);
        v.put("image_path", imagePath);
        v.put("features", features);
        v.put("created_at", System.currentTimeMillis());
        long id = getWritableDatabase().insert("samples", null, v);
        if (Models.TYPE_MACHINE.equals(type)) {
            getWritableDatabase().execSQL("UPDATE machines SET updated_at=? WHERE id=?",
                    new Object[]{System.currentTimeMillis(), entityId});
        } else {
            getWritableDatabase().execSQL("UPDATE parts SET updated_at=? WHERE id=?",
                    new Object[]{System.currentTimeMillis(), entityId});
        }
        return id;
    }

    public List<Models.Sample> listSamples(String type, long entityId) {
        List<Models.Sample> out = new ArrayList<Models.Sample>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM samples WHERE entity_type=? AND entity_id=? ORDER BY created_at DESC",
                new String[]{type, String.valueOf(entityId)});
        try {
            while (c.moveToNext()) out.add(readSample(c));
        } finally {
            c.close();
        }
        return out;
    }

    public List<Models.Sample> listAllSamples() {
        List<Models.Sample> out = new ArrayList<Models.Sample>();
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM samples ORDER BY created_at DESC", null);
        try {
            while (c.moveToNext()) out.add(readSample(c));
        } finally {
            c.close();
        }
        return out;
    }

    private Models.Sample readSample(Cursor c) {
        Models.Sample s = new Models.Sample();
        s.id = l(c, "id");
        s.entityType = s(c, "entity_type");
        s.entityId = l(c, "entity_id");
        s.imagePath = s(c, "image_path");
        int idx = c.getColumnIndex("features");
        s.features = idx >= 0 && !c.isNull(idx) ? c.getBlob(idx) : null;
        s.createdAt = l(c, "created_at");
        return s;
    }

    public void deleteSample(long id) {
        Models.Sample target = null;
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM samples WHERE id=?", new String[]{String.valueOf(id)});
        try {
            if (c.moveToFirst()) target = readSample(c);
        } finally {
            c.close();
        }
        getWritableDatabase().delete("samples", "id=?", new String[]{String.valueOf(id)});
        if (target != null) {
            ImageTools.deleteFile(target.imagePath);
            if (Models.TYPE_MACHINE.equals(target.entityType)) {
                Models.Machine m = getMachine(target.entityId);
                if (m != null && target.imagePath != null && target.imagePath.equals(m.coverPath)) {
                    List<Models.Sample> rest = listSamples(target.entityType, target.entityId);
                    m.coverPath = rest.isEmpty() ? null : rest.get(0).imagePath;
                    saveMachine(m);
                }
            } else if (Models.TYPE_PART.equals(target.entityType)) {
                Models.Part p = getPart(target.entityId);
                if (p != null && target.imagePath != null && target.imagePath.equals(p.coverPath)) {
                    List<Models.Sample> rest = listSamples(target.entityType, target.entityId);
                    p.coverPath = rest.isEmpty() ? null : rest.get(0).imagePath;
                    savePart(p);
                }
            }
        }
    }

    public long addRecognition(Models.Recognition r) {
        ContentValues v = new ContentValues();
        v.put("entity_type", r.entityType);
        v.put("entity_id", r.entityId);
        v.put("title", r.title);
        v.put("subtitle", r.subtitle);
        v.put("details", r.details);
        v.put("image_path", r.imagePath);
        v.put("confidence", r.confidence);
        v.put("created_at", r.createdAt == 0 ? System.currentTimeMillis() : r.createdAt);
        return getWritableDatabase().insert("recognitions", null, v);
    }

    public List<Models.Recognition> listRecognitions(int limit) {
        List<Models.Recognition> out = new ArrayList<Models.Recognition>();
        String sql = "SELECT * FROM recognitions ORDER BY created_at DESC";
        if (limit > 0) sql += " LIMIT " + limit;
        Cursor c = getReadableDatabase().rawQuery(sql, null);
        try {
            while (c.moveToNext()) {
                Models.Recognition r = new Models.Recognition();
                r.id = l(c, "id");
                r.entityType = s(c, "entity_type");
                r.entityId = l(c, "entity_id");
                r.title = s(c, "title");
                r.subtitle = s(c, "subtitle");
                r.details = s(c, "details");
                r.imagePath = s(c, "image_path");
                int ci = c.getColumnIndex("confidence");
                r.confidence = ci >= 0 ? c.getFloat(ci) : 0f;
                r.createdAt = l(c, "created_at");
                out.add(r);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public void clearRecognitions() {
        List<String> paths = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT image_path FROM recognitions", null);
        try {
            while (c.moveToNext()) if (c.getString(0) != null) paths.add(c.getString(0));
        } finally {
            c.close();
        }
        getWritableDatabase().delete("recognitions", null, null);
        for (String path : paths) ImageTools.deleteFile(path);
    }

    public long addProductionCheck(Models.ProductionCheck check) {
        ContentValues v = new ContentValues();
        v.put("entity_type", check.entityType);
        v.put("entity_id", check.entityId);
        v.put("title", check.title);
        v.put("machine_info", check.machineInfo);
        v.put("product_code", clean(check.productCode));
        v.put("status", check.status == null || check.status.length() == 0 ? "Uygun" : check.status);
        v.put("note", check.note);
        v.put("image_path", check.imagePath);
        v.put("confidence", check.confidence);
        v.put("created_at", check.createdAt == 0 ? System.currentTimeMillis() : check.createdAt);
        return getWritableDatabase().insert("production_checks", null, v);
    }

    public List<Models.ProductionCheck> listProductionChecks(int limit) {
        List<Models.ProductionCheck> out = new ArrayList<Models.ProductionCheck>();
        String sql = "SELECT * FROM production_checks ORDER BY created_at DESC";
        if (limit > 0) sql += " LIMIT " + limit;
        Cursor c = getReadableDatabase().rawQuery(sql, null);
        try {
            while (c.moveToNext()) out.add(readProductionCheck(c));
        } finally {
            c.close();
        }
        return out;
    }

    public List<Models.ProductionCheck> listChecksForProduct(String productCode) {
        List<Models.ProductionCheck> out = new ArrayList<Models.ProductionCheck>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM production_checks WHERE product_code=? ORDER BY created_at DESC",
                new String[]{productCode == null ? "" : productCode.trim()});
        try {
            while (c.moveToNext()) out.add(readProductionCheck(c));
        } finally {
            c.close();
        }
        return out;
    }

    private Models.ProductionCheck readProductionCheck(Cursor c) {
        Models.ProductionCheck check = new Models.ProductionCheck();
        check.id = l(c, "id");
        check.entityType = s(c, "entity_type");
        check.entityId = l(c, "entity_id");
        check.title = s(c, "title");
        check.machineInfo = s(c, "machine_info");
        check.productCode = s(c, "product_code");
        check.status = s(c, "status");
        check.note = s(c, "note");
        check.imagePath = s(c, "image_path");
        int ci = c.getColumnIndex("confidence");
        check.confidence = ci >= 0 ? c.getFloat(ci) : 0f;
        check.createdAt = l(c, "created_at");
        return check;
    }

    public void clearProductionChecks() {
        List<String> paths = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT image_path FROM production_checks WHERE image_path IS NOT NULL", null);
        try {
            while (c.moveToNext()) paths.add(c.getString(0));
        } finally {
            c.close();
        }
        getWritableDatabase().delete("production_checks", null, null);
        for (String path : paths) ImageTools.deleteFile(path);
    }

    public Models.Stats stats() {
        Models.Stats s = new Models.Stats();
        s.machines = count("machines");
        s.parts = count("parts");
        s.samples = count("samples");
        s.recognitions = count("recognitions");
        s.checks = count("production_checks");
        return s;
    }

    private int count(String table) {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + table, null);
        try {
            return c.moveToFirst() ? c.getInt(0) : 0;
        } finally {
            c.close();
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean notEmpty(String value) {
        return value != null && value.length() > 0;
    }
}