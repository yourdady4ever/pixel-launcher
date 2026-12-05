package com.jostin.prisma;

import android.app.SearchManager;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

import java.util.ArrayList;

/**
 * La cuadrícula del cajón, dibujada a mano: solo se pintan las filas que se ven (con 300 apps cuesta lo mismo que con 20).
 * A la derecha hay una barra para saltar rápido: de colores si están por arcoíris, con letras si van de la A a la Z.
 */
final class AppsView extends View {
    private static final int NONE = 0, SCROLL = 1, CLOSE = 2, FAST = 3;
    private final Home home;
    private ArrayList<AppInfo> base = new ArrayList<>(), shown = new ArrayList<>();
    private String query = "";
    private int cols = 4, mode, pressed = -1, bottomPad;
    private float cellW, cellH, padX, scroll, downX, downY, lastY, rawX, rawY, fastY = -1;
    private boolean longFired;
    private final OverScroller scroller;
    private VelocityTracker vt;
    private final int slop;
    private final TextPaint rowText = new TextPaint(Paint.ANTI_ALIAS_FLAG), bubbleText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rowPaint = new Paint(Paint.ANTI_ALIAS_FLAG), rail = new Paint(Paint.ANTI_ALIAS_FLAG), thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean railDirty = true;
    private int lastFastIndex = -1;
    private final Runnable longPress = this::onLong;

    AppsView(Home h) {
        super(h);
        home = h;
        scroller = new OverScroller(h, new DecelerateInterpolator(1.4f));
        slop = ViewConfiguration.get(h).getScaledTouchSlop();
        rowText.setColor(0xFFFFFFFF);
        rowText.setTextSize(Ui.sp(15));
        rowText.setTypeface(Ui.REGULAR);
        bubbleText.setColor(0xFFFFFFFF);
        bubbleText.setTextSize(Ui.sp(22));
        bubbleText.setTypeface(Ui.MEDIUM);
        bubbleText.setTextAlign(Paint.Align.CENTER);
        rowPaint.setColor(0x1FFFFFFF);
        thumb.setColor(0xFFFFFFFF);
        setHapticFeedbackEnabled(true);
    }

    void setBottomPad(int p) {
        bottomPad = p;
        clamp();
        invalidate();
    }

    void setApps(ArrayList<AppInfo> l) {
        base = l;
        apply();
    }

    void setQuery(String q) {
        if (q.equals(query)) return;
        query = q;
        scroll = 0;
        apply();
    }

    void colorsChanged() {
        railDirty = true;
        invalidate();
    }

    private void apply() {
        shown = Drawer.filter(base, query);
        railDirty = true;
        clamp();
        invalidate();
    }

    void top() {
        scroller.forceFinished(true);
        scroll = 0;
        invalidate();
    }

    void launchFirst() {
        if (!shown.isEmpty()) home.launch(shown.get(0), cellRect(0));
        else if (!query.isEmpty()) webSearch();
    }

    private int rows() {
        return (shown.size() + cols - 1) / cols;
    }

    private float actionsTop() {
        return rows() * cellH + Ui.dp(10) + (shown.isEmpty() ? Ui.dp(56) : 0);
    }

    private float contentH() {
        return actionsTop() + (query.isEmpty() ? 0 : Ui.dp(64) * 2) + bottomPad;
    }

    private float maxScroll() {
        return Math.max(0, contentH() - getHeight());
    }

    private void clamp() {
        scroll = Ui.clamp(scroll, 0, maxScroll());
    }

    private boolean railShown() {
        return query.isEmpty() && rows() > 6;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cols = Store.cols;
        padX = Ui.dp(8);
        cellW = (w - 2 * padX - Ui.dp(14)) / cols;
        cellH = Cells.height(true) + Ui.dp(26);
        railDirty = true;
        clamp();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (cols != Store.cols) onSizeChanged(getWidth(), getHeight(), 0, 0);
        float ih = Cells.height(true);
        int n = shown.size();
        int first = Math.max(0, (int) (scroll / cellH)), last = Math.min(rows() - 1, (int) ((scroll + getHeight()) / cellH));
        for (int r = first; r <= last; r++) {
            for (int k = 0; k < cols; k++) {
                int i = r * cols + k;
                if (i >= n) break;
                float cx = padX + cellW * (k + 0.5f), top = r * cellH - scroll + (cellH - ih) / 2f;
                Cells.draw(c, shown.get(i), cx, top, cellW, true, i == pressed ? 0.88f : 1f);
            }
        }
        if (!query.isEmpty()) {
            float y = actionsTop() - scroll;
            if (shown.isEmpty()) {
                rowText.setTextAlign(Paint.Align.CENTER);
                rowText.setColor(0xB3FFFFFF);
                c.drawText("Nada con «" + query + "»", getWidth() / 2f, y - Ui.dp(26), rowText);
                rowText.setColor(0xFFFFFFFF);
                rowText.setTextAlign(Paint.Align.LEFT);
            }
            drawRow(c, y, "Buscar «" + query + "» en la web", 0);
            drawRow(c, y + Ui.dp(64), "Buscar «" + query + "» en Play Store", 1);
        }
        if (railShown()) drawRail(c);
    }

    private void drawRow(Canvas c, float y, String s, int which) {
        RectF r = new RectF(Ui.dp(16), y, getWidth() - Ui.dp(16), y + Ui.dp(54));
        rowPaint.setColor(pressed == -2 - which ? 0x38FFFFFF : 0x1FFFFFFF);
        c.drawRoundRect(r, Ui.dp(27), Ui.dp(27), rowPaint);
        rowText.setTextAlign(Paint.Align.LEFT);
        String t = TextUtils.ellipsize(s, rowText, r.width() - Ui.dp(44), TextUtils.TruncateAt.END).toString();
        c.drawText(t, r.left + Ui.dp(22), r.centerY() - (rowText.ascent() + rowText.descent()) / 2f, rowText);
    }

    private float railTop() {
        return Ui.dp(10);
    }

    private float railBottom() {
        return getHeight() - bottomPad - Ui.dp(10);
    }

    private void drawRail(Canvas c) {
        float x0 = getWidth() - Ui.dp(13), x1 = getWidth() - Ui.dp(7), t = railTop(), b = railBottom();
        if (railDirty) {
            railDirty = false;
            if (Store.sort == 0 && !shown.isEmpty()) {
                int stops = Math.min(18, shown.size());
                int[] cs = new int[stops];
                for (int i = 0; i < stops; i++) {
                    AppInfo a = shown.get(i * (shown.size() - 1) / Math.max(1, stops - 1));
                    cs[i] = a.gray() ? 0xFFB8BBC8 : Ui.vivid(a.color, 0.6f, 0.98f);
                }
                if (stops == 1) cs = new int[]{cs[0], cs[0]};
                rail.setShader(new LinearGradient(0, t, 0, b, cs, null, Shader.TileMode.CLAMP));
            } else {
                rail.setShader(null);
                rail.setColor(0x40FFFFFF);
            }
        }
        float rr = (x1 - x0) / 2f;
        c.drawRoundRect(x0, t, x1, b, rr, rr, rail);
        float max = maxScroll(), f = max <= 0 ? 0 : scroll / max;
        float ty = t + (b - t) * f;
        c.drawCircle((x0 + x1) / 2f, ty, Ui.dp(mode == FAST ? 7 : 5), thumb);
        if (mode == FAST && fastY >= 0 && !shown.isEmpty()) {
            AppInfo a = shown.get(fastIndex(fastY));
            float bx = x0 - Ui.dp(48), by = Ui.clamp(fastY, t + Ui.dp(30), b - Ui.dp(30));
            rowPaint.setColor(Store.sort == 0 ? (a.gray() ? 0xFF8C8FA3 : Ui.vivid(a.color, 0.6f, 0.95f)) : Prisma.accent());
            c.drawCircle(bx, by, Ui.dp(28), rowPaint);
            if (Store.sort == 1 && !a.label.isEmpty()) {
                String l = a.label.substring(0, 1).toUpperCase(Ui.ES);
                c.drawText(l, bx, by - (bubbleText.ascent() + bubbleText.descent()) / 2f, bubbleText);
            }
        }
    }

    private int fastIndex(float y) {
        float f = Ui.clamp((y - railTop()) / (railBottom() - railTop()), 0, 1);
        return Math.round(f * (shown.size() - 1));
    }

    private int indexAt(float x, float y) {
        float yy = y + scroll;
        int r = (int) (yy / cellH), k = (int) ((x - padX) / cellW);
        if (k < 0 || k >= cols || yy < 0) return -1;
        int i = r * cols + k;
        if (i < shown.size()) return i;
        if (!query.isEmpty()) {
            float at = actionsTop();
            if (yy >= at && yy < at + Ui.dp(54)) return -2;
            if (yy >= at + Ui.dp(64) && yy < at + Ui.dp(118)) return -3;
        }
        return -1;
    }

    private Rect cellRect(int i) {
        int[] l = new int[2];
        getLocationOnScreen(l);
        int r = i / cols, k = i % cols, s = Icons.size;
        float cx = padX + cellW * (k + 0.5f), top = r * cellH - scroll + (cellH - Cells.height(true)) / 2f;
        return new Rect(Math.round(l[0] + cx - s / 2f), Math.round(l[1] + top), Math.round(l[0] + cx + s / 2f), Math.round(l[1] + top + s));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                downX = x;
                downY = y;
                lastY = y;
                rawX = e.getRawX();
                rawY = e.getRawY();
                longFired = false;
                mode = NONE;
                vt.clear();
                vt.addMovement(e);
                if (railShown() && x > getWidth() - Ui.dp(30) && y > railTop() && y < railBottom()) {
                    mode = FAST;
                    lastFastIndex = -1;
                    fast(y);
                    ViewParent p = getParent();
                    if (p != null) p.requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                pressed = indexAt(x, y);
                if (pressed >= 0) postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (longFired) {
                    home.longMove(e);
                    return true;
                }
                if (mode == FAST) {
                    fast(y);
                    return true;
                }
                if (mode == NONE && (Math.abs(y - downY) > slop || Math.abs(x - downX) > slop)) {
                    removeCallbacks(longPress);
                    pressed = -1;
                    invalidate();
                    if (Math.abs(y - downY) > slop) {
                        if (y > downY && scroll <= 0) {
                            mode = CLOSE;
                            downY = y;
                            home.drawerBegin();
                        } else {
                            mode = SCROLL;
                            lastY = y;
                        }
                    }
                }
                if (mode == SCROLL) {
                    float ns = scroll - (y - lastY);
                    lastY = y;
                    if (ns < 0 && y > downY) {
                        // Llegaste arriba y sigues jalando: ahora el cajón baja contigo
                        scroll = 0;
                        mode = CLOSE;
                        downY = y;
                        home.drawerBegin();
                    } else {
                        scroll = Ui.clamp(ns, 0, maxScroll());
                    }
                    invalidate();
                } else if (mode == CLOSE) {
                    home.drawerDrag(y - downY);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                boolean cancel = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                removeCallbacks(longPress);
                vt.computeCurrentVelocity(1000);
                float vy = vt.getYVelocity();
                if (longFired) {
                    home.longUp(e, cancel);
                } else if (mode == SCROLL) {
                    scroller.fling(0, Math.round(scroll), 0, Math.round(-vy), 0, 0, 0, Math.round(maxScroll()));
                    postInvalidateOnAnimation();
                } else if (mode == CLOSE) {
                    home.drawerRelease(cancel ? 0 : vy);
                } else if (mode == NONE && !cancel) {
                    int i = indexAt(x, y);
                    if (i >= 0 && i == pressed) home.launch(shown.get(i), cellRect(i));
                    else if (i == -2) webSearch();
                    else if (i == -3) playSearch();
                }
                mode = NONE;
                pressed = -1;
                fastY = -1;
                longFired = false;
                invalidate();
                return true;
        }
        return true;
    }

    private void fast(float y) {
        fastY = y;
        if (shown.isEmpty()) return;
        float f = Ui.clamp((y - railTop()) / (railBottom() - railTop()), 0, 1);
        scroll = f * maxScroll();
        int i = fastIndex(y);
        boolean tickNow = Store.sort == 1
                ? lastFastIndex < 0 || !shown.get(lastFastIndex).label.regionMatches(true, 0, shown.get(i).label, 0, 1)
                : lastFastIndex < 0 || Math.abs(i - lastFastIndex) >= cols;
        if (tickNow) {
            Ui.tick(this);
            lastFastIndex = i;
        }
        invalidate();
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scroll = Ui.clamp(scroller.getCurrY(), 0, maxScroll());
            postInvalidateOnAnimation();
        }
    }

    private void onLong() {
        if (pressed < 0 || pressed >= shown.size()) return;
        longFired = true;
        ViewParent p = getParent();
        if (p != null) p.requestDisallowInterceptTouchEvent(true);
        int i = pressed;
        pressed = -1;
        invalidate();
        Ui.heavy(this);
        home.longPress(this, shown.get(i), null, rawX, rawY, cellRect(i));
    }

    private void webSearch() {
        Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!home.startSafe(i)) home.startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void playSearch() {
        home.startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    View self() {
        return this;
    }
}
