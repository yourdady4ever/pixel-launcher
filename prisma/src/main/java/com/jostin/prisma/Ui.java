package com.jostin.prisma;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.Locale;

/** Medidas, colores y detalles que usa todo JostinOS 3. */
final class Ui {
    static DisplayMetrics dm;
    static final Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Locale ES = new Locale("es", "MX");

    private Ui() {
    }

    static void init(Context c) {
        dm = c.getResources().getDisplayMetrics();
    }

    static int dp(float v) {
        return Math.round(v * dm.density);
    }

    static float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, dm);
    }

    static int alpha(int c, float a) {
        int al = Math.round(Color.alpha(c) * Math.max(0f, Math.min(1f, a)));
        return (c & 0x00FFFFFF) | (al << 24);
    }

    static int mix(int a, int b, float t) {
        float u = 1f - t;
        return Color.argb(Math.round(Color.alpha(a) * u + Color.alpha(b) * t), Math.round(Color.red(a) * u + Color.red(b) * t),
                Math.round(Color.green(a) * u + Color.green(b) * t), Math.round(Color.blue(a) * u + Color.blue(b) * t));
    }

    /** El mismo tono, con saturación mínima y brillo fijo. */
    static int vivid(int c, float minSat, float val) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        h[1] = Math.max(h[1], minSat);
        h[2] = val;
        return Color.HSVToColor(h);
    }

    static int hue(int c, float shift) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        h[0] = (h[0] + shift + 720f) % 360f;
        return Color.HSVToColor(Color.alpha(c), h);
    }

    static GradientDrawable round(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    static Drawable ripple(Drawable content, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x30FFFFFF), content, round(0xFFFFFFFF, 0, radiusDp));
    }

    static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    static void tick(View v) {
        if (Store.haptics && v != null) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    static void heavy(View v) {
        if (Store.haptics && v != null) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    /** Minúsculas y sin acentos: «Cámara» se encuentra escribiendo «cama». */
    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).trim();
    }

    static float clamp(float v, float a, float b) {
        return v < a ? a : v > b ? b : v;
    }
}
