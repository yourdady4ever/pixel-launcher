package com.jostin.prisma;

import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Lista de apps. Todo el trabajo pesado (leer apps y dibujar íconos) va en un hilo aparte:
 * primero salen los íconos que se ven en el inicio y luego el resto, sin trabar la pantalla.
 */
final class Apps {
    interface Listener {
        void onApps();

        void onIcons();
    }

    private static final class Cached {
        final Bitmap icon;
        final int color, style, size;

        Cached(Bitmap i, int c, int st, int sz) {
            icon = i;
            color = c;
            style = st;
            size = sz;
        }
    }

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Handler WORK;

    static {
        HandlerThread t = new HandlerThread("PrismaApps", Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        WORK = new Handler(t.getLooper());
    }

    static ArrayList<AppInfo> all = new ArrayList<>();
    static HashMap<String, AppInfo> byKey = new HashMap<>();
    static boolean loaded;
    static Listener listener;
    private static final HashMap<String, Cached> cache = new HashMap<>();
    private static volatile int gen;

    private Apps() {
    }

    static void load(Context ctx, Set<String> first) {
        final Context c = ctx.getApplicationContext();
        final int g = ++gen;
        final int style = Store.iconStyle;
        WORK.post(() -> {
            if (g != gen) return;
            LauncherApps la = c.getSystemService(LauncherApps.class);
            UserManager um = c.getSystemService(UserManager.class);
            ArrayList<AppInfo> list = new ArrayList<>();
            try {
                for (UserHandle u : la.getProfiles()) {
                    long serial = um.getSerialNumberForUser(u);
                    for (LauncherActivityInfo i : la.getActivityList(null, u)) list.add(new AppInfo(i, serial));
                }
            } catch (Throwable ignored) {
            }
            for (AppInfo a : list) {
                Cached ch = cache.get(a.key);
                if (ch != null && ch.style == style && ch.size == Icons.size) {
                    a.icon = ch.icon;
                    a.setColor(ch.color);
                }
            }
            Collator col = Collator.getInstance(Ui.ES);
            col.setStrength(Collator.PRIMARY);
            Collections.sort(list, (x, y) -> col.compare(x.label, y.label));
            for (AppInfo a : list) if (a.icon == null && first.contains(a.key)) render(c, a, style);
            if (g != gen) return;
            HashMap<String, AppInfo> map = new HashMap<>();
            for (AppInfo a : list) map.put(a.key, a);
            MAIN.post(() -> {
                if (g != gen) return;
                all = list;
                byKey = map;
                loaded = true;
                if (listener != null) listener.onApps();
            });
            for (AppInfo a : list) {
                if (g != gen) return;
                if (a.icon == null) render(c, a, style);
            }
            // Siempre se avisa: con los colores ya medidos el cajón se acomoda por arcoíris
            MAIN.post(() -> {
                if (g == gen && listener != null) listener.onIcons();
            });
        });
    }

    /** Cambió el estilo o el tamaño: se redibujan los íconos sin quitar los viejos mientras tanto. */
    static void restyle(Context ctx) {
        final Context c = ctx.getApplicationContext();
        final ArrayList<AppInfo> list = all;
        final int style = Store.iconStyle;
        final int g = gen;
        WORK.post(() -> {
            cache.clear();
            for (AppInfo a : list) {
                if (g != gen) return;
                render(c, a, style);
            }
            MAIN.post(() -> {
                if (listener != null) listener.onIcons();
            });
        });
    }

    static void changed(Context ctx, String pkg, Set<String> first) {
        WORK.post(() -> {
            Iterator<Map.Entry<String, Cached>> it = cache.entrySet().iterator();
            while (it.hasNext()) if (it.next().getKey().startsWith(pkg + "/")) it.remove();
        });
        load(ctx, first);
    }

    private static void render(Context c, AppInfo a, int style) {
        try {
            Icons.render(c, a, style);
        } catch (Throwable ignored) {
        }
        if (a.icon != null) cache.put(a.key, new Cached(a.icon, a.color, style, Icons.size));
    }
}
