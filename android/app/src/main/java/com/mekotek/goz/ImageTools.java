package com.mekotek.goz;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Image decoding, EXIF orientation, local dataset files and lightweight thumbnail loading. */
public final class ImageTools {
    private static Context app;
    private static LruCache<String, Bitmap> thumbnails;
    private static ExecutorService executor;
    private static Bitmap logo;
    private static Bitmap logoMark;

    private ImageTools() { }

    public static void init(Context context) {
        app = context.getApplicationContext();
        int memoryKb = ((ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE))
                .getMemoryClass() * 1024;
        thumbnails = new LruCache<String, Bitmap>(Math.max(4 * 1024, memoryKb / 10));
        executor = Executors.newFixedThreadPool(3);
    }

    public static File rootDir() {
        File dir = new File(app.getFilesDir(), "dataset");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File entityDir(String type, long id) {
        File dir = new File(rootDir(), type + "_" + id);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File captureDir() {
        File dir = new File(app.getCacheDir(), "captures");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File recognitionDir() {
        File dir = new File(app.getFilesDir(), "recognitions");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static String uniqueName(String prefix) {
        return prefix + "_" + new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date()) +
                "_" + Integer.toHexString((int) (Math.random() * 0xffffff)) + ".jpg";
    }

    public static String saveBytes(byte[] data, File directory, String prefix) {
        if (data == null || data.length == 0) return null;
        File out = new File(directory, uniqueName(prefix));
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(out);
            fos.write(data);
            fos.flush();
            return out.getAbsolutePath();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (fos != null) try { fos.close(); } catch (IOException ignored) { }
        }
    }

    /** Imports a camera image into the permanent dataset and bakes in EXIF rotation. */
    public static String importImage(String sourcePath, String type, long entityId) {
        if (sourcePath == null) return null;
        Bitmap bitmap = decodeFile(sourcePath, 1600);
        if (bitmap == null) return null;
        File out = new File(entityDir(type, entityId), uniqueName("sample"));
        String path = saveJpeg(bitmap, out, 92);
        if (path != null) {
            File source = new File(sourcePath);
            if (source.getAbsolutePath().contains(app.getCacheDir().getAbsolutePath())) source.delete();
        }
        return path;
    }

    public static String copyFile(String sourcePath, File directory, String prefix) {
        if (sourcePath == null) return null;
        File source = new File(sourcePath);
        if (!source.exists()) return null;
        File out = new File(directory, uniqueName(prefix));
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
            if (in != null) try { in.close(); } catch (IOException ignored) { }
            if (fos != null) try { fos.close(); } catch (IOException ignored) { }
        }
    }

    public static String saveJpeg(Bitmap bitmap, File out, int quality) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(out);
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos);
            fos.flush();
            return out.getAbsolutePath();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (fos != null) try { fos.close(); } catch (IOException ignored) { }
        }
    }

    public static Bitmap decodeFile(String path, int maxDimension) {
        if (path == null || path.length() == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            while (largest / sample > maxDimension * 2) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap raw = BitmapFactory.decodeFile(path, opts);
            if (raw == null) return null;
            Bitmap oriented = applyExif(path, raw);
            int w = oriented.getWidth();
            int h = oriented.getHeight();
            int max = Math.max(w, h);
            if (max > maxDimension) {
                float scale = maxDimension / (float) max;
                Bitmap scaled = Bitmap.createScaledBitmap(oriented, Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true);
                if (scaled != oriented) oriented.recycle();
                oriented = scaled;
            }
            return oriented;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap applyExif(String path, Bitmap bitmap) {
        try {
            ExifInterface exif = new ExifInterface(path);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix = new Matrix();
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) matrix.postRotate(90);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) matrix.postRotate(180);
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) matrix.postRotate(270);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) matrix.postScale(-1, 1);
            else if (orientation == ExifInterface.ORIENTATION_FLIP_VERTICAL) matrix.postScale(1, -1);
            else return bitmap;
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (Exception ignored) {
            return bitmap;
        }
    }

    public static Bitmap squareCrop(Bitmap source) {
        if (source == null) return null;
        int w = source.getWidth();
        int h = source.getHeight();
        int side = Math.min(w, h);
        int x = (w - side) / 2;
        int y = (h - side) / 2;
        Bitmap square = Bitmap.createBitmap(source, x, y, side, side);
        Bitmap scaled = Bitmap.createScaledBitmap(square, 128, 128, true);
        if (square != source && square != scaled) square.recycle();
        return scaled;
    }

    public static Bitmap fitSquare(Bitmap source) {
        if (source == null) return null;
        Bitmap scaled = Bitmap.createScaledBitmap(source, 128, 128, true);
        return scaled;
    }

    public static void loadInto(final ImageView view, final String path) {
        if (view == null) return;
        if (path == null || path.length() == 0) {
            view.setImageDrawable(null);
            view.setTag(null);
            return;
        }
        view.setTag(path);
        Bitmap cached = thumbnails != null ? thumbnails.get(path) : null;
        if (cached != null) {
            view.setImageDrawable(new RoundDrawable(cached, Ui.dp(view.getContext(), 14), false));
            return;
        }
        view.setImageDrawable(null);
        if (executor == null) return;
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = decodeFile(path, 420);
                if (bitmap == null) return;
                if (thumbnails != null) thumbnails.put(path, bitmap);
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        Object tag = view.getTag();
                        if (tag != null && tag.equals(path)) {
                            view.setAlpha(0f);
                            view.setImageDrawable(new RoundDrawable(bitmap, Ui.dp(view.getContext(), 14), false));
                            view.animate().alpha(1f).setDuration(180).start();
                        }
                    }
                });
            }
        });
    }

    public static Bitmap logo() {
        if (logo == null) logo = assetBitmap("logo.png");
        return logo;
    }

    public static Bitmap logoMark() {
        if (logoMark == null) logoMark = assetBitmap("logo_mark.png");
        return logoMark;
    }

    private static Bitmap assetBitmap(String name) {
        InputStream in = null;
        try {
            in = app.getAssets().open(name);
            return BitmapFactory.decodeStream(in);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
    }

    public static void deleteFile(String path) {
        if (path == null || path.length() == 0) return;
        try {
            File file = new File(path);
            String root = app.getFilesDir().getAbsolutePath();
            String cache = app.getCacheDir().getAbsolutePath();
            if (file.getAbsolutePath().startsWith(root) || file.getAbsolutePath().startsWith(cache)) {
                file.delete();
            }
        } catch (Exception ignored) { }
    }

    public static String formatTime(long time) {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm", new Locale("tr", "TR")).format(new Date(time));
    }

    public static String formatDate(long time) {
        return new SimpleDateFormat("dd MMM yyyy", new Locale("tr", "TR")).format(new Date(time));
    }

    /** Rounded bitmap drawable without external libraries. */
    public static class RoundDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float radius;
        private final Bitmap bitmap;

        public RoundDrawable(Bitmap bitmap, float radius, boolean circle) {
            this.bitmap = bitmap;
            this.radius = circle ? Math.max(bitmap.getWidth(), bitmap.getHeight()) / 2f : radius;
            paint.setShader(new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            if (bitmap == null) return;
            Rect bounds = getBounds();
            float scale = Math.max(bounds.width() / (float) bitmap.getWidth(),
                    bounds.height() / (float) bitmap.getHeight());
            float w = bitmap.getWidth() * scale;
            float h = bitmap.getHeight() * scale;
            canvas.save();
            canvas.translate(bounds.left - (w - bounds.width()) / 2f,
                    bounds.top - (h - bounds.height()) / 2f);
            canvas.scale(scale, scale);
            rect.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
            float r = radius / scale;
            canvas.drawRoundRect(rect, r, r, paint);
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return bitmap == null ? 1 : bitmap.getWidth(); }
        @Override public int getIntrinsicHeight() { return bitmap == null ? 1 : bitmap.getHeight(); }
    }

    /** Reads a short file into memory for export jobs. */
    public static byte[] readAll(File file) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] data = new byte[(int) file.length()];
            int offset = 0;
            while (offset < data.length) {
                int read = in.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
            return data;
        } catch (Exception ignored) {
            return new byte[0];
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
    }
}