package com.jostin.prisma;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashSet;

/** Puntos de notificación: solo se fija QUÉ apps tienen avisos pendientes, nunca lee ni guarda su contenido. */
public final class Dots extends NotificationListenerService {
    private static final HashSet<String> pkgs = new HashSet<>();
    static Runnable listener;

    static boolean has(String p) {
        return pkgs.contains(p);
    }

    @Override
    public void onListenerConnected() {
        sync();
    }

    @Override
    public void onListenerDisconnected() {
        if (!pkgs.isEmpty()) {
            pkgs.clear();
            changed();
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        sync();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        sync();
    }

    private void sync() {
        HashSet<String> n = new HashSet<>();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification s : all) if (s.isClearable() && !s.isOngoing()) n.add(s.getPackageName());
        } catch (Throwable ignored) {
        }
        if (!n.equals(pkgs)) {
            pkgs.clear();
            pkgs.addAll(n);
            changed();
        }
    }

    private static void changed() {
        if (listener != null) listener.run();
    }
}
