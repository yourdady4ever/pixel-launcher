package com.jostin.launcher;

import android.annotation.TargetApi;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * JostinOS 2.0 · Gesto atrás con vista previa (Android 14+).
 * Mientras deslizas desde la orilla, lo que vas a cerrar (una hoja, un panel o el cajón) se encoge un poco y
 * se va hacia tu dedo; si sueltas se cierra desde ahí, y si te arrepientes regresa a su lugar.
 * En Android 13 o antes sigue el botón atrás de siempre (MainActivity.onBackPressed).
 */
@TargetApi(34)
final class BackPreview implements OnBackAnimationCallback {
    private static final int NONE = 0, SHEET = 1, PANEL = 2, DRAWER = 3;

    private final MainActivity a;
    private int target;
    private View view, dim;

    private BackPreview(MainActivity a) {
        this.a = a;
    }

    static void install(MainActivity a) {
        a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new BackPreview(a));
    }

    @Override
    public void onBackStarted(BackEvent e) {
        target = NONE;
        view = null;
        dim = null;
        ViewGroup sheet = Sheet.top(a);
        ViewGroup overlay = a.overlayLayer();
        if (sheet != null && sheet.getChildCount() >= 2) {
            target = SHEET;
            dim = sheet.getChildAt(0);
            view = sheet.getChildAt(1);
        } else if (overlay.getVisibility() == View.VISIBLE && overlay.getChildCount() > 0) {
            target = PANEL;
            dim = overlay;
            view = overlay.getChildAt(overlay.getChildCount() - 1);
        } else if (a.drawerShown()) {
            target = DRAWER;
            view = a.drawerView();
        }
        if (view == null) return;
        view.animate().cancel();
        view.setPivotX(view.getWidth() / 2f);
        // Las hojas salen de abajo: se encogen hacia abajo; lo demás hacia el centro
        view.setPivotY(target == SHEET ? view.getHeight() : view.getHeight() / 2f);
    }

    @Override
    public void onBackProgressed(BackEvent e) {
        if (view == null) return;
        float p = e.getProgress();
        float side = e.getSwipeEdge() == BackEvent.EDGE_LEFT ? 1f : -1f;
        float s = 1f - (target == DRAWER ? 0.1f : 0.07f) * p;
        view.setScaleX(s);
        view.setScaleY(s);
        view.setTranslationX(side * p * Ui.dp(a, 14));
        if (target == SHEET) {
            view.setTranslationY(p * Ui.dp(a, 36));
            if (dim != null) dim.setAlpha(1f - 0.4f * p);
        } else if (target == PANEL) {
            if (dim != null) dim.setAlpha(1f - 0.25f * p);
        } else if (target == DRAWER) {
            // Inicio se asoma detrás del cajón
            a.peekHome(0.45f * p);
        }
    }

    @Override
    public void onBackCancelled() {
        if (view == null) return;
        DecelerateInterpolator ease = new DecelerateInterpolator(2f);
        android.view.ViewPropertyAnimator back = view.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(220).setInterpolator(ease);
        if (target == SHEET) back.translationY(0f);
        back.start();
        if (dim != null) dim.animate().alpha(1f).setDuration(220).start();
        if (target == DRAWER) a.peekHome(-1f);
        view = null;
    }

    @Override
    public void onBackInvoked() {
        // Se cierra desde donde lo dejó tu dedo (el cajón recupera su tamaño al terminar de esconderse)
        view = null;
        a.handleBack();
    }
}
