package com.jostin.prisma;

import android.annotation.TargetApi;
import android.os.Build;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** Gesto atrás (Android 13+); en 14+ el cajón se encoge siguiendo tu dedo antes de cerrarse. */
@TargetApi(33)
final class Back {
    private Back() {
    }

    static void install(Home h) {
        OnBackInvokedCallback cb = Build.VERSION.SDK_INT >= 34 ? new Anim(h) : h::back;
        h.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
    }

    @TargetApi(34)
    private static final class Anim implements OnBackAnimationCallback {
        private final Home h;
        private boolean drawer;

        Anim(Home h) {
            this.h = h;
        }

        @Override
        public void onBackStarted(BackEvent e) {
            drawer = h.drawerP >= 0.99f && !h.menuShown() && !h.picker.shown() && !h.drag.active;
            if (drawer) {
                h.drawer.setPivotX(h.drawer.getWidth() / 2f);
                h.drawer.setPivotY(h.drawer.getHeight() * 0.6f);
            }
        }

        @Override
        public void onBackProgressed(BackEvent e) {
            if (!drawer) return;
            float p = e.getProgress(), s = 1f - 0.08f * p;
            h.drawer.setScaleX(s);
            h.drawer.setScaleY(s);
            h.drawer.setTranslationX((e.getSwipeEdge() == BackEvent.EDGE_LEFT ? 1 : -1) * p * Ui.dp(16));
            h.peek(p);
        }

        @Override
        public void onBackCancelled() {
            if (!drawer) return;
            drawer = false;
            h.drawer.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(220).start();
            h.peek(0f);
        }

        @Override
        public void onBackInvoked() {
            drawer = false;
            h.back();
        }
    }
}
