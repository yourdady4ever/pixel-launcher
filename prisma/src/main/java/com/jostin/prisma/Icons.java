package com.jostin.prisma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;

/**
 * Íconos de JostinOS 3: todos con la misma forma (un «squircle» suave), dibujados una sola vez y guardados.
 * Estilos: 0 originales · 1 Prisma (degradado vivo con el color de la app y el glifo en blanco) · 2 Cristal.
 * El brillo de color de abajo es una sola imagen chiquita compartida que se pinta con el color de cada app.
 */
final class Icons {
    static volatile int size;
    static volatile Bitmap mask;
    static Bitmap glow;
    /** Qué tanto del cuadro del brillo ocupa la forma. */
    static final float GLOW_SHAPE = 0.5f;

    private Icons() {
    }

    static void init() {
        int s = Math.round(Ui.dp(56) * Store.iconScale);
        if (s == size && mask != null) return;
        Bitmap m = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        new Canvas(m).drawPath(shape(0, 0, s), p);
        mask = m;
        size = s;
        if (glow == null) {
            int g = 72;
            glow = Bitmap.createBitmap(g, g, Bitmap.Config.ALPHA_8);
            Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
            gp.setMaskFilter(new BlurMaskFilter(g * 0.085f, BlurMaskFilter.Blur.NORMAL));
            float gs = g * GLOW_SHAPE;
            new Canvas(glow).drawPath(shape((g - gs) / 2f, (g - gs) / 2f, gs), gp);
        }
    }

    /** Superelipse (n = 5): esquinas continuas, más suaves que un cuadro redondeado. */
    static Path shape(float l, float t, float s) {
        Path p = new Path();
        float r = s / 2f, cx = l + r, cy = t + r;
        int n = 120;
        double e = 2.0 / 5.0;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, ca = Math.cos(a), sa = Math.sin(a);
            float x = (float) (cx + r * Math.signum(ca) * Math.pow(Math.abs(ca), e));
            float y = (float) (cy + r * Math.signum(sa) * Math.pow(Math.abs(sa), e));
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    static void render(Context c, AppInfo a, int style) {
        final int s = size;
        final Bitmap m = mask;
        Drawable d = null;
        try {
            d = a.info.getIcon(Ui.dm.densityDpi);
        } catch (Throwable ignored) {
        }
        if (d == null) d = c.getPackageManager().getDefaultActivityIcon();
        d = d.mutate();
        Drawable bg = null, fg = null, mono = null;
        if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable ad = (AdaptiveIconDrawable) d;
            bg = ad.getBackground();
            fg = ad.getForeground();
            if (Build.VERSION.SDK_INT >= 33) mono = ad.getMonochrome();
        }

        // Color principal: se mide en una copia de 28 px
        Bitmap probe = Bitmap.createBitmap(28, 28, Bitmap.Config.ARGB_8888);
        Canvas pc = new Canvas(probe);
        if (bg != null || fg != null) {
            layer(pc, bg, 28);
            layer(pc, fg, 28);
        } else {
            d.setBounds(0, 0, 28, 28);
            d.draw(pc);
        }
        a.setColor(dominant(probe));
        probe.recycle();

        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        int col = a.color;
        if (style == 1 || style == 2) {
            if (style == 1) {
                int c1 = Ui.vivid(col, 0.62f, 0.98f), c2 = Ui.hue(Ui.vivid(col, 0.8f, 0.7f), 38f);
                if (a.gray()) {
                    c1 = 0xFF9A9DB4;
                    c2 = 0xFF3A3C50;
                }
                p.setShader(new LinearGradient(0, 0, s, s, c1, c2, Shader.TileMode.CLAMP));
            } else {
                p.setShader(new LinearGradient(0, 0, 0, s, 0x5CFFFFFF, 0x1FFFFFFF, Shader.TileMode.CLAMP));
            }
            cv.drawRect(0, 0, s, s, p);
            // Brillo de arriba, como vidrio
            p.setShader(new LinearGradient(0, 0, 0, s * 0.62f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, s, s * 0.62f, p);
            p.setShader(null);
            if (mono != null) {
                mono = mono.mutate();
                mono.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                layer(cv, mono, s);
            } else if (fg != null) {
                layer(cv, fg, s);
            } else {
                inset(cv, d, s, 0.64f);
            }
        } else {
            if (bg != null || fg != null) {
                layer(cv, bg, s);
                layer(cv, fg, s);
            } else {
                cv.drawColor(Ui.mix(col, 0xFFFFFFFF, 0.84f));
                inset(cv, d, s, 0.72f);
            }
        }
        // Recorte con orilla suave
        Paint mp = new Paint(Paint.FILTER_BITMAP_FLAG);
        mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        cv.drawBitmap(m, 0, 0, mp);
        if (style == 2) {
            Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(Ui.dp(1.2f));
            st.setColor(0x73FFFFFF);
            float i = st.getStrokeWidth() / 2f;
            cv.drawPath(shape(i, i, s - 2 * i), st);
        }
        // Apps del perfil de trabajo: Android le pone su insignia
        if (!a.user.equals(Process.myUserHandle())) {
            try {
                Drawable bd = c.getPackageManager().getUserBadgedIcon(new android.graphics.drawable.BitmapDrawable(c.getResources(), b), a.user);
                Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
                bd.setBounds(0, 0, s, s);
                bd.draw(new Canvas(out));
                b = out;
            } catch (Throwable ignored) {
            }
        }
        a.icon = b;
    }

    /** Las capas de un ícono adaptable miden 108 de los que se ven 72: se dibujan un 25 % más grandes por lado. */
    private static void layer(Canvas c, Drawable d, int s) {
        if (d == null) return;
        int o = Math.round(s * 0.25f);
        d.setBounds(-o, -o, s + o, s + o);
        d.draw(c);
    }

    private static void inset(Canvas c, Drawable d, int s, float f) {
        int pad = Math.round(s * (1f - f) / 2f);
        d.setBounds(pad, pad, s - pad, s - pad);
        d.draw(c);
    }

    /** Tono que más pesa (saturación² × brillo); si casi todo es gris, el promedio. */
    static int dominant(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        float[] bins = new float[24], bh = new float[24], bs = new float[24], bv = new float[24];
        float[] hsv = new float[3];
        long r = 0, g = 0, bl = 0;
        int n = 0;
        for (int c : px) {
            if (Color.alpha(c) < 140) continue;
            n++;
            r += Color.red(c);
            g += Color.green(c);
            bl += Color.blue(c);
            Color.colorToHSV(c, hsv);
            if (hsv[1] < 0.22f || hsv[2] < 0.2f) continue;
            float wgt = hsv[1] * hsv[1] * hsv[2];
            int k = ((int) (hsv[0] / 15f)) % 24;
            bins[k] += wgt;
            bh[k] += hsv[0] * wgt;
            bs[k] += hsv[1] * wgt;
            bv[k] += hsv[2] * wgt;
        }
        if (n == 0) return 0xFF8A8A99;
        int best = 0;
        float tot = 0;
        for (int k = 0; k < 24; k++) {
            tot += bins[k];
            if (bins[k] > bins[best]) best = k;
        }
        if (tot < n * 0.05f) return Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
        float wb = bins[best];
        return Color.HSVToColor(new float[]{bh[best] / wb, bs[best] / wb, bv[best] / wb});
    }
}
