package com.mekotek.goz;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** ZIP backup/restore and CSV reporting through Android's Storage Access Framework. */
public final class DatasetExporter {
    public interface Callback {
        void done(boolean ok, String message);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private DatasetExporter() { }

    public static void exportZip(final Context context, final Uri uri, final Db db,
                                 final Callback callback) {
        new Thread(new Runnable() {
            @Override public void run() {
                String message;
                boolean ok = false;
                try {
                    JSONObject root = new JSONObject();
                    root.put("format", "mekotek-goz-dataset");
                    root.put("version", 1);
                    root.put("exported_at", System.currentTimeMillis());
                    JSONArray machines = new JSONArray();
                    for (Models.Machine m : db.listMachines(null)) {
                        JSONObject o = new JSONObject();
                        o.put("id", m.id).put("name", m.name).put("code", m.code)
                                .put("location", m.location).put("description", m.description)
                                .put("notes", m.notes).put("created_at", m.createdAt)
                                .put("updated_at", m.updatedAt);
                        machines.put(o);
                    }
                    root.put("machines", machines);
                    JSONArray parts = new JSONArray();
                    for (Models.Part p : db.listAllParts()) {
                        JSONObject o = new JSONObject();
                        o.put("id", p.id).put("machine_id", p.machineId).put("name", p.name)
                                .put("code", p.code).put("description", p.description)
                                .put("usage_info", p.usageInfo).put("maintenance_info", p.maintenanceInfo)
                                .put("criticality", p.criticality).put("created_at", p.createdAt)
                                .put("updated_at", p.updatedAt);
                        parts.put(o);
                    }
                    root.put("parts", parts);

                    OutputStream raw = context.getContentResolver().openOutputStream(uri);
                    if (raw == null) throw new IllegalStateException("Dosya açılamadı");
                    ZipOutputStream zip = new ZipOutputStream(raw);
                    zip.setLevel(6);
                    Map<String, String> written = new HashMap<String, String>();
                    for (Models.Machine m : db.listMachines(null)) {
                        if (notEmpty(m.coverPath) && new File(m.coverPath).exists()) {
                            String name = imageName("cover_m_" + m.id, m.coverPath);
                            addImage(zip, written, m.coverPath, name);
                            for (int i = 0; i < machines.length(); i++) {
                                JSONObject o = machines.getJSONObject(i);
                                if (o.getLong("id") == m.id) o.put("cover_file", "images/" + name);
                            }
                        }
                    }
                    for (Models.Part p : db.listAllParts()) {
                        if (notEmpty(p.coverPath) && new File(p.coverPath).exists()) {
                            String name = imageName("cover_p_" + p.id, p.coverPath);
                            addImage(zip, written, p.coverPath, name);
                            for (int i = 0; i < parts.length(); i++) {
                                JSONObject o = parts.getJSONObject(i);
                                if (o.getLong("id") == p.id) o.put("cover_file", "images/" + name);
                            }
                        }
                    }
                    JSONArray samples = new JSONArray();
                    for (Models.Sample s : db.listAllSamples()) {
                        JSONObject o = new JSONObject();
                        o.put("id", s.id).put("entity_type", s.entityType).put("entity_id", s.entityId)
                                .put("created_at", s.createdAt);
                        if (s.features != null) o.put("features", Base64.encodeToString(s.features, Base64.NO_WRAP));
                        if (notEmpty(s.imagePath) && new File(s.imagePath).exists()) {
                            String name = imageName("sample_" + s.id, s.imagePath);
                            addImage(zip, written, s.imagePath, name);
                            o.put("image_file", "images/" + name);
                        }
                        samples.put(o);
                    }
                    root.put("samples", samples);
                    JSONArray recognitions = new JSONArray();
                    for (Models.Recognition r : db.listRecognitions(0)) {
                        JSONObject o = new JSONObject();
                        o.put("entity_type", r.entityType).put("entity_id", r.entityId)
                                .put("title", r.title).put("subtitle", r.subtitle)
                                .put("details", r.details).put("confidence", r.confidence)
                                .put("created_at", r.createdAt);
                        if (notEmpty(r.imagePath) && new File(r.imagePath).exists()) {
                            String name = imageName("recognition_" + r.id, r.imagePath);
                            addImage(zip, written, r.imagePath, name);
                            o.put("image_file", "images/" + name);
                        }
                        recognitions.put(o);
                    }
                    root.put("recognitions", recognitions);
                    JSONArray checks = new JSONArray();
                    for (Models.ProductionCheck check : db.listProductionChecks(0)) {
                        JSONObject o = new JSONObject();
                        o.put("entity_type", check.entityType).put("entity_id", check.entityId)
                                .put("title", check.title).put("machine_info", check.machineInfo)
                                .put("product_code", check.productCode).put("status", check.status)
                                .put("note", check.note).put("confidence", check.confidence)
                                .put("created_at", check.createdAt);
                        if (notEmpty(check.imagePath) && new File(check.imagePath).exists()) {
                            String name = imageName("check_" + check.id, check.imagePath);
                            addImage(zip, written, check.imagePath, name);
                            o.put("image_file", "images/" + name);
                        }
                        checks.put(o);
                    }
                    root.put("production_checks", checks);
                    zip.putNextEntry(new ZipEntry("data.json"));
                    zip.write(root.toString(2).getBytes("UTF-8"));
                    zip.closeEntry();
                    zip.finish();
                    zip.close();
                    ok = true;
                    message = "Yedek hazır: " + db.stats().machines + " makine, " +
                            db.stats().parts + " parça, " + db.stats().samples + " fotoğraf.";
                } catch (Exception ex) {
                    message = "Dışa aktarma başarısız: " + ex.getMessage();
                }
                final boolean result = ok;
                final String text = message;
                MAIN.post(new Runnable() {
                    @Override public void run() { callback.done(result, text); }
                });
            }
        }).start();
    }

    public static void importZip(final Context context, final Uri uri, final Db db,
                                 final Callback callback) {
        new Thread(new Runnable() {
            @Override public void run() {
                File temp = null;
                boolean ok = false;
                String message;
                try {
                    temp = new File(context.getCacheDir(), "import_" + System.currentTimeMillis());
                    if (!temp.mkdirs()) throw new IllegalStateException("Geçici klasör oluşturulamadı");
                    InputStream input = context.getContentResolver().openInputStream(uri);
                    if (input == null) throw new IllegalStateException("Dosya açılamadı");
                    ZipInputStream zip = new ZipInputStream(input);
                    ZipEntry entry;
                    byte[] buffer = new byte[16384];
                    while ((entry = zip.getNextEntry()) != null) {
                        File out = new File(temp, entry.getName());
                        String root = temp.getCanonicalPath() + File.separator;
                        if (!out.getCanonicalPath().startsWith(root)) {
                            throw new SecurityException("Güvenli olmayan arşiv yolu");
                        }
                        if (entry.isDirectory()) {
                            out.mkdirs();
                        } else {
                            out.getParentFile().mkdirs();
                            FileOutputStream fos = new FileOutputStream(out);
                            int read;
                            while ((read = zip.read(buffer)) > 0) fos.write(buffer, 0, read);
                            fos.close();
                        }
                        zip.closeEntry();
                    }
                    zip.close();
                    File jsonFile = new File(temp, "data.json");
                    if (!jsonFile.exists()) throw new IllegalArgumentException("Bu bir MEKOTEK GÖZ yedeği değil");
                    JSONObject root = new JSONObject(new String(readAll(jsonFile), "UTF-8"));
                    if (!"mekotek-goz-dataset".equals(root.optString("format"))) {
                        throw new IllegalArgumentException("Yedek biçimi tanınmadı");
                    }
                    Map<Long, Long> machineIds = new HashMap<Long, Long>();
                    Map<Long, Long> partIds = new HashMap<Long, Long>();
                    JSONArray machines = root.optJSONArray("machines");
                    int machineCount = 0;
                    if (machines != null) {
                        for (int i = 0; i < machines.length(); i++) {
                            JSONObject o = machines.getJSONObject(i);
                            Models.Machine m = new Models.Machine();
                            m.name = o.optString("name");
                            m.code = o.optString("code");
                            m.location = o.optString("location");
                            m.description = o.optString("description");
                            m.notes = o.optString("notes");
                            m.createdAt = o.optLong("created_at", System.currentTimeMillis());
                            long oldId = o.optLong("id");
                            m.id = db.saveMachine(m);
                            machineIds.put(oldId, m.id);
                            String cover = archiveFile(temp, o.optString("cover_file"));
                            if (cover != null) {
                                m.coverPath = copyTo(cover, ImageTools.entityDir(Models.TYPE_MACHINE, m.id), "cover");
                                db.saveMachine(m);
                            }
                            machineCount++;
                        }
                    }
                    JSONArray parts = root.optJSONArray("parts");
                    int partCount = 0;
                    if (parts != null) {
                        for (int i = 0; i < parts.length(); i++) {
                            JSONObject o = parts.getJSONObject(i);
                            Long newMachine = machineIds.get(o.optLong("machine_id"));
                            if (newMachine == null) continue;
                            Models.Part p = new Models.Part();
                            p.machineId = newMachine;
                            p.name = o.optString("name");
                            p.code = o.optString("code");
                            p.description = o.optString("description");
                            p.usageInfo = o.optString("usage_info");
                            p.maintenanceInfo = o.optString("maintenance_info");
                            p.criticality = o.optString("criticality", "Normal");
                            long oldId = o.optLong("id");
                            p.id = db.savePart(p);
                            partIds.put(oldId, p.id);
                            String cover = archiveFile(temp, o.optString("cover_file"));
                            if (cover != null) {
                                p.coverPath = copyTo(cover, ImageTools.entityDir(Models.TYPE_PART, p.id), "cover");
                                db.savePart(p);
                            }
                            partCount++;
                        }
                    }
                    JSONArray samples = root.optJSONArray("samples");
                    int sampleCount = 0;
                    if (samples != null) {
                        for (int i = 0; i < samples.length(); i++) {
                            JSONObject o = samples.getJSONObject(i);
                            String type = o.optString("entity_type");
                            Long newEntity = Models.TYPE_MACHINE.equals(type)
                                    ? machineIds.get(o.optLong("entity_id"))
                                    : partIds.get(o.optLong("entity_id"));
                            if (newEntity == null) continue;
                            String image = archiveFile(temp, o.optString("image_file"));
                            if (image == null) continue;
                            String path = copyTo(image, ImageTools.entityDir(type, newEntity), "sample");
                            byte[] features = null;
                            String encoded = o.optString("features");
                            if (encoded.length() > 0) {
                                try { features = Base64.decode(encoded, Base64.NO_WRAP); } catch (Exception ignored) { }
                            }
                            if (features == null) {
                                android.graphics.Bitmap bitmap = ImageTools.decodeFile(path, 640);
                                if (bitmap != null) {
                                    features = Vision.trainingFeatures(bitmap);
                                    bitmap.recycle();
                                }
                            }
                            db.addSample(type, newEntity, path, features);
                            sampleCount++;
                        }
                    }
                    JSONArray recognitions = root.optJSONArray("recognitions");
                    if (recognitions != null) {
                        for (int i = 0; i < recognitions.length(); i++) {
                            JSONObject o = recognitions.getJSONObject(i);
                            Models.Recognition r = new Models.Recognition();
                            r.entityType = o.optString("entity_type", Models.TYPE_UNKNOWN);
                            long oldEntity = o.optLong("entity_id", 0);
                            Long mappedEntity = Models.TYPE_MACHINE.equals(r.entityType)
                                    ? machineIds.get(oldEntity) : partIds.get(oldEntity);
                            r.entityId = mappedEntity == null ? 0 : mappedEntity;
                            r.title = o.optString("title");
                            r.subtitle = o.optString("subtitle");
                            r.details = o.optString("details");
                            r.confidence = (float) o.optDouble("confidence", 0);
                            r.createdAt = o.optLong("created_at", System.currentTimeMillis());
                            String image = archiveFile(temp, o.optString("image_file"));
                            if (image != null) r.imagePath = copyTo(image, ImageTools.recognitionDir(), "scan");
                            db.addRecognition(r);
                        }
                    }
                    JSONArray checks = root.optJSONArray("production_checks");
                    int checkCount = 0;
                    if (checks != null) {
                        for (int i = 0; i < checks.length(); i++) {
                            JSONObject o = checks.getJSONObject(i);
                            Models.ProductionCheck check = new Models.ProductionCheck();
                            check.entityType = o.optString("entity_type", Models.TYPE_UNKNOWN);
                            long oldEntity = o.optLong("entity_id", 0);
                            Long mappedEntity = Models.TYPE_MACHINE.equals(check.entityType)
                                    ? machineIds.get(oldEntity) : partIds.get(oldEntity);
                            check.entityId = mappedEntity == null ? 0 : mappedEntity;
                            check.title = o.optString("title");
                            check.machineInfo = o.optString("machine_info");
                            check.productCode = o.optString("product_code");
                            check.status = o.optString("status", "Uygun");
                            check.note = o.optString("note");
                            check.confidence = (float) o.optDouble("confidence", 0);
                            check.createdAt = o.optLong("created_at", System.currentTimeMillis());
                            String image = archiveFile(temp, o.optString("image_file"));
                            if (image != null) {
                                check.imagePath = copyTo(image, ImageTools.recognitionDir(), "check");
                            }
                            db.addProductionCheck(check);
                            checkCount++;
                        }
                    }
                    ok = true;
                    message = "İçe aktarıldı: " + machineCount + " makine, " + partCount +
                            " parça, " + sampleCount + " eğitim fotoğrafı, " + checkCount +
                            " üretim kontrolü.";
                } catch (Exception ex) {
                    message = "İçe aktarma başarısız: " + ex.getMessage();
                } finally {
                    if (temp != null) deleteRecursive(temp);
                }
                final boolean result = ok;
                final String text = message;
                MAIN.post(new Runnable() {
                    @Override public void run() { callback.done(result, text); }
                });
            }
        }).start();
    }

    public static void exportCsv(final Context context, final Uri uri,
                                 final List<Models.Recognition> recognitions,
                                 final List<Models.ProductionCheck> checks,
                                 final Callback callback) {
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                String message;
                try {
                    OutputStream out = context.getContentResolver().openOutputStream(uri);
                    if (out == null) throw new IllegalStateException("Dosya açılamadı");
                    out.write(new byte[]{(byte) 0xef, (byte) 0xbb, (byte) 0xbf});
                    StringBuilder csv = new StringBuilder();
                    csv.append("Tarih;Tür;Kayıt / Ürün;Alt bilgi / Makine;Benzerlik / Durum;Ayrıntı\n");
                    for (Models.Recognition r : recognitions) {
                        csv.append(csv(r.createdAt == 0 ? "" : ImageTools.formatTime(r.createdAt))).append(';')
                                .append(csv("tanıma:" + r.entityType)).append(';').append(csv(r.title)).append(';')
                                .append(csv(r.subtitle)).append(';').append(csv("%" + Vision.percent(r.confidence))).append(';')
                                .append(csv(r.details)).append('\n');
                    }
                    if (checks != null) {
                        for (Models.ProductionCheck check : checks) {
                            csv.append(csv(ImageTools.formatTime(check.createdAt))).append(';')
                                    .append(csv("üretim kontrolü")).append(';')
                                    .append(csv(check.productCode.length() == 0 ? check.title :
                                            check.productCode + " · " + check.title)).append(';')
                                    .append(csv(check.machineInfo)).append(';').append(csv(check.status)).append(';')
                                    .append(csv(check.note)).append('\n');
                        }
                    }
                    out.write(csv.toString().getBytes("UTF-8"));
                    out.close();
                    ok = true;
                    message = "CSV raporu kaydedildi.";
                } catch (Exception ex) {
                    message = "Rapor kaydedilemedi: " + ex.getMessage();
                }
                final boolean result = ok;
                final String text = message;
                MAIN.post(new Runnable() {
                    @Override public void run() { callback.done(result, text); }
                });
            }
        }).start();
    }

    private static String csv(String value) {
        if (value == null) value = "";
        return "\"" + value.replace("\"", "\"").replace("\n", " ").replace("\r", " ") + "\"";
    }

    private static String imageName(String prefix, String path) {
        String ext = path.toLowerCase().endsWith(".png") ? ".png" : ".jpg";
        return prefix + ext;
    }

    private static void addImage(ZipOutputStream zip, Map<String, String> written,
                                 String path, String name) throws Exception {
        if (written.containsKey(name)) return;
        written.put(name, path);
        zip.putNextEntry(new ZipEntry("images/" + name));
        zip.write(ImageTools.readAll(new File(path)));
        zip.closeEntry();
    }

    private static String archiveFile(File temp, String path) {
        if (path == null || path.length() == 0) return null;
        File file = new File(temp, path);
        return file.exists() ? file.getAbsolutePath() : null;
    }

    private static String copyTo(String source, File directory, String prefix) {
        if (source == null) return null;
        File out = new File(directory, ImageTools.uniqueName(prefix));
        FileInputStream in = null;
        FileOutputStream fos = null;
        try {
            in = new FileInputStream(source);
            fos = new FileOutputStream(out);
            byte[] buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) > 0) fos.write(buffer, 0, read);
            return out.getAbsolutePath();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
            if (fos != null) try { fos.close(); } catch (Exception ignored) { }
        }
    }

    private static byte[] readAll(File file) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FileInputStream in = new FileInputStream(file);
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
        in.close();
        return out.toByteArray();
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursive(child);
        }
        file.delete();
    }

    private static boolean notEmpty(String value) {
        return value != null && value.length() > 0;
    }
}