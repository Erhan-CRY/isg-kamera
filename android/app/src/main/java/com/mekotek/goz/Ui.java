package com.mekotek.goz;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Programmatic design system: MEKOTEK charcoal, logo gold and vivid status colors. */
public final class Ui {
    public static final int CHARCOAL = 0xff383838;
    public static final int CHARCOAL_DARK = 0xff242628;
    public static final int GOLD = 0xffd89a38;
    public static final int GOLD_LIGHT = 0xfff4d49d;
    public static final int TEAL = 0xff00a896;
    public static final int BLUE = 0xff3478d4;
    public static final int ORANGE = 0xffed8b32;
    public static final int RED = 0xffd94b4b;
    public static final int GREEN = 0xff2b9b68;
    public static final int INK = 0xff202326;
    public static final int MUTED = 0xff737980;
    public static final int BACKGROUND = 0xfff5f6f9;
    public static final int LINE = 0xffe8e9ed;
    public static final int WHITE = 0xffffffff;

    private Ui() { }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static int sp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().scaledDensity);
    }

    public static TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value == null ? "" : value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.12f);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return view;
    }

    public static TextView title(Context context, String value) {
        return text(context, value, 24, INK, true);
    }

    public static TextView subtitle(Context context, String value) {
        return text(context, value, 14, MUTED, false);
    }

    public static TextView label(Context context, String value) {
        TextView view = text(context, value.toUpperCase(new java.util.Locale("tr", "TR")), 11, MUTED, true);
        view.setLetterSpacing(0.07f);
        return view;
    }

    public static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = column(context);
        card.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16));
        card.setBackground(rounded(context, WHITE, 20, LINE, 1));
        if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(context, 1));
        return card;
    }

    public static GradientDrawable rounded(Context context, int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0 && strokeDp > 0) drawable.setStroke(dp(context, strokeDp), strokeColor);
        return drawable;
    }

    public static GradientDrawable gradient(Context context, int start, int end, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static LinearLayout button(Context context, String label, int icon, int background,
                                      int foreground, View.OnClickListener listener) {
        LinearLayout button = row(context);
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(context, 50));
        button.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        button.setBackground(rounded(context, background, 15, 0, 0));
        if (Build.VERSION.SDK_INT >= 21) {
            button.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),
                    null, rounded(context, WHITE, 15, 0, 0)));
        }
        if (icon > 0) {
            IconView iconView = new IconView(context).icon(icon).tint(foreground);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22));
            ip.rightMargin = dp(context, 8);
            button.addView(iconView, ip);
        }
        TextView text = text(context, label, 15, foreground, true);
        button.addView(text);
        button.setOnClickListener(listener);
        press(button);
        return button;
    }

    public static LinearLayout outlineButton(Context context, String label, int icon, int color,
                                             View.OnClickListener listener) {
        LinearLayout button = row(context);
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(context, 48));
        button.setPadding(dp(context, 14), dp(context, 11), dp(context, 14), dp(context, 11));
        button.setBackground(rounded(context, WHITE, 14, color, 1.2f));
        if (icon > 0) {
            IconView iconView = new IconView(context).icon(icon).tint(color);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(context, 21), dp(context, 21));
            ip.rightMargin = dp(context, 7);
            button.addView(iconView, ip);
        }
        button.addView(text(context, label, 14, color, true));
        button.setOnClickListener(listener);
        press(button);
        return button;
    }

    public static IconView iconButton(Context context, int icon, int color, View.OnClickListener listener) {
        IconView view = new IconView(context).icon(icon).tint(color).animated(icon == IconView.GEAR);
        view.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8));
        view.setBackground(rounded(context, 0x12000000, 12, 0, 0));
        view.setOnClickListener(listener);
        press(view);
        return view;
    }

    public static EditText input(Context context, String hint, boolean multiLine) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setTextSize(15);
        input.setTextColor(INK);
        input.setHintTextColor(0xff9ba0a7);
        input.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        input.setBackground(rounded(context, WHITE, 13, LINE, 1));
        if (multiLine) {
            input.setMinLines(3);
            input.setGravity(Gravity.TOP);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            input.setSingleLine(true);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        return input;
    }

    public static TextView chip(Context context, String value, int color) {
        TextView chip = text(context, value, 11, color, true);
        chip.setPadding(dp(context, 9), dp(context, 5), dp(context, 9), dp(context, 5));
        chip.setBackground(rounded(context, (color & 0x00ffffff) | 0x16000000, 20, 0, 0));
        return chip;
    }

    public static LinearLayout statCard(Context context, int icon, int color, int value, String label) {
        LinearLayout card = column(context);
        card.setPadding(dp(context, 14), dp(context, 14), dp(context, 14), dp(context, 14));
        card.setBackground(rounded(context, WHITE, 18, LINE, 1));
        LinearLayout top = row(context);
        IconView iv = new IconView(context).icon(icon).tint(color).animated(true);
        top.addView(iv, new LinearLayout.LayoutParams(dp(context, 25), dp(context, 25)));
        View spacer = new View(context);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        final TextView number = text(context, "0", 25, INK, true);
        number.setGravity(Gravity.RIGHT);
        top.addView(number);
        card.addView(top);
        TextView caption = text(context, label, 12, MUTED, false);
        caption.setPadding(0, dp(context, 8), 0, 0);
        card.addView(caption);
        ValueAnimator animator = ValueAnimator.ofInt(0, Math.max(0, value));
        animator.setDuration(650);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                number.setText(String.valueOf(animation.getAnimatedValue()));
            }
        });
        animator.start();
        return card;
    }

    public static void addSpace(LinearLayout parent, int dp) {
        View space = new View(parent.getContext());
        parent.addView(space, new LinearLayout.LayoutParams(1, dp(parent.getContext(), dp)));
    }

    public static View divider(Context context) {
        View line = new View(context);
        line.setBackgroundColor(LINE);
        return line;
    }

    public static void margins(View view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        LinearLayout.LayoutParams params;
        if (raw instanceof LinearLayout.LayoutParams) params = (LinearLayout.LayoutParams) raw;
        else params = new LinearLayout.LayoutParams(
                raw != null ? raw.width : ViewGroup.LayoutParams.MATCH_PARENT,
                raw != null ? raw.height : ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(view.getContext(), left), dp(view.getContext(), top),
                dp(view.getContext(), right), dp(view.getContext(), bottom));
        view.setLayoutParams(params);
    }

    public static void press(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event) {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                } else if (event.getAction() == android.view.MotionEvent.ACTION_UP ||
                        event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                }
                return false;
            }
        });
    }

    public static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    public static void confirm(Context context, String title, String message, String positive,
                               final Runnable action) {
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton(positive, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        if (action != null) action.run();
                    }
                }).show();
    }

    public static ImageView logo(Context context, boolean full, int heightDp) {
        ImageView image = new ImageView(context);
        android.graphics.Bitmap bitmap = full ? ImageTools.logo() : ImageTools.logoMark();
        if (bitmap != null) image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setAdjustViewBounds(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, heightDp));
        image.setLayoutParams(params);
        return image;
    }

    public static LinearLayout empty(Context context, int icon, String title, String message,
                                     String actionLabel, View.OnClickListener action) {
        LinearLayout box = column(context);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(context, 24), dp(context, 36), dp(context, 24), dp(context, 30));
        IconView iv = new IconView(context).icon(icon).tint(0xffb6bbc2).animated(true);
        box.addView(iv, new LinearLayout.LayoutParams(dp(context, 54), dp(context, 54)));
        TextView t = text(context, title, 18, INK, true);
        t.setGravity(Gravity.CENTER);
        margins(t, 0, 16, 0, 0);
        box.addView(t);
        TextView m = text(context, message, 14, MUTED, false);
        m.setGravity(Gravity.CENTER);
        margins(m, 8, 8, 8, 0);
        box.addView(m);
        if (actionLabel != null && action != null) {
            View button = button(context, actionLabel, IconView.PLUS, GOLD, CHARCOAL, action);
            margins(button, 0, 20, 0, 0);
            box.addView(button);
        }
        return box;
    }

    public static void infoRow(Context context, LinearLayout parent, int icon, int color,
                               String label, String value) {
        if (value == null || value.trim().length() == 0) return;
        LinearLayout row = row(context);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(context, 8), 0, dp(context, 8));
        IconView iv = new IconView(context).icon(icon).tint(color);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(context, 21), dp(context, 21));
        ip.topMargin = dp(context, 2);
        ip.rightMargin = dp(context, 10);
        row.addView(iv, ip);
        LinearLayout texts = column(context);
        texts.addView(label(context, label));
        TextView v = text(context, value, 14, INK, false);
        margins(v, 0, 3, 0, 0);
        texts.addView(v);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        parent.addView(row);
    }

    public static void animateIn(View view, int delayMs) {
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 10));
        view.animate().alpha(1f).translationY(0).setStartDelay(delayMs).setDuration(280)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /** Keeps content clear of system bars on Android 15 edge-to-edge devices. */
    public static void applySystemInsets(final View view) {
        view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                return insets;
            }
        });
    }

    public static int criticalityColor(String criticality) {
        if (criticality == null) return GREEN;
        String value = criticality.toLowerCase(new java.util.Locale("tr", "TR"));
        if (value.contains("kritik") || value.contains("yüksek")) return RED;
        if (value.contains("orta")) return ORANGE;
        return GREEN;
    }
}
