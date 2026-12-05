package com.jostin.prisma;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Ajustes de JostinOS 3. Todo se aplica al regresar al inicio. */
public final class Ajustes extends Activity {
    private LinearLayout col;
    private ScrollView sv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Store.load(this);
        Prisma.refresh(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col);
        sv.setOnApplyWindowInsetsListener((v, ins) -> {
            col.setPadding(Ui.dp(18), ins.getSystemWindowInsetTop() + Ui.dp(18), Ui.dp(18), ins.getSystemWindowInsetBottom() + Ui.dp(28));
            return ins.consumeSystemWindowInsets();
        });
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void changed() {
        Store.saveSettings();
        Prisma.refresh(this);
        int y = sv.getScrollY();
        build();
        sv.post(() -> sv.scrollTo(0, y));
    }

    private void build() {
        col.removeAllViews();
        getWindow().getDecorView().setBackgroundColor(Ui.mix(Prisma.cur[0], 0xFF000000, 0.25f));
        col.addView(new Header(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(150)));

        if (!isHome()) {
            LinearLayout c = card();
            action(c, "Hacer JostinOS 3 tu inicio", "Tu otro launcher se queda instalado; puedes regresar cuando quieras", () -> {
                if (!start(new Intent(Settings.ACTION_HOME_SETTINGS))) start(new Intent(Settings.ACTION_SETTINGS));
            });
        }

        section("Colores");
        LinearLayout pc = card();
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        hs.setFadingEdgeLength(Ui.dp(24));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(4));
        View selected = null;
        for (int i = 0; i < Prisma.IDS.length; i++) {
            String id = Prisma.IDS[i];
            if ("android".equals(id) && Build.VERSION.SDK_INT < 31) continue;
            Swatch s = new Swatch(this, id, Prisma.NAMES[i], id.equals(Store.palette));
            s.setOnClickListener(v -> {
                Store.palette = id;
                Ui.tick(v);
                changed();
            });
            row.addView(s, new LinearLayout.LayoutParams(Ui.dp(84), Ui.dp(108)));
            if (id.equals(Store.palette)) selected = s;
        }
        hs.addView(row);
        pc.addView(hs);
        final View sel = selected;
        if (sel != null) hs.post(() -> hs.scrollTo(Math.max(0, sel.getLeft() - (hs.getWidth() - sel.getWidth()) / 2), 0));
        hint(pc, "Automático cambia con la hora: Caramelo en la mañana, Océano de día, Atardecer al caer la tarde y Aurora en la noche.");
        choice(pc, "Fondo", new String[]{"Prisma", "Tu fondo de pantalla"}, Store.bg, v -> {
            Store.bg = v;
            changed();
        });

        section("Íconos");
        LinearLayout ic = card();
        choice(ic, "Estilo", new String[]{"Originales", "Prisma", "Cristal"}, Store.iconStyle, v -> {
            Store.iconStyle = v;
            changed();
        });
        hint(ic, "Prisma pinta cada ícono con un degradado de su propio color; Cristal los vuelve de vidrio.");
        toggle(ic, "Brillo de color", "Un resplandor suave del color de cada app", Store.glow, v -> {
            Store.glow = v;
            changed();
        });
        toggle(ic, "Nombres", "Mostrar el nombre debajo de cada app", Store.labels, v -> {
            Store.labels = v;
            changed();
        });
        slider(ic, "Tamaño", Store.iconScale, v -> {
            Store.iconScale = v;
            Store.saveSettings();
        });

        section("Inicio");
        LinearLayout hc = card();
        choice(hc, "Columnas", new String[]{"4", "5"}, Store.cols == 5 ? 1 : 0, v -> {
            Store.cols = v == 1 ? 5 : 4;
            changed();
        });
        toggle(hc, "Doble toque para bloquear", Lock.on() ? "Listo" : "Necesita activar «Bloqueo de JostinOS 3» en Accesibilidad", Store.lock, v -> {
            Store.lock = v;
            changed();
            if (v && !Lock.on()) explainLock();
        });
        toggle(hc, "Puntos de notificación", dotsOn() ? "Solo ve qué apps tienen avisos, no lo que dicen" : "Necesita permiso de notificaciones", Store.dots, v -> {
            Store.dots = v;
            changed();
            if (v && !dotsOn()) start(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });
        toggle(hc, "Vibración", "Toquecitos al mover y al mantener presionado", Store.haptics, v -> {
            Store.haptics = v;
            changed();
        });

        section("Cajón");
        LinearLayout dc = card();
        choice(dc, "Orden", new String[]{"Por color", "A – Z"}, Store.sort, v -> {
            Store.sort = v;
            changed();
        });
        toggle(dc, "Abrir el teclado", "Al abrir el cajón, listo para buscar", Store.keyboard, v -> {
            Store.keyboard = v;
            changed();
        });
        action(dc, "Apps ocultas", Store.hidden.isEmpty() ? "Ninguna" : Store.hidden.size() + " oculta" + (Store.hidden.size() == 1 ? "" : "s"), this::hiddenDialog);

        section("Acerca de");
        LinearLayout ac = card();
        String ver = "3.0";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        action(ac, "JostinOS 3 · Prisma", "Versión " + ver + " · un millón de colores, cero cuadros de más", null);
    }

    // ── Piezas ──────────────────────────────────────────────────────────────

    private void section(String s) {
        TextView t = Ui.text(this, s, 13, Prisma.accent(), Ui.MEDIUM);
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setPadding(Ui.dp(8), Ui.dp(26), 0, Ui.dp(10));
        col.addView(t);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        c.setBackground(Ui.round(0x14FFFFFF, 0x1AFFFFFF, 26));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.bottomMargin = Ui.dp(4);
        col.addView(c, l);
        return c;
    }

    private void hint(LinearLayout c, String s) {
        TextView t = Ui.text(this, s, 13, 0x99FFFFFF, Ui.REGULAR);
        t.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), Ui.dp(8));
        t.setLineSpacing(0, 1.15f);
        c.addView(t);
    }

    private LinearLayout rowBox(String title, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        r.setMinimumHeight(Ui.dp(60));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, title, 16, 0xFFFFFFFF, Ui.REGULAR));
        if (sub != null) {
            TextView st = Ui.text(this, sub, 13, 0x99FFFFFF, Ui.REGULAR);
            st.setPadding(0, Ui.dp(2), 0, 0);
            texts.addView(st);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private void toggle(LinearLayout c, String title, String sub, boolean on, Consumer<Boolean> set) {
        LinearLayout r = rowBox(title, sub);
        Switch sw = new Switch(this);
        sw.setChecked(on);
        int a = Prisma.accent();
        sw.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0xFFFFFFFF, 0xFFB8B8C4}));
        sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{a, 0x55FFFFFF}));
        sw.setOnCheckedChangeListener((v, b) -> {
            Ui.tick(v);
            set.accept(b);
        });
        r.addView(sw);
        r.setOnClickListener(v -> sw.toggle());
        r.setBackground(Ui.ripple(null, 20));
        c.addView(r);
    }

    private void action(LinearLayout c, String title, String sub, Runnable run) {
        LinearLayout r = rowBox(title, sub);
        if (run != null) {
            TextView arrow = Ui.text(this, "›", 24, 0x80FFFFFF, Ui.LIGHT);
            r.addView(arrow);
            r.setBackground(Ui.ripple(null, 20));
            r.setOnClickListener(v -> run.run());
        }
        c.addView(r);
    }

    private void choice(LinearLayout c, String title, String[] opts, int sel, IntConsumer set) {
        LinearLayout r = rowBox(title, null);
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(Ui.round(0x14FFFFFF, 0, 20));
        seg.setPadding(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
        for (int i = 0; i < opts.length; i++) {
            final int k = i;
            TextView t = Ui.text(this, opts[i], 13, i == sel ? 0xFF101018 : 0xDDFFFFFF, Ui.MEDIUM);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            if (i == sel) t.setBackground(Ui.round(Prisma.accent(), 0, 17));
            t.setOnClickListener(v -> {
                if (k == sel) return;
                Ui.tick(v);
                set.accept(k);
            });
            seg.addView(t);
        }
        r.addView(seg);
        c.addView(r);
    }

    private void slider(LinearLayout c, String title, float value, Consumer<Float> set) {
        LinearLayout r = rowBox(title, null);
        TextView pct = Ui.text(this, Math.round(value * 100) + " %", 13, 0xB3FFFFFF, Ui.MEDIUM);
        SeekBar sb = new SeekBar(this);
        sb.setMax(8);
        sb.setProgress(Math.round((value - 0.8f) / 0.05f));
        sb.setProgressTintList(ColorStateList.valueOf(Prisma.accent()));
        sb.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x55FFFFFF));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                float v = 0.8f + p * 0.05f;
                pct.setText(Math.round(v * 100) + " %");
                if (user) {
                    Ui.tick(s);
                    set.accept(v);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        r.addView(sb, new LinearLayout.LayoutParams(Ui.dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(pct, new LinearLayout.LayoutParams(Ui.dp(48), ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(r);
    }

    // ── Diálogos y estado ───────────────────────────────────────────────────

    private void explainLock() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Doble toque para bloquear")
                .setMessage("Android solo deja apagar la pantalla a un servicio de accesibilidad. En la lista que se va a abrir, busca «Bloqueo de JostinOS 3» y actívalo. No lee nada de tu pantalla: solo la apaga cuando das doble toque en un hueco del inicio.")
                .setPositiveButton("Abrir Accesibilidad", (d, w) -> start(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Ahora no", null)
                .show();
    }

    private void hiddenDialog() {
        final ArrayList<String> keys = new ArrayList<>(Store.hidden);
        if (keys.isEmpty()) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("Apps ocultas")
                    .setMessage("No hay ninguna. Para ocultar una, mantenla presionada en el cajón y toca «Ocultar del cajón».")
                    .setPositiveButton("Listo", null).show();
            return;
        }
        String[] names = new String[keys.size()];
        boolean[] checked = new boolean[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            AppInfo a = Apps.byKey.get(keys.get(i));
            names[i] = a != null ? a.label : keys.get(i).replaceAll("/.*", "");
            checked[i] = true;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("Apps ocultas")
                .setMultiChoiceItems(names, checked, (d, w, c) -> checked[w] = c)
                .setPositiveButton("Guardar", (d, w) -> {
                    for (int i = 0; i < keys.size(); i++) if (!checked[i]) Store.hidden.remove(keys.get(i));
                    changed();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private boolean isHome() {
        ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
    }

    private boolean dotsOn() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(new ComponentName(this, Dots.class).flattenToString());
    }

    private boolean start(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ── Vistas propias ──────────────────────────────────────────────────────

    /** Título con el degradado de tu paleta y una muestra grande de los colores. */
    private static final class Header extends View {
        private final TextPaint big = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

        Header(Context c) {
            super(c);
            big.setTypeface(Ui.THIN);
            big.setTextSize(Ui.sp(46));
            small.setTypeface(Ui.MEDIUM);
            small.setTextSize(Ui.sp(14));
            small.setColor(0xB3FFFFFF);
            small.setLetterSpacing(0.3f);
        }

        @Override
        protected void onDraw(Canvas c) {
            int[] p = Prisma.cur;
            float r = Ui.dp(46), cx = getWidth() - r - Ui.dp(10), cy = getHeight() / 2f;
            Prisma.swatch(c, p, cx, cy, r, tmp);
            float w = big.measureText("JostinOS 3");
            big.setShader(new LinearGradient(Ui.dp(6), 0, Ui.dp(6) + w, 0, new int[]{Ui.mix(p[1], 0xFFFFFFFF, 0.35f), 0xFFFFFFFF, Ui.mix(p[4], 0xFFFFFFFF, 0.35f)},
                    null, Shader.TileMode.CLAMP));
            c.drawText("JostinOS 3", Ui.dp(6), cy + Ui.dp(6), big);
            c.drawText("PRISMA", Ui.dp(9), cy + Ui.dp(36), small);
        }
    }

    /** Muestra circular de una paleta con su nombre. */
    private static final class Swatch extends View {
        private final String id, name;
        private final boolean on;
        private final Paint tmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        Swatch(Context c, String id, String name, boolean on) {
            super(c);
            this.id = id;
            this.name = name;
            this.on = on;
            t.setTextSize(Ui.sp(12));
            t.setTextAlign(Paint.Align.CENTER);
            t.setColor(on ? 0xFFFFFFFF : 0xB3FFFFFF);
            t.setTypeface(on ? Ui.MEDIUM : Ui.REGULAR);
            setContentDescription(name);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, r = Ui.dp(29), cy = Ui.dp(8) + r;
            int[] p = Prisma.colors(getContext(), id);
            if (on) {
                tmp.setShader(null);
                tmp.setStyle(Paint.Style.STROKE);
                tmp.setStrokeWidth(Ui.dp(2.5f));
                tmp.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, r + Ui.dp(4), tmp);
                tmp.setStyle(Paint.Style.FILL);
            }
            Prisma.swatch(c, p, cx, cy, r, tmp);
            if ("auto".equals(id)) {
                // Automático: medio círculo de la paleta de ahorita y medio de la siguiente
                t.setColor(0xFFFFFFFF);
                c.drawText("◐", cx, cy + t.getTextSize() * 0.35f, t);
                t.setColor(on ? 0xFFFFFFFF : 0xB3FFFFFF);
            }
            String s = android.text.TextUtils.ellipsize(name, t, getWidth() - Ui.dp(4), android.text.TextUtils.TruncateAt.END).toString();
            c.drawText(s, cx, cy + r + Ui.dp(22), t);
        }
    }
}
