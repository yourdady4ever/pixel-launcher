package com.jostin.prisma;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Una app en el inicio o en el dock. */
final class IconView extends Tile {
    final AppInfo app;
    final boolean dock;
    private float scale = 1f;
    private ValueAnimator anim;

    IconView(Home h, AppInfo a, Store.Item it, boolean dock) {
        super(h);
        app = a;
        item = it;
        this.dock = dock;
        setContentDescription(a.label);
    }

    @Override
    protected void onDraw(Canvas c) {
        float top = (getHeight() - Cells.height(!dock)) / 2f;
        Cells.draw(c, app, getWidth() / 2f, top, getWidth(), !dock, scale);
    }

    @Override
    void pressed(boolean on) {
        float to = on ? 0.88f : 1f;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(scale, to).setDuration(on ? 110 : 320);
        anim.setInterpolator(on ? new DecelerateInterpolator() : new OvershootInterpolator(3f));
        anim.addUpdateListener(v -> {
            scale = (float) v.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    void tap(float x, float y) {
        home.launch(app, iconRect());
    }

    /** Dónde está el ícono (sin el nombre) en la pantalla. */
    Rect iconRect() {
        int[] l = new int[2];
        getLocationOnScreen(l);
        int s = Icons.size;
        int top = Math.round((getHeight() - Cells.height(!dock)) / 2f);
        int left = (getWidth() - s) / 2;
        return new Rect(l[0] + left, l[1] + top, l[0] + left + s, l[1] + top + s);
    }

    @Override
    void longPressed(float rx, float ry) {
        home.longPress(this, app, item, rx, ry, iconRect());
    }
}
