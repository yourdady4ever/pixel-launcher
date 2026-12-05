package com.jostin.prisma;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import java.util.Collections;

/** Widget de otra app; si lo mantienes presionado se puede mover o quitar. */
final class WidgetView extends AppWidgetHostView {
    final Home home;
    Store.Item item;
    private boolean longFired;
    private float downX, downY, rawX, rawY;
    private int lastW, lastH;
    private final int slop;
    private final Runnable longPress = this::onLong;

    WidgetView(Context c, Home h) {
        super(c);
        home = h;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    /** Le dice al widget cuánto mide de verdad, para que se acomode bien. */
    void sized(int w, int h) {
        if (w == lastW && h == lastH || w == 0 || h == 0) return;
        lastW = w;
        lastH = h;
        float d = Ui.dm.density;
        try {
            if (Build.VERSION.SDK_INT >= 31) updateAppWidgetSize(new Bundle(), Collections.singletonList(new SizeF(w / d, h / d)));
            else updateAppWidgetSize(null, Math.round(w / d), Math.round(h / d), Math.round(w / d), Math.round(h / d));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                longFired = false;
                downX = e.getX();
                downY = e.getY();
                rawX = e.getRawX();
                rawY = e.getRawY();
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
                if (!longFired && Math.hypot(e.getX() - downX, e.getY() - downY) > slop) removeCallbacks(longPress);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                break;
        }
        return longFired;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (longFired) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_MOVE) home.longMove(e);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                home.longUp(e, a == MotionEvent.ACTION_CANCEL);
                longFired = false;
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    private void onLong() {
        longFired = true;
        ViewParent p = getParent();
        if (p != null) p.requestDisallowInterceptTouchEvent(true);
        Ui.heavy(this);
        int[] l = new int[2];
        getLocationOnScreen(l);
        // Desde aquí onInterceptTouchEvent regresa true: el widget recibe «cancelar» y los toques son nuestros
        home.longPress(this, null, item, rawX, rawY, new Rect(l[0], l[1], l[0] + getWidth(), l[1] + getHeight()));
    }

    static final class Host extends AppWidgetHost {
        private final Home home;

        Host(Home h) {
            super(h.getApplicationContext(), 1024);
            home = h;
        }

        @Override
        protected AppWidgetHostView onCreateView(Context c, int id, AppWidgetProviderInfo info) {
            return new WidgetView(c, home);
        }
    }
}
