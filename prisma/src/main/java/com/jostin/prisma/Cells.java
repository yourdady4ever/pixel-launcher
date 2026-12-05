package com.jostin.prisma;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;

/** Cómo se pinta una app (inicio, dock y cajón usan lo mismo: una sola imagen y un texto, nada más). */
final class Cells {
    static final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint icon = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private static final Paint glow = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF r = new RectF();

    private Cells() {
    }

    static void init() {
        label.setTextSize(Ui.sp(12.5f));
        label.setColor(Color.WHITE);
        label.setTypeface(Ui.REGULAR);
        label.setTextAlign(Paint.Align.CENTER);
        label.setShadowLayer(Ui.dp(3), 0, Ui.dp(1), 0x99000000);
    }

    static float height(boolean withLabel) {
        return Icons.size + (withLabel && Store.labels ? Ui.dp(7) + label.getFontSpacing() : 0);
    }

    /** cx = centro de la celda · top = orilla de arriba del ícono · scale = al presionar se encoge un poco */
    static void draw(Canvas c, AppInfo a, float cx, float top, float cellW, boolean withLabel, float scale) {
        int s = Icons.size;
        float half = s * scale / 2f, cy = top + s / 2f;
        if (a.icon != null) {
            if (Store.glow) {
                float gh = s * scale / Icons.GLOW_SHAPE / 2f, gy = cy + s * 0.08f;
                glow.setColor(a.gray() ? 0x59000000 : Ui.alpha(Ui.vivid(a.color, 0.55f, 1f), 0.85f));
                r.set(cx - gh, gy - gh, cx + gh, gy + gh);
                c.drawBitmap(Icons.glow, null, r, glow);
            }
            r.set(cx - half, cy - half, cx + half, cy + half);
            c.drawBitmap(a.icon, null, r, icon);
        } else {
            dot.setColor(0x26FFFFFF);
            c.drawCircle(cx, cy, half * 0.9f, dot);
        }
        if (Store.dots && Dots.has(a.pkg)) {
            float dr = s * 0.105f, dx = cx + half - dr * 0.7f, dy = cy - half + dr * 0.7f;
            dot.setColor(0xFFFFFFFF);
            c.drawCircle(dx, dy, dr + Ui.dp(1.6f), dot);
            dot.setColor(a.gray() ? Prisma.accent() : Ui.vivid(a.color, 0.7f, 0.95f));
            c.drawCircle(dx, dy, dr, dot);
        }
        if (withLabel && Store.labels) {
            float ty = top + s + Ui.dp(7) - label.ascent();
            c.drawText(a.label(label, cellW - Ui.dp(8)), cx, ty, label);
        }
    }
}
