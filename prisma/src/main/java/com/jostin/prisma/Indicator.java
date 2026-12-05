package com.jostin.prisma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Puntos de las páginas: el de la página actual se estira y toma el color de tu paleta. */
final class Indicator extends View {
    private int count = 1;
    private float pos;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Indicator(Context c) {
        super(c);
    }

    void setCount(int n) {
        if (n != count) {
            count = n;
            invalidate();
        }
    }

    void setPos(float f) {
        if (f != pos) {
            pos = f;
            if (count > 1) invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (count <= 1) return;
        float d = Ui.dp(6), gap = Ui.dp(7), ext = Ui.dp(14);
        float total = count * d + (count - 1) * gap + ext;
        float x = (getWidth() - total) / 2f, cy = getHeight() / 2f;
        int accent = Prisma.accent();
        for (int i = 0; i < count; i++) {
            float t = Math.max(0f, 1f - Math.abs(pos - i));
            float w = d + ext * t;
            p.setColor(Ui.mix(0x66FFFFFF, accent, t));
            c.drawRoundRect(x, cy - d / 2f, x + w, cy + d / 2f, d / 2f, d / 2f, p);
            x += w + gap;
        }
    }
}
