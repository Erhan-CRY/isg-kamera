package com.mekotek.goz;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Guided dataset photo capture. The caller receives a local JPEG path. */
public class CameraActivity extends Activity implements CameraController.ErrorCallback {
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_HINT = "hint";
    public static final String EXTRA_PATH = "path";

    private CameraController camera;
    private FrameLayout review;
    private ImageView reviewImage;
    private TextView status;
    private CaptureButton captureButton;
    private String capturedPath;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff101214);
        Ui.applySystemInsets(root);

        android.view.TextureView texture = new android.view.TextureView(this);
        root.addView(texture, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(new GuideView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 18));
        top.setBackgroundColor(0x80000000);
        top.addView(Ui.iconButton(this, IconView.BACK, Ui.WHITE, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        LinearLayout titles = Ui.column(this);
        TextView title = Ui.text(this, getIntent().getStringExtra(EXTRA_TITLE) == null ?
                "Veri seti fotoğrafı" : getIntent().getStringExtra(EXTRA_TITLE), 17, Ui.WHITE, true);
        titles.addView(title);
        TextView subtitle = Ui.text(this, "MEKOTEK GÖZ · Kamera", 11, 0xffd7d9dd, false);
        Ui.margins(subtitle, 0, 2, 0, 0);
        titles.addView(subtitle);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = Ui.dp(this, 12);
        top.addView(titles, titleParams);
        final IconView flash = Ui.iconButton(this, IconView.FLASH, Ui.GOLD, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (camera != null && camera.hasFlash()) {
                    camera.toggleTorch();
                    ((IconView) v).tint(camera.isTorchOn() ? Ui.GOLD : Ui.WHITE);
                }
            }
        });
        top.addView(flash, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(top, topParams);

        LinearLayout bottom = Ui.column(this);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 24));
        bottom.setBackgroundColor(0xb0000000);
        String hint = getIntent().getStringExtra(EXTRA_HINT);
        status = Ui.text(this, hint == null ? "Nesneyi çerçevenin ortasına yerleştirin" : hint,
                13, 0xffe4e5e8, false);
        status.setGravity(Gravity.CENTER);
        bottom.addView(status);
        captureButton = new CaptureButton(this);
        LinearLayout.LayoutParams captureParams = new LinearLayout.LayoutParams(Ui.dp(this, 78), Ui.dp(this, 78));
        captureParams.topMargin = Ui.dp(this, 18);
        bottom.addView(captureButton, captureParams);
        TextView tip = Ui.text(this, "Net ve iyi ışıklı fotoğraflar daha doğru tanıma sağlar", 11,
                0xff9fa3aa, false);
        tip.setGravity(Gravity.CENTER);
        Ui.margins(tip, 0, 12, 0, 0);
        bottom.addView(tip);
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(bottom, bottomParams);

        review = new FrameLayout(this);
        review.setBackgroundColor(0xff101214);
        review.setVisibility(View.GONE);
        reviewImage = new ImageView(this);
        reviewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        review.addView(reviewImage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout reviewBar = Ui.row(this);
        reviewBar.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 26));
        reviewBar.setBackgroundColor(0xe6101214);
        View retake = Ui.outlineButton(this, "Yeniden çek", IconView.CAMERA, Ui.WHITE,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { hideReview(); }
                });
        View use = Ui.button(this, "Fotoğrafı kullan", IconView.CHECK, Ui.GOLD, Ui.CHARCOAL,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { usePhoto(); }
                });
        reviewBar.addView(retake, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams useParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        useParams.leftMargin = Ui.dp(this, 12);
        reviewBar.addView(use, useParams);
        review.addView(reviewBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        root.addView(review, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final View shutter = new View(this);
        shutter.setBackgroundColor(Ui.WHITE);
        shutter.setAlpha(0f);
        shutter.setTag("shutter");
        root.addView(shutter, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        camera = new CameraController(this, texture, this);
        captureButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { takePicture(); }
        });
    }

    private void takePicture() {
        if (busy) return;
        busy = true;
        captureButton.setBusy(true);
        status.setText("Fotoğraf işleniyor…");
        View shutter = ((ViewGroup) captureButton.getRootView()).findViewWithTag("shutter");
        if (shutter != null) {
            shutter.setAlpha(0.82f);
            shutter.animate().alpha(0f).setDuration(260).start();
        }
        camera.capture(new CameraController.CaptureCallback() {
            @Override public void onCapture(byte[] jpeg) {
                capturedPath = ImageTools.saveBytes(jpeg, ImageTools.captureDir(), "capture");
                if (capturedPath == null) {
                    onError("Fotoğraf kaydedilemedi.");
                    return;
                }
                Bitmap bitmap = ImageTools.decodeFile(capturedPath, 1400);
                if (bitmap == null) {
                    onError("Fotoğraf okunamadı.");
                    return;
                }
                reviewImage.setImageBitmap(bitmap);
                review.setVisibility(View.VISIBLE);
                review.setAlpha(0f);
                review.animate().alpha(1f).setDuration(200).start();
                busy = false;
                captureButton.setBusy(false);
            }
            @Override public void onError(String message) {
                busy = false;
                captureButton.setBusy(false);
                status.setText("Nesneyi çerçeveye ortalayın");
                Ui.toast(CameraActivity.this, message);
            }
        });
    }

    private void hideReview() {
        review.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            @Override public void run() {
                review.setVisibility(View.GONE);
                review.setAlpha(1f);
                reviewImage.setImageDrawable(null);
            }
        }).start();
        if (capturedPath != null) ImageTools.deleteFile(capturedPath);
        capturedPath = null;
    }

    private void usePhoto() {
        if (capturedPath == null) return;
        Intent result = new Intent();
        result.putExtra(EXTRA_PATH, capturedPath);
        setResult(RESULT_OK, result);
        finish();
    }

    @Override public void onCameraError(String message) {
        status.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override protected void onStart() {
        super.onStart();
        if (camera != null) camera.start();
    }

    @Override protected void onStop() {
        if (camera != null) camera.stop();
        super.onStop();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 41) {
            if (grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                camera.start();
            } else {
                onCameraError("Kamera izni verilmedi. Veri seti oluşturmak için izin gereklidir.");
            }
        }
    }

    private static class GuideView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        GuideView(Activity activity) { super(activity); }
        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float side = Math.min(w * 0.80f, h * 0.44f);
            float left = (w - side) / 2f;
            float top = h * 0.25f;
            float right = left + side;
            float bottom = top + side;
            paint.setColor(0x77000000);
            canvas.drawRect(0, 0, w, top, paint);
            canvas.drawRect(0, top, left, bottom, paint);
            canvas.drawRect(right, top, w, bottom, paint);
            canvas.drawRect(0, bottom, w, h, paint);
            paint.setColor(Ui.GOLD);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 3));
            paint.setStrokeCap(Paint.Cap.ROUND);
            float len = Ui.dp(getContext(), 28);
            float r = Ui.dp(getContext(), 14);
            canvas.drawArc(new RectF(left, top, left + r * 2, top + r * 2), 180, 90, false, paint);
            canvas.drawLine(left + r, top, left + len, top, paint);
            canvas.drawLine(left, top + r, left, top + len, paint);
            canvas.drawArc(new RectF(right - r * 2, top, right, top + r * 2), 270, 90, false, paint);
            canvas.drawLine(right - r, top, right - len, top, paint);
            canvas.drawLine(right, top + r, right, top + len, paint);
            canvas.drawArc(new RectF(left, bottom - r * 2, left + r * 2, bottom), 90, 90, false, paint);
            canvas.drawLine(left, bottom - r, left, bottom - len, paint);
            canvas.drawLine(left + r, bottom, left + len, bottom, paint);
            canvas.drawArc(new RectF(right - r * 2, bottom - r * 2, right, bottom), 0, 90, false, paint);
            canvas.drawLine(right, bottom - r, right, bottom - len, paint);
            canvas.drawLine(right - r, bottom, right - len, bottom, paint);
        }
    }

    private static class CaptureButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean busy;
        CaptureButton(Activity activity) { super(activity); }
        void setBusy(boolean busy) { this.busy = busy; setEnabled(!busy); invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 4));
            paint.setColor(Ui.GOLD);
            canvas.drawCircle(cx, cy, getWidth() * 0.44f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(busy ? 0xff8d8d8d : Ui.WHITE);
            canvas.drawCircle(cx, cy, getWidth() * 0.34f, paint);
            if (busy) {
                paint.setColor(Ui.GOLD);
                canvas.drawCircle(cx, cy, getWidth() * 0.12f, paint);
            }
        }
    }
}