package com.jostin.prisma;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

/**
 * Las páginas del inicio. Deslizar a los lados cambia de página; hacia arriba abre el cajón (siguiendo tu dedo);
 * hacia abajo baja las notificaciones; mantener presionado en un hueco abre el menú; doble toque bloquea (si lo activas).
 */
final class Workspace extends ViewGroup {
    private static final int NONE = 0, SIDE = 1, UP = 2, DOWN = 3;
    private final Home home;
    private final OverScroller scroller;
    private VelocityTracker vt;
    private final int slop, minFling;
    int current;
    private int mode;
    private float downX, downY, lastX, downRawX, downRawY, tapX, tapY;
    private boolean inWidget, longDone;
    private long lastTap;
    private final Runnable longPress;

    Workspace(Home h) {
        super(h);
        home = h;
        longPress = () -> {
            longDone = true;
            Ui.heavy(this);
            home.workspaceLongPress(downRawX, downRawY);
        };
        scroller = new OverScroller(h, new DecelerateInterpolator(2.2f));
        ViewConfiguration vc = ViewConfiguration.get(h);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 5;
        setHapticFeedbackEnabled(true);
    }

    int count() {
        return getChildCount();
    }

    Page page(int i) {
        return (Page) getChildAt(Math.max(0, Math.min(getChildCount() - 1, i)));
    }

    void setPages(int n, int cols, int rows, int padX, int padTop) {
        while (getChildCount() > n) removeViewAt(getChildCount() - 1);
        while (getChildCount() < n) addView(new Page(getContext(), cols, rows, padX, padTop));
        for (int i = 0; i < n; i++) {
            page(i).removeAllViews();
            page(i).grid(cols, rows);
        }
        if (current >= n) {
            current = n - 1;
            scrollTo(current * getWidth(), 0);
        }
    }

    void addPage(int cols, int rows, int padX, int padTop) {
        addView(new Page(getContext(), cols, rows, padX, padTop));
        home.indicator.setCount(getChildCount());
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        int a = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), b = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(a, b);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        scrollTo(current * w, 0);
        post(() -> home.onWorkspaceSized(w, h));
    }

    private void track(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
    }

    private void down(MotionEvent e) {
        downX = e.getX();
        downY = e.getY();
        downRawX = e.getRawX();
        downRawY = e.getRawY();
        mode = NONE;
        longDone = false;
        inWidget = touchesWidget(e.getX(), e.getY());
        if (vt != null) vt.clear();
    }

    private void detect(MotionEvent e) {
        if (mode != NONE) return;
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
            mode = SIDE;
            lastX = e.getX();
            removeCallbacks(longPress);
        } else if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx) && !inWidget) {
            removeCallbacks(longPress);
            if (dy < 0) {
                mode = UP;
                home.drawerBegin();
            } else {
                mode = DOWN;
                home.expandShade();
            }
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down(e);
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                    mode = SIDE;
                    lastX = e.getX();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                detect(e);
                return mode != NONE;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mode = NONE;
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                down(e);
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                    mode = SIDE;
                    lastX = e.getX();
                } else {
                    postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mode == NONE) {
                    detect(e);
                    if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) removeCallbacks(longPress);
                }
                if (mode == SIDE) {
                    float dx = lastX - e.getX();
                    lastX = e.getX();
                    float max = (getChildCount() - 1) * getWidth(), nx = getScrollX() + dx;
                    if (nx < 0 || nx > max) nx = getScrollX() + dx * 0.33f;
                    scrollTo(Math.round(nx), 0);
                } else if (mode == UP) {
                    home.drawerDrag(e.getY() - downY);
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                vt.computeCurrentVelocity(1000);
                if (mode == SIDE) settle(vt.getXVelocity());
                else if (mode == UP) home.drawerRelease(vt.getYVelocity());
                else if (mode == NONE && !longDone) tap(e);
                mode = NONE;
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if (mode == SIDE) settle(0);
                else if (mode == UP) home.drawerRelease(0);
                mode = NONE;
                return true;
        }
        return true;
    }

    private void tap(MotionEvent e) {
        long now = SystemClock.uptimeMillis();
        if (now - lastTap < 320 && Math.hypot(e.getX() - tapX, e.getY() - tapY) < slop * 4) {
            lastTap = 0;
            home.doubleTap();
        } else {
            lastTap = now;
            tapX = e.getX();
            tapY = e.getY();
        }
    }

    private void settle(float vx) {
        int w = Math.max(1, getWidth());
        float pos = getScrollX() / (float) w;
        int target;
        if (Math.abs(vx) > minFling) target = vx < 0 ? (int) Math.floor(pos) + 1 : (int) Math.ceil(pos) - 1;
        else target = Math.round(pos);
        snapTo(target, true);
    }

    void snapTo(int page, boolean anim) {
        page = Math.max(0, Math.min(getChildCount() - 1, page));
        int w = getWidth(), dx = page * w - getScrollX();
        if (!anim || w == 0) {
            scroller.abortAnimation();
            scrollTo(page * w, 0);
        } else if (dx != 0) {
            int dur = (int) Math.min(440, 170 + Math.abs(dx) * 280f / w);
            scroller.startScroll(getScrollX(), 0, dx, 0, dur);
            postInvalidateOnAnimation();
        }
        current = page;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onScrollChanged(int l, int t, int ol, int ot) {
        super.onScrollChanged(l, t, ol, ot);
        home.onWorkspaceScroll(l / (float) Math.max(1, getWidth()));
    }

    private boolean touchesWidget(float x, float y) {
        if (getChildCount() == 0) return false;
        Page p = page(current);
        float lx = x + getScrollX() - p.getLeft();
        for (int i = 0; i < p.getChildCount(); i++) {
            View v = p.getChildAt(i);
            if (v instanceof WidgetView && lx >= v.getLeft() && lx < v.getRight() && y >= v.getTop() && y < v.getBottom()) return true;
        }
        return false;
    }
}
