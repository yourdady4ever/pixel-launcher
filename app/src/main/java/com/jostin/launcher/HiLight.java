package com.jostin.launcher;

import android.content.Context;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Las luces HiLight del Pixel 11 Pro (el aro junto al flash), manejadas con Shizuku.
 * Android no da una API pública, pero su servicio de luces deja abrir una sesión a quien corre como «shell».
 * La sesión está amarrada a TOKEN, que vive en Jostin: si Jostin se cierra, Android apaga las luces solo.
 * Siempre se apagan al terminar cada efecto; nunca se quedan prendidas.
 */
final class HiLight {
    private HiLight() {}

    /** Segmentos del aro. */
    static final int N = 8;
    private static final String PREF = "hilight";
    private static final IBinder TOKEN = new Binder();
    private static final ExecutorService BG = Executors.newSingleThreadExecutor();
    private static volatile boolean busy;

    /** Solo los Pixel con aro HiLight (11 Pro y 11 Pro XL). */
    static boolean supported() {
        String m = Build.MODEL == null ? "" : Build.MODEL;
        return m.contains("Pixel 11 Pro");
    }

    static boolean enabled(Context c) {
        return Prefs.sp(c).getBoolean(PREF, true);
    }

    static void setEnabled(Context c, boolean on) {
        Prefs.sp(c).edit().putBoolean(PREF, on).apply();
    }

    static boolean ready(Context c) {
        return supported() && enabled(c) && Shizu.listo(c);
    }

    private static int scale(int color, float f) {
        f = Math.max(0f, Math.min(1f, f));
        int r = (int) (((color >> 16) & 255) * f), g = (int) (((color >> 8) & 255) * f), b = (int) ((color & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static boolean set(Context c, int[] colors) {
        String r = Shizu.call(c, s -> s.lights(TOKEN, colors));
        return r != null && r.startsWith("ok");
    }

    private static void off(Context c) {
        Shizu.call(c, s -> s.lights(TOKEN, new int[0]));
    }

    private static void nap(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** El aro respira en un color: sube y baja «times» veces y se apaga. */
    static void pulse(Context c, int color, int times) {
        if (!ready(c) || busy) return;
        busy = true;
        Context app = c.getApplicationContext();
        BG.execute(() -> {
            try {
                int[] cols = new int[N];
                for (int t = 0; t < times; t++) {
                    // ~1.6 s por respiro: sube a todo el brillo y baja a un resplandor (en la prueba real, 2 s tenues no se veían)
                    for (int k = 0; k <= 16; k++) {
                        float f = k <= 8 ? k / 8f : (16 - k) / 8f;
                        java.util.Arrays.fill(cols, scale(color, 0.12f + 0.88f * f));
                        if (!set(app, cols)) return;
                        nap(100);
                    }
                }
            } finally {
                off(app);
                busy = false;
            }
        });
    }

    /** Una luz que da la vuelta al aro con su estela (para probar y para avisos cortos). */
    static void spin(Context c, int color, int turns) {
        if (!ready(c) || busy) return;
        busy = true;
        Context app = c.getApplicationContext();
        BG.execute(() -> {
            try {
                int[] cols = new int[N];
                // Aro completo un segundo, para que se note que empezó
                java.util.Arrays.fill(cols, color);
                if (!set(app, cols)) return;
                nap(1000);
                for (int step = 0; step < turns * N; step++) {
                    for (int i = 0; i < N; i++) {
                        int d = Math.floorMod(step - i, N);
                        cols[i] = d == 0 ? color : d == 1 ? scale(color, 0.7f) : d == 2 ? scale(color, 0.4f) : d == 3 ? scale(color, 0.18f) : scale(color, 0.05f);
                    }
                    if (!set(app, cols)) return;
                    nap(110);
                }
            } finally {
                off(app);
                busy = false;
            }
        });
    }

    /** El aro como barra de avance: «frac» de 0 a 1 prendido en ese color, unos segundos, y se apaga. */
    static void progress(Context c, int color, float frac, long showMs) {
        if (!ready(c) || busy) return;
        busy = true;
        Context app = c.getApplicationContext();
        BG.execute(() -> {
            try {
                int[] cols = new int[N];
                int lit = Math.round(Math.max(0f, Math.min(1f, frac)) * N);
                for (int i = 0; i < N; i++) cols[i] = i < lit ? color : scale(color, 0.06f);
                if (set(app, cols)) nap(showMs);
            } finally {
                off(app);
                busy = false;
            }
        });
    }
}
