package com.mekotek.goz;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Small animated vector icon set; keeps the APK independent of icon fonts and downloads. */
public class IconView extends View {
    public static final int HOME = 1;
    public static final int CAMERA = 2;
    public static final int MACHINE = 3;
    public static final int GEAR = 4;
    public static final int SCAN = 5;
    public static final int HISTORY = 6;
    public static final int PLUS = 7;
    public static final int BACK = 8;
    public static final int IMAGE = 9;
    public static final int CHECK = 10;
    public static final int WARNING = 11;
    public static final int CHART = 12;
    public static final int BOX = 13;
    public static final int SEARCH = 14;
    public static final int EXPORT = 15;
    public static final int CHEVRON = 16;
    public static final int DELETE = 17;
    public static final int EDIT = 18;
    public static final int CLOSE = 19;
    public static final int DATASET = 20;
    public static final int LOCATION = 21;
    public static final int INFO = 22;
    public static final int SAVE = 23;
    public static final int FLASH = 24;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private int icon = CAMERA;
    private int color = 0xffd89a38;
    private boolean animated = false;
    private float phase = 0f;
    private ValueAnimator animator;

    public IconView(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public IconView icon(int icon) {
        this.icon = icon;
        invalidate();
        return this;
    }

    public IconView tint(int color) {
        this.color = color;
        invalidate();
        return this;
    }

    public IconView animated(boolean animated) {
        this.animated = animated;
        if (animated) startAnimation();
        else stopAnimation();
        return this;
    }

    private void startAnimation() {
        if (animator != null || !isAttachedToWindow()) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(icon == GEAR || icon == MACHINE ? 3600 : 1800);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                phase = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    private void stopAnimation() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animated) startAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desired = Ui.dp(getContext(), 28);
        setMeasuredDimension(resolveSize(desired, widthMeasureSpec), resolveSize(desired, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float scale = Math.min(w / 24f, h / 24f);
        canvas.save();
        canvas.translate((w - 24 * scale) / 2f, (h - 24 * scale) / 2f);
        canvas.scale(scale, scale);
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(color);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        float pulse = animated ? (float) Math.sin(phase * Math.PI * 2) : 0f;
        if (icon == CAMERA && animated) {
            canvas.scale(1f + pulse * 0.045f, 1f + pulse * 0.045f, 12f, 12f);
        }
        drawIcon(canvas);
        canvas.restore();
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2) {
        c.drawLine(x1, y1, x2, y2, paint);
    }

    private void circle(Canvas c, float cx, float cy, float r) {
        c.drawCircle(cx, cy, r, paint);
    }

    private void roundRect(Canvas c, float l, float t, float r, float b, float radius) {
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, paint);
    }

    private void drawIcon(Canvas c) {
        switch (icon) {
            case HOME:
                path.reset();
                path.moveTo(3, 11); path.lineTo(12, 3); path.lineTo(21, 11);
                path.moveTo(5.5f, 9.5f); path.lineTo(5.5f, 21); path.lineTo(18.5f, 21); path.lineTo(18.5f, 9.5f);
                path.moveTo(9.5f, 21); path.lineTo(9.5f, 14); path.lineTo(14.5f, 14); path.lineTo(14.5f, 21);
                c.drawPath(path, paint);
                break;
            case CAMERA:
                roundRect(c, 2.5f, 6, 21.5f, 20, 3);
                path.reset(); path.moveTo(7, 6); path.lineTo(8.7f, 3.5f); path.lineTo(15.3f, 3.5f); path.lineTo(17, 6);
                c.drawPath(path, paint);
                circle(c, 12, 13, 4.2f);
                paint.setStyle(Paint.Style.FILL);
                circle(c, 18.2f, 9.2f, 0.9f);
                break;
            case MACHINE:
                roundRect(c, 3, 3, 21, 17, 2);
                line(c, 3, 17, 21, 17); line(c, 6, 20, 6, 17); line(c, 18, 20, 18, 17);
                line(c, 7, 13, 7, 8); line(c, 17, 13, 17, 8);
                c.save(); c.rotate(phase * 360f, 12, 10.5f);
                circle(c, 12, 10.5f, 2.8f);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    line(c, 12 + (float) Math.cos(a) * 3.5f, 10.5f + (float) Math.sin(a) * 3.5f,
                            12 + (float) Math.cos(a) * 4.5f, 10.5f + (float) Math.sin(a) * 4.5f);
                }
                c.restore();
                break;
            case GEAR:
                c.save(); c.rotate(phase * 360f, 12, 12);
                circle(c, 12, 12, 3.3f);
                circle(c, 12, 12, 6.4f);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    line(c, 12 + (float) Math.cos(a) * 7f, 12 + (float) Math.sin(a) * 7f,
                            12 + (float) Math.cos(a) * 9.3f, 12 + (float) Math.sin(a) * 9.3f);
                }
                c.restore();
                break;
            case SCAN:
                path.reset();
                path.moveTo(3, 8); path.lineTo(3, 4); path.lineTo(7, 4);
                path.moveTo(17, 4); path.lineTo(21, 4); path.lineTo(21, 8);
                path.moveTo(21, 16); path.lineTo(21, 20); path.lineTo(17, 20);
                path.moveTo(7, 20); path.lineTo(3, 20); path.lineTo(3, 16);
                c.drawPath(path, paint);
                circle(c, 12, 12, 3.5f);
                if (animated) {
                    float y = 6 + phase * 12;
                    line(c, 5, y, 19, y);
                } else line(c, 6, 12, 18, 12);
                break;
            case HISTORY:
                c.save();
                c.rotate(animated ? phase * 360f : 0f, 12, 12);
                path.reset(); path.addArc(new RectF(3, 3, 21, 21), -80, 300);
                c.drawPath(path, paint);
                path.reset(); path.moveTo(3.7f, 4.3f); path.lineTo(3.5f, 9); path.lineTo(8.2f, 8.2f);
                c.drawPath(path, paint);
                c.restore();
                line(c, 12, 7, 12, 12); line(c, 12, 12, 16, 14);
                break;
            case PLUS:
                line(c, 12, 4, 12, 20); line(c, 4, 12, 20, 12);
                break;
            case BACK:
                line(c, 20, 12, 4, 12); path.reset(); path.moveTo(10, 6); path.lineTo(4, 12); path.lineTo(10, 18);
                c.drawPath(path, paint);
                break;
            case IMAGE:
                roundRect(c, 3, 3, 21, 21, 2.5f);
                circle(c, 8.5f, 8.5f, 1.5f);
                path.reset(); path.moveTo(4, 18); path.lineTo(9, 12.5f); path.lineTo(13, 16); path.lineTo(16, 13); path.lineTo(20, 18);
                c.drawPath(path, paint);
                break;
            case CHECK:
                circle(c, 12, 12, 9);
                path.reset(); path.moveTo(7.5f, 12.5f); path.lineTo(10.5f, 15.5f); path.lineTo(17, 8.5f);
                c.drawPath(path, paint);
                break;
            case WARNING:
                path.reset(); path.moveTo(12, 3); path.lineTo(22, 20); path.lineTo(2, 20); path.close();
                c.drawPath(path, paint);
                line(c, 12, 8.5f, 12, 13.5f);
                paint.setStyle(Paint.Style.FILL); circle(c, 12, 17, 0.9f);
                break;
            case CHART:
                line(c, 3, 20, 21, 20);
                paint.setStyle(Paint.Style.FILL);
                float base = animated ? 0.85f + 0.15f * (float) Math.sin(phase * Math.PI * 2) : 1f;
                c.drawRect(5, 20 - 7 * base, 8, 20, paint);
                c.drawRect(10.5f, 20 - 12 * base, 13.5f, 20, paint);
                c.drawRect(16, 20 - 16 * base, 19, 20, paint);
                break;
            case BOX:
                path.reset(); path.moveTo(12, 2.5f); path.lineTo(21, 7.5f); path.lineTo(21, 17); path.lineTo(12, 22); path.lineTo(3, 17); path.lineTo(3, 7.5f); path.close();
                path.moveTo(3, 7.5f); path.lineTo(12, 12.5f); path.lineTo(21, 7.5f);
                path.moveTo(12, 12.5f); path.lineTo(12, 22);
                path.moveTo(7.5f, 5); path.lineTo(7.5f, 10); path.lineTo(16.5f, 12.5f);
                c.drawPath(path, paint);
                break;
            case SEARCH:
                circle(c, 10.5f, 10.5f, 6.5f); line(c, 15.5f, 15.5f, 21, 21);
                break;
            case EXPORT:
                line(c, 12, 3, 12, 15); path.reset(); path.moveTo(7, 8); path.lineTo(12, 3); path.lineTo(17, 8);
                c.drawPath(path, paint);
                path.reset(); path.moveTo(4, 13); path.lineTo(4, 21); path.lineTo(20, 21); path.lineTo(20, 13);
                c.drawPath(path, paint);
                break;
            case CHEVRON:
                path.reset(); path.moveTo(9, 5); path.lineTo(16, 12); path.lineTo(9, 19);
                c.drawPath(path, paint);
                break;
            case DELETE:
                line(c, 4, 6, 20, 6); line(c, 9, 3, 15, 3);
                path.reset(); path.moveTo(6, 6); path.lineTo(7, 21); path.lineTo(17, 21); path.lineTo(18, 6);
                path.moveTo(10, 10); path.lineTo(10, 17); path.moveTo(14, 10); path.lineTo(14, 17);
                c.drawPath(path, paint);
                break;
            case EDIT:
                path.reset(); path.moveTo(4, 20); path.lineTo(7.5f, 19); path.lineTo(20, 6.5f); path.lineTo(17.5f, 4); path.lineTo(5, 16.5f); path.close();
                path.moveTo(15.5f, 6); path.lineTo(18, 8.5f);
                c.drawPath(path, paint);
                break;
            case CLOSE:
                line(c, 5, 5, 19, 19); line(c, 19, 5, 5, 19);
                break;
            case DATASET:
                roundRect(c, 3, 3, 21, 21, 2);
                line(c, 3, 9, 21, 9); line(c, 9, 9, 9, 21);
                paint.setStyle(Paint.Style.FILL);
                circle(c, 15, 15, 1.4f);
                break;
            case LOCATION:
                path.reset();
                path.moveTo(12, 21);
                path.cubicTo(7, 16, 4, 13, 4, 9);
                path.cubicTo(4, 4.8f, 7.6f, 2, 12, 2);
                path.cubicTo(16.4f, 2, 20, 4.8f, 20, 9);
                path.cubicTo(20, 13, 17, 16, 12, 21);
                c.drawPath(path, paint);
                circle(c, 12, 9, 2.3f);
                break;
            case INFO:
                circle(c, 12, 12, 9);
                line(c, 12, 11, 12, 17);
                paint.setStyle(Paint.Style.FILL); circle(c, 12, 7.5f, 0.9f);
                break;
            case FLASH:
                path.reset(); path.moveTo(13.5f, 2); path.lineTo(5, 13); path.lineTo(11, 13); path.lineTo(9.5f, 22); path.lineTo(19, 10); path.lineTo(13, 10); path.close();
                c.drawPath(path, paint);
                break;
            case SAVE:
                path.reset(); path.moveTo(4, 3); path.lineTo(17, 3); path.lineTo(21, 7); path.lineTo(21, 21); path.lineTo(4, 21); path.close();
                path.moveTo(7, 3); path.lineTo(7, 9); path.lineTo(16, 9); path.lineTo(16, 3);
                path.moveTo(7, 21); path.lineTo(7, 14); path.lineTo(17, 14); path.lineTo(17, 21);
                c.drawPath(path, paint);
                break;
            default:
                circle(c, 12, 12, 8);
        }
    }
}