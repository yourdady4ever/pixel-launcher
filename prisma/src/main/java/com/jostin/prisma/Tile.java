package com.jostin.prisma;

import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

/** Algo del inicio que se toca y se mantiene presionado (app o reloj). */
abstract class Tile extends View {
    final Home home;
    Store.Item item;
    private boolean longFired;
    private float downX, downY, rawX, rawY;
    private final int slop;
    private final Runnable longPress = this::onLong;

    Tile(Home h) {
        super(h);
        home = h;
        slop = ViewConfiguration.get(h).getScaledTouchSlop();
        setHapticFeedbackEnabled(true);
    }

    abstract void tap(float x, float y);

    void pressed(boolean on) {
    }

    Rect screenRect() {
        int[] l = new int[2];
        getLocationOnScreen(l);
        return new Rect(l[0], l[1], l[0] + getWidth(), l[1] + getHeight());
    }

    void longPressed(float rx, float ry) {
        home.longPress(this, null, item, rx, ry, screenRect());
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                rawX = e.getRawX();
                rawY = e.getRawY();
                longFired = false;
                pressed(true);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (longFired) {
                    home.longMove(e);
                } else if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) {
                    removeCallbacks(longPress);
                    pressed(false);
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                pressed(false);
                if (longFired) home.longUp(e, false);
                else if (Math.hypot(e.getX() - downX, e.getY() - downY) <= slop) tap(e.getX(), e.getY());
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                pressed(false);
                if (longFired) home.longUp(e, true);
                return true;
        }
        return true;
    }

    private void onLong() {
        longFired = true;
        ViewParent p = getParent();
        if (p != null) p.requestDisallowInterceptTouchEvent(true);
        pressed(false);
        Ui.heavy(this);
        longPressed(rawX, rawY);
    }
}
