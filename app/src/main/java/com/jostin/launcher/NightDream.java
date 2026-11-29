package com.jostin.launcher;

import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * Protector de pantalla de Android (se ve mientras el teléfono carga o está en su base Pixelsnap):
 * tu fondo de Jostin OS con el reloj, tu pez dormido y cuánto lleva la carga.
 * Todo se mueve un poco cada minuto para no marcar la pantalla, y no usa internet (el pez sale del último dato guardado).
 */
public class NightDream extends DreamService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Backdrop backdrop;
    private ClockView clock;
    private LinearLayout box;
    private TextView fish, zz, info;
    private int step = 0;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (clock == null) return;
            clock.refresh();
            paintInfo();
            step++;
            float d = getResources().getDisplayMetrics().density;
            float dx = (float) Math.sin(step * 1.7) * 28 * d, dy = (float) Math.cos(step * 1.3) * 40 * d;
            (box != null ? box : clock).animate().translationX(dx).translationY(dy).setDuration(2000).start();
            handler.postDelayed(this, 60_000);
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        Ui.init(this);
        Theme.recompute(this);
        FrameLayout root = new FrameLayout(this);
        backdrop = new Backdrop(this);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        clock = new ClockView(this, backdrop);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        // El pez dormido, con su color y su nombre (del último dato que guardó el gadget)
        zz = Ui.text(this, "z Z", 14, 0x99FFFFFF, Ui.REGULAR);
        zz.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams zl = new LinearLayout.LayoutParams(-2, -2);
        zl.topMargin = Ui.dp(this, 26);
        zl.leftMargin = Ui.dp(this, 110);
        box.addView(zz, zl);
        fish = Ui.text(this, "", 18, 0xFF3DFF7A, Ui.REGULAR);
        fish.setTypeface(Typeface.MONOSPACE);
        box.addView(fish, new LinearLayout.LayoutParams(-2, -2));
        info = Ui.text(this, "", 13, 0xB3FFFFFF, Ui.MEDIUM);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
        il.topMargin = Ui.dp(this, 10);
        box.addView(info, il);
        root.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        paintInfo();
        setContentView(root);
        backdrop.setParallax(false);
        backdrop.setSmooth(false);
        backdrop.useCurrent();
        backdrop.setScreenDim(0.35f);
        clock.rebuild();
    }

    /** El pez (si tienes uno conectado) y la carga: con cable, sin cable o en base. */
    private void paintInfo() {
        if (fish == null) return;
        Gadgets.Pez pz = null;
        try {
            String raw = PezKey.get(this) == null ? null : Prefs.sp(this).getString("pez_last", null);
            if (raw != null) pz = new Gadgets.Pez(new JSONObject(raw));
        } catch (Exception ignored) {
            // sin pez guardado
        }
        if (pz == null) {
            fish.setVisibility(android.view.View.GONE);
            zz.setVisibility(android.view.View.GONE);
        } else {
            StringBuilder b = new StringBuilder("><(((");
            for (int i = 0; i < 7; i++) b.append(pz.fill);
            b.append("-)>");
            fish.setText(b);
            try {
                fish.setTextColor(Color.parseColor(pz.color));
            } catch (Exception e) {
                fish.setTextColor(0xFF3DFF7A);
            }
            // Las zetas cambian cada minuto, como si respirara
            zz.setText(step % 2 == 0 ? "z Z" : "Z z");
        }
        String charge = "";
        try {
            Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int plug = bi.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                int pct = lv < 0 || sc <= 0 ? -1 : lv * 100 / sc;
                String how = plug == BatteryManager.BATTERY_PLUGGED_WIRELESS ? "cargando sin cable"
                        : plug == 8 /* BATTERY_PLUGGED_DOCK */ ? "en su base" : plug != 0 ? "cargando" : "";
                if (pct >= 0) charge = pct + "%" + (how.isEmpty() ? "" : " · " + how) + (pct >= 100 && plug != 0 ? " · lista" : "");
            }
        } catch (Exception ignored) {
            // sin datos de batería
        }
        String who = pz == null ? "" : ("PEZ".equals(pz.name) ? "Tu pez" : pz.name) + " duerme";
        info.setText(who.isEmpty() ? charge : charge.isEmpty() ? who : who + "\n" + charge);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (backdrop != null) backdrop.setRunning(true);
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    public void onDreamingStopped() {
        super.onDreamingStopped();
        handler.removeCallbacks(tick);
        if (backdrop != null) backdrop.setRunning(false);
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(tick);
        if (backdrop != null) backdrop.setRunning(false);
    }
}
