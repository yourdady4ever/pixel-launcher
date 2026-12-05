package com.jostin.prisma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

/** Una página del inicio (o el dock): una cuadrícula donde cada cosa ocupa sus celdas. */
final class Page extends ViewGroup {
    static final class LP extends ViewGroup.LayoutParams {
        final int x, y, sx, sy;

        LP(int x, int y, int sx, int sy) {
            super(0, 0);
            this.x = x;
            this.y = y;
            this.sx = sx;
            this.sy = sy;
        }
    }

    int cols, rows;
    float cw, ch;
    private final int padX, padTop;
    private final RectF hint = new RectF();
    private boolean hinting;
    private final Paint hintFill = new Paint(Paint.ANTI_ALIAS_FLAG), hintLine = new Paint(Paint.ANTI_ALIAS_FLAG);

    Page(Context c, int cols, int rows, int padX, int padTop) {
        super(c);
        this.cols = cols;
        this.rows = rows;
        this.padX = padX;
        this.padTop = padTop;
        setWillNotDraw(false);
        setClipChildren(false);
        hintFill.setColor(0x1FFFFFFF);
        hintLine.setStyle(Paint.Style.STROKE);
        hintLine.setStrokeWidth(Ui.dp(1.5f));
        hintLine.setColor(0x8CFFFFFF);
        hintLine.setPathEffect(new DashPathEffect(new float[]{Ui.dp(7), Ui.dp(5)}, 0));
    }

    void grid(int cols, int rows) {
        if (this.cols != cols || this.rows != rows) {
            this.cols = cols;
            this.rows = rows;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        cw = (w - 2f * padX) / cols;
        ch = (h - padTop) / (float) rows;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            LP lp = (LP) v.getLayoutParams();
            v.measure(MeasureSpec.makeMeasureSpec(Math.round(lp.sx * cw), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round(lp.sy * ch), MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            LP lp = (LP) v.getLayoutParams();
            int x = Math.round(padX + lp.x * cw), y = Math.round(padTop + lp.y * ch);
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            if (v instanceof WidgetView) ((WidgetView) v).sized(v.getMeasuredWidth(), v.getMeasuredHeight());
        }
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LP;
    }

    @Override
    protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
        return new LP(0, 0, 1, 1);
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return false;
    }

    View at(int x, int y, View ignore) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v == ignore) continue;
            LP lp = (LP) v.getLayoutParams();
            if (x >= lp.x && x < lp.x + lp.sx && y >= lp.y && y < lp.y + lp.sy) return v;
        }
        return null;
    }

    boolean free(int x, int y, int sx, int sy, View ignore) {
        if (x < 0 || y < 0 || x + sx > cols || y + sy > rows) return false;
        for (int i = x; i < x + sx; i++)
            for (int j = y; j < y + sy; j++)
                if (at(i, j, ignore) != null) return false;
        return true;
    }

    int[] nearestFree(int sx, int sy, int nx, int ny, View ignore) {
        int[] best = null;
        float bd = Float.MAX_VALUE;
        for (int y = 0; y + sy <= rows; y++)
            for (int x = 0; x + sx <= cols; x++) {
                if (!free(x, y, sx, sy, ignore)) continue;
                float d = (x - nx) * (x - nx) + (y - ny) * (y - ny) * 1.05f;
                if (d < bd) {
                    bd = d;
                    best = new int[]{x, y};
                }
            }
        return best;
    }

    /** Celda de arriba-izquierda para algo de sx×sy cuyo centro está en (cx, cy). */
    int[] cellFor(float cx, float cy, int sx, int sy) {
        int x = Math.round((cx - sx * cw / 2f - padX) / cw), y = Math.round((cy - sy * ch / 2f - padTop) / ch);
        x = Math.max(0, Math.min(cols - sx, x));
        y = Math.max(0, Math.min(rows - sy, y));
        return new int[]{x, y};
    }

    RectF rect(int x, int y, int sx, int sy) {
        return new RectF(padX + x * cw, padTop + y * ch, padX + (x + sx) * cw, padTop + (y + sy) * ch);
    }

    void hint(int x, int y, int sx, int sy) {
        RectF r = rect(x, y, sx, sy);
        r.inset(Ui.dp(5), Ui.dp(5));
        if (!hinting || !r.equals(hint)) {
            hint.set(r);
            hinting = true;
            invalidate();
        }
    }

    void clearHint() {
        if (hinting) {
            hinting = false;
            invalidate();
        }
    }

    boolean emptyBut(View v) {
        return getChildCount() == 0 || getChildCount() == 1 && getChildAt(0) == v;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (hinting) {
            float rr = Ui.dp(24);
            c.drawRoundRect(hint, rr, rr, hintFill);
            c.drawRoundRect(hint, rr, rr, hintLine);
        }
    }
}
