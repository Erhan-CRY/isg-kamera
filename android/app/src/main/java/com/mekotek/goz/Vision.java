package com.mekotek.goz;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline visual fingerprint engine.
 *
 * A sample is represented by color distribution, spatial color, HOG edge structure,
 * local binary texture and a perceptual hash. This is intentionally small enough to
 * run on a phone without a network connection and is designed for controlled factory
 * views of the same machine or part.
 */
public final class Vision {
    private static final int MAGIC = 0x4d4b4732; // MKG2
    private static final int COLOR_BINS = 8 * 4 * 4;
    private static final int SPATIAL_BINS = 4 * 4 * 6;
    private static final int HOG_BINS = 4 * 4 * 9;
    private static final int LBP_BINS = 4 * 4 * 10;
    private static final int VECTOR_SIZE = COLOR_BINS + SPATIAL_BINS + HOG_BINS + LBP_BINS;

    private Vision() { }

    public static class Feature {
        final float[] values;
        final long hash;

        Feature(float[] values, long hash) {
            this.values = values;
            this.hash = hash;
        }
    }

    public static byte[] trainingFeatures(Bitmap bitmap) {
        if (bitmap == null) return null;
        List<Feature> features = new ArrayList<Feature>();
        Bitmap square = ImageTools.squareCrop(bitmap);
        Bitmap full = ImageTools.fitSquare(bitmap);
        if (square != null) features.add(extract(square));
        if (full != null) features.add(extract(full));
        if (square != null) {
            Bitmap flipped = flipHorizontal(square);
            features.add(extract(flipped));
            flipped.recycle();
        }
        if (square != null) square.recycle();
        if (full != null && full != bitmap) full.recycle();
        return encode(features);
    }

    public static List<Feature> queryFeatures(Bitmap bitmap) {
        List<Feature> features = new ArrayList<Feature>();
        if (bitmap == null) return features;
        Bitmap square = ImageTools.squareCrop(bitmap);
        Bitmap full = ImageTools.fitSquare(bitmap);
        if (square != null) features.add(extract(square));
        if (full != null) features.add(extract(full));
        return features;
    }

    public static List<Models.Match> recognize(Bitmap bitmap, List<Models.Sample> samples) {
        List<Feature> query = queryFeatures(bitmap);
        Map<String, Models.Match> grouped = new HashMap<String, Models.Match>();
        if (query.isEmpty() || samples == null) return new ArrayList<Models.Match>();
        for (Models.Sample sample : samples) {
            List<Feature> stored = decode(sample.features);
            if (stored.isEmpty()) continue;
            float best = 0f;
            for (Feature a : query) {
                for (Feature b : stored) best = Math.max(best, similarity(a, b));
            }
            String key = sample.entityType + ":" + sample.entityId;
            Models.Match match = grouped.get(key);
            if (match == null) {
                match = new Models.Match();
                match.entityType = sample.entityType;
                match.entityId = sample.entityId;
                match.sampleId = sample.id;
                match.imagePath = sample.imagePath;
                match.score = best;
                match.secondScore = 0f;
                match.supportingSamples = best >= 0.52f ? 1 : 0;
                grouped.put(key, match);
            } else {
                if (best > match.score) {
                    match.secondScore = match.score;
                    match.score = best;
                    match.sampleId = sample.id;
                    match.imagePath = sample.imagePath;
                } else if (best > match.secondScore) {
                    match.secondScore = best;
                }
                if (best >= 0.52f) match.supportingSamples++;
            }
        }
        List<Models.Match> result = new ArrayList<Models.Match>(grouped.values());
        for (Models.Match match : result) {
            if (match.supportingSamples > 1) {
                match.score = Math.min(0.99f, match.score + Math.min(0.03f,
                        0.01f * (match.supportingSamples - 1)));
            }
        }
        Collections.sort(result, new Comparator<Models.Match>() {
            @Override
            public int compare(Models.Match a, Models.Match b) {
                return a.score < b.score ? 1 : (a.score > b.score ? -1 : 0);
            }
        });
        if (result.size() > 8) return new ArrayList<Models.Match>(result.subList(0, 8));
        return result;
    }

    private static Feature extract(Bitmap source) {
        Bitmap bitmap = source.getWidth() == 128 && source.getHeight() == 128
                ? source : Bitmap.createScaledBitmap(source, 128, 128, true);
        int[] pixels = new int[128 * 128];
        bitmap.getPixels(pixels, 0, 128, 0, 0, 128, 128);
        float[] vector = new float[VECTOR_SIZE];
        float[] gray = new float[128 * 128];
        float[] hsv = new float[3];
        int offset = 0;
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                int color = pixels[y * 128 + x];
                int r = Color.red(color);
                int g = Color.green(color);
                int b = Color.blue(color);
                gray[y * 128 + x] = (r * 0.299f + g * 0.587f + b * 0.114f) / 255f;
                Color.RGBToHSV(r, g, b, hsv);
                int hb = Math.min(7, (int) (hsv[0] / 45f));
                int sb = Math.min(3, (int) (hsv[1] * 4f));
                int vb = Math.min(3, (int) (hsv[2] * 4f));
                if (hsv[1] < 0.14f) {
                    for (int h = 0; h < 8; h++) vector[h * 16 + sb * 4 + vb] += 1f / 8f;
                } else {
                    vector[hb * 16 + sb * 4 + vb] += 1f;
                }
            }
        }
        normalizeHistogram(vector, 0, COLOR_BINS);
        offset += COLOR_BINS;

        // Spatial color moments: 4x4 grid, RGB mean + standard deviation.
        int cell = 32;
        for (int cy = 0; cy < 4; cy++) {
            for (int cx = 0; cx < 4; cx++) {
                double[] sum = new double[3];
                double[] sq = new double[3];
                for (int y = cy * cell; y < (cy + 1) * cell; y++) {
                    for (int x = cx * cell; x < (cx + 1) * cell; x++) {
                        int color = pixels[y * 128 + x];
                        int[] rgb = new int[]{Color.red(color), Color.green(color), Color.blue(color)};
                        for (int k = 0; k < 3; k++) {
                            double value = rgb[k] / 255.0;
                            sum[k] += value;
                            sq[k] += value * value;
                        }
                    }
                }
                int base = offset + (cy * 4 + cx) * 6;
                for (int k = 0; k < 3; k++) {
                    double mean = sum[k] / (cell * cell);
                    double variance = Math.max(0, sq[k] / (cell * cell) - mean * mean);
                    vector[base + k] = (float) mean;
                    vector[base + 3 + k] = (float) Math.min(1.0, Math.sqrt(variance) * 2.2);
                }
            }
        }
        offset += SPATIAL_BINS;

        // HOG: 4x4 cells, nine unsigned gradient orientations.
        float[] magnitude = new float[128 * 128];
        float[] orientation = new float[128 * 128];
        for (int y = 1; y < 127; y++) {
            for (int x = 1; x < 127; x++) {
                float gx = gray[y * 128 + x + 1] - gray[y * 128 + x - 1];
                float gy = gray[(y + 1) * 128 + x] - gray[(y - 1) * 128 + x];
                magnitude[y * 128 + x] = (float) Math.sqrt(gx * gx + gy * gy);
                double angle = Math.toDegrees(Math.atan2(gy, gx));
                if (angle < 0) angle += 180.0;
                if (angle >= 180.0) angle -= 180.0;
                orientation[y * 128 + x] = (float) angle;
            }
        }
        for (int cy = 0; cy < 4; cy++) {
            for (int cx = 0; cx < 4; cx++) {
                int base = offset + (cy * 4 + cx) * 9;
                for (int y = cy * 32 + 1; y < (cy + 1) * 32 - 1; y++) {
                    for (int x = cx * 32 + 1; x < (cx + 1) * 32 - 1; x++) {
                        int index = y * 128 + x;
                        int bin = Math.min(8, (int) (orientation[index] / 20f));
                        vector[base + bin] += magnitude[index];
                    }
                }
                normalizeHistogram(vector, base, 9);
            }
        }
        offset += HOG_BINS;

        // Local binary pattern histograms for surface texture.
        int[] dx = new int[]{1, 1, 0, -1, -1, -1, 0, 1};
        int[] dy = new int[]{0, 1, 1, 1, 0, -1, -1, -1};
        for (int cy = 0; cy < 4; cy++) {
            for (int cx = 0; cx < 4; cx++) {
                int base = offset + (cy * 4 + cx) * 10;
                for (int y = cy * 32 + 2; y < (cy + 1) * 32 - 2; y++) {
                    for (int x = cx * 32 + 2; x < (cx + 1) * 32 - 2; x++) {
                        float center = gray[y * 128 + x];
                        int code = 0;
                        for (int k = 0; k < 8; k++) {
                            float neighbor = gray[(y + dy[k]) * 128 + x + dx[k]];
                            if (neighbor >= center) code |= 1 << k;
                        }
                        int transitions = 0;
                        for (int k = 0; k < 8; k++) {
                            int a = (code >> k) & 1;
                            int b = (code >> ((k + 1) % 8)) & 1;
                            if (a != b) transitions++;
                        }
                        int bin;
                        if (transitions <= 2) bin = Math.min(8, Integer.bitCount(code));
                        else bin = 9;
                        vector[base + bin] += 1f;
                    }
                }
                normalizeHistogram(vector, base, 10);
            }
        }

        long hash = differenceHash(bitmap);
        if (bitmap != source) bitmap.recycle();
        return new Feature(vector, hash);
    }

    private static long differenceHash(Bitmap bitmap) {
        Bitmap small = Bitmap.createScaledBitmap(bitmap, 9, 8, true);
        int[] pixels = new int[72];
        small.getPixels(pixels, 0, 9, 0, 0, 9, 8);
        long hash = 0;
        int bit = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int a = pixels[y * 9 + x];
                int b = pixels[y * 9 + x + 1];
                int ga = Color.red(a) * 3 + Color.green(a) * 6 + Color.blue(a);
                int gb = Color.red(b) * 3 + Color.green(b) * 6 + Color.blue(b);
                if (ga < gb) hash |= 1L << bit;
                bit++;
            }
        }
        if (small != bitmap) small.recycle();
        return hash;
    }

    private static Bitmap flipHorizontal(Bitmap source) {
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.postScale(-1, 1);
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private static void normalizeHistogram(float[] values, int offset, int length) {
        double sum = 0;
        for (int i = offset; i < offset + length; i++) sum += Math.max(0, values[i]);
        if (sum <= 0) return;
        for (int i = offset; i < offset + length; i++) values[i] = (float) (Math.max(0, values[i]) / sum);
    }

    private static double intersection(float[] a, int aOffset, float[] b, int bOffset, int length) {
        double value = 0;
        for (int i = 0; i < length; i++) value += Math.min(a[aOffset + i], b[bOffset + i]);
        return value;
    }

    private static double cosine(float[] a, int aOffset, float[] b, int bOffset, int length) {
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < length; i++) {
            double x = a[aOffset + i];
            double y = b[bOffset + i];
            dot += x * y;
            aa += x * x;
            bb += y * y;
        }
        if (aa <= 0 || bb <= 0) return 0;
        return dot / Math.sqrt(aa * bb);
    }

    private static float similarity(Feature a, Feature b) {
        double color = intersection(a.values, 0, b.values, 0, COLOR_BINS);
        double spatial = cosine(a.values, COLOR_BINS, b.values, COLOR_BINS, SPATIAL_BINS);
        double hog = cosine(a.values, COLOR_BINS + SPATIAL_BINS,
                b.values, COLOR_BINS + SPATIAL_BINS, HOG_BINS);
        // LBP histograms are normalized per spatial cell; average the 16 cell
        // intersections so this component stays in the same 0..1 range as color.
        double texture = intersection(a.values, COLOR_BINS + SPATIAL_BINS + HOG_BINS,
                b.values, COLOR_BINS + SPATIAL_BINS + HOG_BINS, LBP_BINS) / (LBP_BINS / 10.0);
        int distance = Long.bitCount(a.hash ^ b.hash);
        double hash = 1.0 - distance / 64.0;
        spatial = Math.max(0, (spatial - 0.45) / 0.55);
        hog = Math.max(0, (hog - 0.35) / 0.65);
        double score = color * 0.18 + spatial * 0.20 + hog * 0.30 + texture * 0.22 + hash * 0.10;
        return (float) Math.max(0, Math.min(1, score));
    }

    private static byte[] encode(List<Feature> features) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(features.size());
            for (Feature feature : features) {
                out.writeLong(feature.hash);
                out.writeInt(feature.values.length);
                for (float value : feature.values) out.writeFloat(value);
            }
            out.flush();
            return bytes.toByteArray();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static List<Feature> decode(byte[] data) {
        List<Feature> features = new ArrayList<Feature>();
        if (data == null || data.length < 8) return features;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            if (in.readInt() != MAGIC) return features;
            int count = Math.min(12, in.readInt());
            for (int n = 0; n < count; n++) {
                long hash = in.readLong();
                int length = in.readInt();
                if (length != VECTOR_SIZE || length < 0 || length > 4096) break;
                float[] values = new float[length];
                for (int i = 0; i < length; i++) values[i] = in.readFloat();
                features.add(new Feature(values, hash));
            }
        } catch (Exception ignored) { }
        return features;
    }

    public static int percent(float score) {
        return Math.max(0, Math.min(99, Math.round(score * 100f)));
    }
}