package com.jostin.prisma;

import android.animation.ValueAnimator;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Random;

/**
 * El fondo Prisma: cuatro manchas de color enormes y suaves sobre una base oscura.
 * No se anima solo (cero cuadros cuando no tocas nada): se mueve con tus páginas, con el cajón,
 * cambia de paleta con la hora del día y se acomoda un poquito distinto cada vez que regresas al inicio.
 */
final class Prisma extends View {
    static final String[] IDS = {"auto", "aurora", "atardecer", "neon", "oceano", "bosque", "caramelo", "arcoiris", "fondo", "android"};
    static final String[] NAMES = {"Automático", "Aurora", "Atardecer", "Neón", "Océano", "Bosque", "Caramelo", "Arcoíris", "De tu fondo", "Material You"};
    /** base, y los cuatro colores */
    private static final int[][] SETS = {
            null,
            {0xFF060A19, 0xFF00E0B0, 0xFF3D7BFF, 0xFF9B5CFF, 0xFFFF4FC8},
            {0xFF1A0913, 0xFFFF5E62, 0xFFFF9A44, 0xFFC24BFF, 0xFFFFC65C},
            {0xFF07000F, 0xFFFF00C8, 0xFF00E5FF, 0xFF7CFF4F, 0xFF6A00FF},
            {0xFF020F1E, 0xFF00B4FF, 0xFF0050FF, 0xFF00F0C8, 0xFF6C63FF},
            {0xFF05120A, 0xFF7BD389, 0xFF149E72, 0xFFE8D36A, 0xFF2E8BC0},
            {0xFF1E1326, 0xFFFF9EB5, 0xFFB79CFF, 0xFFFFCF9E, 0xFF8FD3FF},
            {0xFF09090F, 0xFFFF3D5A, 0xFFFFC23D, 0xFF2EDC84, 0xFF3D7DFF},
    };
    static int[] cur = SETS[1].clone();
    static String curId = "aurora";

    static String autoId() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 6 && h < 11) return "caramelo";
        if (h >= 11 && h < 17) return "oceano";
        if (h >= 17 && h < 20) return "atardecer";
        return "aurora";
    }

    /** Recalcula la paleta actual; true si cambió. */
    static boolean refresh(Context c) {
        String id = "auto".equals(Store.palette) ? autoId() : Store.palette;
        int[] n = colors(c, id);
        boolean ch = !Arrays.equals(n, cur);
        cur = n;
        curId = id;
        return ch;
    }

    static int[] colors(Context c, String id) {
        if ("auto".equals(id)) id = autoId();
        for (int i = 1; i < SETS.length; i++) if (IDS[i].equals(id)) return SETS[i].clone();
        if ("fondo".equals(id) && Build.VERSION.SDK_INT >= 27) {
            try {
                WallpaperColors wc = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (wc != null) {
                    int p = wc.getPrimaryColor().toArgb();
                    int s = wc.getSecondaryColor() != null ? wc.getSecondaryColor().toArgb() : Ui.hue(p, 45);
                    int t = wc.getTertiaryColor() != null ? wc.getTertiaryColor().toArgb() : Ui.hue(p, -55);
                    return new int[]{Ui.vivid(p, 0.45f, 0.09f), Ui.vivid(p, 0.55f, 0.95f), Ui.vivid(s, 0.55f, 0.9f), Ui.vivid(t, 0.55f, 0.85f), Ui.vivid(Ui.hue(p, 160), 0.5f, 0.9f)};
                }
            } catch (Throwable ignored) {
            }
        }
        if ("android".equals(id) && Build.VERSION.SDK_INT >= 31) {
            return new int[]{c.getColor(android.R.color.system_neutral1_900), c.getColor(android.R.color.system_accent1_300),
                    c.getColor(android.R.color.system_accent2_300), c.getColor(android.R.color.system_accent3_300), c.getColor(android.R.color.system_accent1_500)};
        }
        return SETS[1].clone();
    }

    /** Color para detalles (puntos, interruptores): el primero de la paleta, claro y vivo. */
    static int accent() {
        return Ui.vivid(cur[1], 0.45f, 1f);
    }

    private static final float[] BX = {0.10f, 0.94f, 0.16f, 0.88f}, BY = {0.08f, 0.36f, 0.66f, 0.97f},
            BR = {0.70f, 0.64f, 0.72f, 0.62f}, PAR = {0.10f, -0.07f, 0.16f, -0.12f};
    private final Paint[] blob = new Paint[4];
    private final Paint vignette = new Paint(Paint.DITHER_FLAG);
    private int[] shown = cur.clone();
    private float pages, drawer;
    private final float[] drift = new float[8];
    private final Random random = new Random();
    private ValueAnimator fade, move;

    Prisma(Context c) {
        super(c);
        for (int i = 0; i < 4; i++) blob[i] = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        shaders(shown);
    }

    private void shaders(int[] cols) {
        for (int i = 0; i < 4; i++) {
            int col = cols[i + 1];
            blob[i].setShader(new RadialGradient(0, 0, 1000f, new int[]{Ui.alpha(col, 0.95f), Ui.alpha(col, 0.42f), Ui.alpha(col, 0f)},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        }
    }

    void setColors(int[] n, boolean animate) {
        if (fade != null) fade.cancel();
        if (!animate || getWidth() == 0 || getVisibility() != VISIBLE) {
            shown = n.clone();
            shaders(shown);
            invalidate();
            return;
        }
        final int[] from = shown.clone(), to = n.clone();
        fade = ValueAnimator.ofFloat(0f, 1f).setDuration(1100);
        fade.setInterpolator(new DecelerateInterpolator(1.5f));
        fade.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            int[] m = new int[5];
            for (int k = 0; k < 5; k++) m[k] = Ui.mix(from[k], to[k], t);
            shown = m;
            shaders(m);
            invalidate();
        });
        fade.start();
    }

    /** f = 0 en la primera página, 1 en la última. */
    void setPages(float f) {
        if (f != pages) {
            pages = f;
            invalidate();
        }
    }

    void setDrawer(float p) {
        if (p != drawer) {
            drawer = p;
            invalidate();
        }
    }

    /** Cada regreso al inicio las manchas se acomodan un poquito distinto. */
    void drift() {
        if (getVisibility() != VISIBLE) return;
        if (move != null) move.cancel();
        final float[] from = drift.clone(), to = new float[8];
        for (int i = 0; i < 8; i++) to[i] = (random.nextFloat() - 0.5f) * 0.14f;
        move = ValueAnimator.ofFloat(0f, 1f).setDuration(1500);
        move.setInterpolator(new DecelerateInterpolator(2f));
        move.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            for (int i = 0; i < 8; i++) drift[i] = from[i] + (to[i] - from[i]) * t;
            invalidate();
        });
        move.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        vignette.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x6B000000, 0x00000000, 0x00000000, 0x8C000000},
                new float[]{0f, 0.2f, 0.66f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(shown[0]);
        float big = Math.max(w, h);
        for (int i = 0; i < 4; i++) {
            float x = w * (BX[i] + drift[i * 2]) - pages * w * PAR[i] * 2f;
            float y = h * (BY[i] + drift[i * 2 + 1]) - drawer * h * (i % 2 == 0 ? 0.07f : -0.05f);
            float r = big * BR[i] * (1f + 0.12f * drawer);
            c.save();
            c.translate(x, y);
            c.scale(r / 1000f, r / 1000f);
            c.drawCircle(0, 0, 1000f, blob[i]);
            c.restore();
        }
        c.drawRect(0, 0, w, h, vignette);
    }

    /** Muestra chiquita de una paleta (para Ajustes). */
    static void swatch(Canvas c, int[] p, float cx, float cy, float r, Paint tmp) {
        tmp.setShader(null);
        tmp.setColor(p[0]);
        c.drawCircle(cx, cy, r, tmp);
        float[][] at = {{-0.45f, -0.45f}, {0.5f, -0.2f}, {-0.35f, 0.45f}, {0.45f, 0.5f}};
        for (int i = 0; i < 4; i++) {
            float x = cx + at[i][0] * r, y = cy + at[i][1] * r;
            tmp.setShader(new RadialGradient(x, y, r * 0.95f, Ui.alpha(p[i + 1], 0.95f), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, tmp);
        }
        tmp.setShader(null);
    }
}
