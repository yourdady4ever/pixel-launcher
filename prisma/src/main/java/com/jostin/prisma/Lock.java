package com.jostin.prisma;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

/** Solo sirve para apagar la pantalla con doble toque en el inicio. No lee nada de la pantalla. */
public final class Lock extends AccessibilityService {
    private static Lock self;

    static boolean lock() {
        return self != null && Build.VERSION.SDK_INT >= 28 && self.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    static boolean on() {
        return self != null;
    }

    @Override
    protected void onServiceConnected() {
        self = this;
    }

    @Override
    public boolean onUnbind(Intent i) {
        self = null;
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
    }

    @Override
    public void onInterrupt() {
    }
}
