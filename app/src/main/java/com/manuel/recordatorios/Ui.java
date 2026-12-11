package com.manuel.recordatorios;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Small native design system. Dimensions are dp, text sizes are sp. */
final class Ui {
    final Activity activity;
    final boolean dark;
    final int background, surface, ink, muted, accent, tint, line, danger, success;

    Ui(Activity activity) {
        this.activity = activity;
        dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        background = Color.parseColor(dark ? "#10141F" : "#F5F6FA");
        surface = Color.parseColor(dark ? "#1C2230" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#F0F3FA" : "#172036");
        muted = Color.parseColor(dark ? "#B1BCD0" : "#59677E");
        accent = Color.parseColor(dark ? "#A8BCFF" : "#3455CE");
        tint = Color.parseColor(dark ? "#273450" : "#EAF0FF");
        line = Color.parseColor(dark ? "#344055" : "#DEE4EF");
        danger = Color.parseColor(dark ? "#FFB4AB" : "#AD2937");
        success = Color.parseColor(dark ? "#8DD9B6" : "#23684C");
    }

    int dp(float value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    LinearLayout row() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setFontFeatureSettings("kern");
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(3), 1);
        return view;
    }

    GradientDrawable shape(int color, int radius, boolean border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (border) drawable.setStroke(dp(1), line);
        return drawable;
    }

    void touch(View view, int color, int radius) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x183455CE),
                shape(color, radius, false), shape(Color.WHITE, radius, false)));
    }

    LinearLayout card() {
        LinearLayout card = column();
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(shape(surface, 22, true));
        return card;
    }

    Button button(String value, boolean primary, Runnable click) {
        Button button = new Button(activity);
        button.setText(value);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(primary ? (dark ? background : Color.WHITE) : accent);
        button.setPadding(dp(16), dp(13), dp(16), dp(13));
        button.setMinHeight(dp(52));
        button.setMinimumHeight(dp(52));
        button.setStateListAnimator(null);
        touch(button, primary ? accent : tint, 16);
        button.setOnClickListener(v -> click.run());
        return button;
    }

    void gap(LinearLayout parent, int height) {
        parent.addView(new View(activity), new LinearLayout.LayoutParams(1, dp(height)));
    }

    void section(LinearLayout parent, String title, String subtitle) {
        parent.addView(text(title, 17, ink, true));
        if (subtitle != null) {
            gap(parent, 5);
            parent.addView(text(subtitle, 13, muted, false));
        }
        gap(parent, 14);
    }

    View icon(String name, int color, int size) {
        View icon = new View(activity) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                canvas.save();
                canvas.scale(getWidth()/24f, getHeight()/24f);
                paint.setColor(color);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.7f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                Path path = new Path();
                switch (name) {
                    case "bell":
                        path.moveTo(5,17); path.lineTo(7,14); path.lineTo(7,9);
                        path.cubicTo(7,2,17,2,17,9); path.lineTo(17,14); path.lineTo(19,17); path.close();
                        canvas.drawPath(path,paint); canvas.drawArc(10,18,14,22,0,180,false,paint); break;
                    case "calendar":
                        canvas.drawRoundRect(4,5,20,21,3,3,paint);
                        canvas.drawLine(8,3,8,7,paint); canvas.drawLine(16,3,16,7,paint);
                        canvas.drawLine(4,10,20,10,paint); canvas.drawLine(8,14,11,14,paint); break;
                    case "clock":
                        canvas.drawCircle(12,12,9,paint);
                        path.moveTo(12,7); path.lineTo(12,12); path.lineTo(16,14); canvas.drawPath(path,paint); break;
                    case "check":
                        path.moveTo(5,12); path.lineTo(10,17); path.lineTo(19,7); canvas.drawPath(path,paint); break;
                    case "back":
                        path.moveTo(14,5); path.lineTo(7,12); path.lineTo(14,19); canvas.drawPath(path,paint); break;
                    case "mic":
                        canvas.drawRoundRect(9,3,15,14,3,3,paint);
                        canvas.drawArc(6,6,18,18,0,180,false,paint);
                        canvas.drawLine(12,18,12,22,paint); canvas.drawLine(9,22,15,22,paint); break;
                    default:
                        canvas.drawLine(12,5,12,19,paint); canvas.drawLine(5,12,19,12,paint);
                }
                canvas.restore();
            }
        };
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    void screen(LinearLayout root) {
        root.setBackgroundColor(background);
        root.setPadding(dp(22), dp(12), dp(22), dp(12));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(22) + insets.getSystemWindowInsetLeft(),
                    dp(12) + insets.getSystemWindowInsetTop(),
                    dp(22) + insets.getSystemWindowInsetRight(),
                    dp(12) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        activity.getWindow().setStatusBarColor(background);
        activity.getWindow().setNavigationBarColor(background);
        activity.getWindow().getDecorView().setSystemUiVisibility(dark ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        activity.setContentView(root);
        root.requestApplyInsets();
    }
}
