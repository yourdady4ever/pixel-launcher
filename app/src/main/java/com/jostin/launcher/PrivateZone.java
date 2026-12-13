package com.jostin.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * El «otro cel»: una zona propia para el espacio privado de Android, con su propio fondo. Al entrar,
 * si está bloqueado, Android pide su bloqueo de inmediato; en cuanto se abre aparecen sus apps (el
 * segundo Instagram, Facebook, Discord…). Bloqueado no se ve nada de adentro, ni la lista ni cuántas hay.
 */
public final class PrivateZone extends Activity {
    /** Lo pide la zona; MainActivity pone el acceso en inicio al volver. */
    static volatile boolean pinRequested;

    private static final int NONE = 0, LOCKED = 1, OPEN = 2;

    static void open(Activity from) {
        boolean pinned = from instanceof MainActivity && ((MainActivity) from).hasPrivateAccess();
        from.startActivity(new Intent(from, PrivateZone.class).putExtra("pinned", pinned));
        from.overridePendingTransition(Screen.anim(from, "screen_enter"), Screen.anim(from, "stay_out"));
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Drawer.App> apps = new ArrayList<>();
    private Bg bg;
    private LinearLayout column;
    private FrameLayout body;
    private TextView sub;
    private ImageView gear;
    private LinearLayout footer;
    private TextView pinChip;
    private GridView grid;
    private int state = -1, loadGen;
    private boolean pinned;

    private final BroadcastReceiver profiles = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            refresh();
        }
    };

    private final LauncherApps.Callback packages = new LauncherApps.Callback() {
        private void changed(UserHandle u) {
            if (state == OPEN && u.equals(WorkApps.privateSpace(PrivateZone.this))) loadApps();
        }

        @Override public void onPackageRemoved(String pkg, UserHandle u) { changed(u); }
        @Override public void onPackageAdded(String pkg, UserHandle u) { changed(u); }
        @Override public void onPackageChanged(String pkg, UserHandle u) { changed(u); }
        @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { changed(u); }
        @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { changed(u); }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Ui.init(this);
        Sound.init(this);
        Ui.edgeToEdge(this, false);
        Ui.setLightBars(this, false);
        pinned = getIntent().getBooleanExtra("pinned", true);

        FrameLayout root = new FrameLayout(this);
        bg = new Bg(this);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(header(), new LinearLayout.LayoutParams(-1, -2));
        body = new FrameLayout(this);
        column.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        column.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        root.setOnApplyWindowInsetsListener((v, in) -> {
            int side = Ui.dp(this, 18);
            column.setPadding(side, in.getSystemWindowInsetTop() + Ui.dp(this, 8), side, in.getSystemWindowInsetBottom() + Ui.dp(this, 14));
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);

        IntentFilter f = new IntentFilter();
        f.addAction("android.intent.action.PROFILE_AVAILABLE");
        f.addAction("android.intent.action.PROFILE_UNAVAILABLE");
        f.addAction(Intent.ACTION_MANAGED_PROFILE_ADDED);
        f.addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(profiles, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(profiles, f);
        LauncherApps la = getSystemService(LauncherApps.class);
        if (la != null) la.registerCallback(packages, handler);

        refresh();
        // Un toque y ya: si está bloqueado, Android pide su bloqueo en cuanto aparece la zona
        if (saved == null && state == LOCKED) {
            handler.postDelayed(this::unlock, 280);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Al volver de la ventana del bloqueo (o de crear el espacio en Ajustes)
        refresh();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        try {
            unregisterReceiver(profiles);
        } catch (Exception ignored) {
            // ya estaba fuera
        }
        LauncherApps la = getSystemService(LauncherApps.class);
        if (la != null) la.unregisterCallback(packages);
    }

    @Override
    public void onBackPressed() {
        Sound.play(column, Sound.BACK);
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(Screen.anim(this, "stay_in"), Screen.anim(this, "screen_exit"));
    }

    // ==================== Estado ====================

    private void refresh() {
        UserHandle u = WorkApps.privateSpace(this);
        int now = u == null ? NONE : WorkApps.locked(this, u) ? LOCKED : OPEN;
        if (now == state) {
            if (now == OPEN) loadApps();
            return;
        }
        int before = state;
        state = now;
        body.removeAllViews();
        footer.removeAllViews();
        grid = null;
        apps.clear();
        gear.setVisibility(now == OPEN ? View.VISIBLE : View.GONE);
        if (now == NONE) {
            sub.setText("Aún no lo tienes");
            body.addView(createView(), new FrameLayout.LayoutParams(-1, -1));
        } else if (now == LOCKED) {
            sub.setText("Bloqueado");
            body.addView(lockedView(), new FrameLayout.LayoutParams(-1, -1));
        } else {
            sub.setText("Tu otro cel");
            body.addView(openView(), new FrameLayout.LayoutParams(-1, -1));
            buildFooter();
            loadApps();
        }
        bg.setOpen(now == OPEN, before != -1);
        if (before != -1) {
            body.setAlpha(0f);
            body.setTranslationY(Ui.dp(this, 18));
            body.animate().alpha(1f).translationY(0).setDuration(320).setInterpolator(new DecelerateInterpolator(2f)).start();
        }
    }

    private void unlock() {
        if (isFinishing()) return;
        if (!WorkApps.setPrivateLocked(this, false)) {
            Toast.makeText(this, "Android no dejó abrirlo; ábrelo desde Ajustes", Toast.LENGTH_SHORT).show();
        }
    }

    private void lockAndLeave() {
        WorkApps.setPrivateLocked(this, true);
        Toast.makeText(this, "Espacio privado bloqueado", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void loadApps() {
        final int gen = ++loadGen;
        new Thread(() -> {
            List<Drawer.App> list = WorkApps.loadPrivate(getApplicationContext());
            handler.post(() -> {
                // Si en lo que cargaba se bloqueó, no se enseña nada
                if (gen != loadGen || state != OPEN || isDestroyed()) return;
                apps.clear();
                apps.addAll(list);
                showApps();
            });
        }, "PrivateZone").start();
    }

    // ==================== Vistas ====================

    private View header() {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 18));
        ImageView back = round(Icons.BACK);
        back.setOnClickListener(v -> {
            Sound.play(v, Sound.BACK);
            finish();
        });
        h.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, "ESPACIO PRIVADO", 15, Ui.TEXT, Ui.DISPLAY);
        title.setLetterSpacing(0.14f);
        title.setSingleLine(true);
        texts.addView(title);
        sub = Ui.text(this, "", 13, 0xFFB9A8FF, Ui.REGULAR);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = Ui.dp(this, 5);
        texts.addView(sub, sl);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Ui.dp(this, 14);
        h.addView(texts, tl);

        gear = round(Icons.GEAR);
        gear.setOnClickListener(v -> {
            Sound.play(v, Sound.TAP);
            if (!WorkApps.openPrivateSettings(this)) Toast.makeText(this, "Ábrelo desde Ajustes › Seguridad y privacidad", Toast.LENGTH_SHORT).show();
        });
        gear.setVisibility(View.GONE);
        h.addView(gear, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        return h;
    }

    /** Bloqueado: solo el candado. Nada de adentro se asoma. */
    private View lockedView() {
        LinearLayout v = centered();
        v.addView(bigLock(), new LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 112)));
        v.addView(title("Bloqueado"), gap(26));
        v.addView(note("Entra con el bloqueo de tu espacio privado"), gap(8));
        TextView b = pill("Desbloquear", true);
        b.setOnClickListener(x -> {
            Sound.play(x, Sound.TOGGLE);
            unlock();
        });
        v.addView(b, gap(30));
        return v;
    }

    private View createView() {
        LinearLayout v = centered();
        v.addView(bigLock(), new LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 112)));
        boolean can = WorkApps.privateSupported();
        v.addView(title(can ? "Tu otro cel, adentro del tuyo" : "Tu Android no lo tiene"), gap(26));
        v.addView(note(can
                ? "Instala ahí otro Instagram, Facebook o Discord con otra cuenta. Se esconde y solo entras con su propio bloqueo."
                : "El espacio privado llega con Android 15."), gap(10));
        if (can) {
            TextView b = pill("Crearlo en Ajustes", true);
            b.setOnClickListener(x -> {
                Sound.play(x, Sound.TAP);
                if (!WorkApps.openPrivateSettings(this)) Toast.makeText(this, "Ábrelo desde Ajustes › Seguridad y privacidad › Espacio privado", Toast.LENGTH_LONG).show();
            });
            v.addView(b, gap(30));
        }
        return v;
    }

    private View openView() {
        FrameLayout f = new FrameLayout(this);
        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(Ui.dp(this, 22));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setVerticalScrollBarEnabled(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        grid.setAdapter(adapter);
        f.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private void showApps() {
        if (grid == null) return;
        View parent = (View) grid.getParent();
        if (apps.isEmpty() && parent instanceof FrameLayout && ((FrameLayout) parent).getChildCount() == 1) {
            LinearLayout e = centered();
            e.addView(title("Todavía no hay apps"), new LinearLayout.LayoutParams(-2, -2));
            e.addView(note("Toca «Instalar apps» y baja otro Instagram, Facebook o Discord. Lo de aquí va aparte, con otra cuenta."), gap(8));
            e.setTag("empty");
            ((FrameLayout) parent).addView(e, new FrameLayout.LayoutParams(-1, -1));
        } else if (!apps.isEmpty() && parent instanceof FrameLayout) {
            View e = parent.findViewWithTag("empty");
            if (e != null) ((FrameLayout) parent).removeView(e);
        }
        adapter.notifyDataSetChanged();
    }

    private void buildFooter() {
        if (!pinned) {
            pinChip = Ui.text(this, "＋  Poner acceso en tu inicio", 14, Ui.TEXT, Ui.MEDIUM);
            pinChip.setGravity(Gravity.CENTER);
            int p = Ui.dp(this, 12);
            pinChip.setPadding(p, p, p, p);
            pinChip.setBackground(Ui.outline(this, 0x148B6CFF, 0x558B6CFF, 22));
            Ui.pressable(pinChip, 0.96f);
            pinChip.setOnClickListener(v -> {
                Sound.play(v, Sound.TAP);
                pinRequested = true;
                finish();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.bottomMargin = Ui.dp(this, 12);
            footer.addView(pinChip, cl);
        }
        LinearLayout row = new LinearLayout(this);
        TextView install = pill("Instalar apps", false);
        install.setOnClickListener(v -> {
            Sound.play(v, Sound.TAP);
            if (!WorkApps.installPrivate(this)) Toast.makeText(this, "No encontré la tienda del espacio privado", Toast.LENGTH_SHORT).show();
        });
        row.addView(install, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView lock = pill("Bloquear y salir", true);
        lock.setOnClickListener(v -> {
            Sound.play(v, Sound.TOGGLE);
            lockAndLeave();
        });
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -2, 1f);
        ll.leftMargin = Ui.dp(this, 10);
        row.addView(lock, ll);
        footer.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            LinearLayout cell = (LinearLayout) convert;
            if (cell == null) {
                cell = new LinearLayout(PrivateZone.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                ImageView icon = new ImageView(PrivateZone.this);
                cell.addView(icon, new LinearLayout.LayoutParams(Ui.dp(PrivateZone.this, 56), Ui.dp(PrivateZone.this, 56)));
                TextView label = Ui.text(PrivateZone.this, "", 12, 0xE6FFFFFF, Ui.MEDIUM);
                label.setGravity(Gravity.CENTER);
                label.setMaxLines(1);
                label.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = Ui.dp(PrivateZone.this, 8);
                cell.addView(label, lp);
                Ui.pressable(cell, 0.9f);
            }
            Drawer.App x = apps.get(i);
            ImageView icon = (ImageView) cell.getChildAt(0);
            icon.setImageDrawable(x.badged);
            ((TextView) cell.getChildAt(1)).setText(x.label);
            cell.setOnClickListener(v -> launch(x, icon));
            cell.setOnLongClickListener(v -> {
                Sound.play(v, Sound.HOLD);
                actions(x);
                return true;
            });
            return cell;
        }
    };

    private void launch(Drawer.App x, View from) {
        Sound.play(from, Sound.OPEN);
        Bundle opts = ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        WorkApps.launch(this, x, from, opts);
    }

    private void actions(Drawer.App x) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(x.label)
                .setItems(new String[]{"Información de la app", "Desinstalar"}, (d, w) -> {
                    if (w == 0) {
                        WorkApps.info(this, x);
                    } else {
                        Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + x.pkg));
                        i.putExtra(Intent.EXTRA_USER, x.user);
                        try {
                            startActivity(i);
                        } catch (Exception e) {
                            WorkApps.info(this, x);
                        }
                    }
                })
                .show();
    }

    // ==================== Piezas ====================

    private ImageView round(Icons.Shape shape) {
        ImageView b = new ImageView(this);
        Icons.Line d = Icons.of(shape);
        d.setColor(0xF0FFFFFF);
        b.setImageDrawable(d);
        int p = Ui.dp(this, 11);
        b.setPadding(p, p, p, p);
        b.setBackground(Ui.outline(this, 0x14FFFFFF, 0x26FFFFFF, 23));
        Ui.pressable(b, 0.88f);
        return b;
    }

    private View bigLock() {
        ImageView iv = new ImageView(this);
        Icons.Line d = Icons.of(Icons.LOCK);
        d.setColor(0xFFFFFFFF);
        iv.setImageDrawable(d);
        int p = Ui.dp(this, 34);
        iv.setPadding(p, p, p, p);
        iv.setBackground(Ui.outline(this, 0x1A8B6CFF, 0x668B6CFF, 56));
        return iv;
    }

    private LinearLayout centered() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 18);
        v.setPadding(p, 0, p, Ui.dp(this, 40));
        return v;
    }

    private TextView title(String s) {
        TextView t = Ui.text(this, s, 21, Ui.TEXT, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 14, Ui.MUTED, Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    private TextView pill(String s, boolean strong) {
        TextView t = Ui.text(this, s, 15, strong ? 0xFF0E0A1C : Ui.TEXT, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        int h = Ui.dp(this, 15), w = Ui.dp(this, 26);
        t.setPadding(w, h, w, h);
        t.setBackground(strong ? Ui.outline(this, 0xFFE4DCFF, 0, 26) : Ui.outline(this, 0x14FFFFFF, 0x33FFFFFF, 26));
        Ui.pressable(t, 0.95f);
        return t;
    }

    private LinearLayout.LayoutParams gap(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Ui.dp(this, dp);
        return lp;
    }

    /** Fondo propio, para que se note que estás en el otro cel: noche violeta; al abrirse, se enciende. */
    static final class Bg extends View {
        private final Paint base = new Paint(), glowA = new Paint(Paint.ANTI_ALIAS_FLAG), glowB = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float open = 0f;
        private ValueAnimator anim;

        Bg(Context c) {
            super(c);
        }

        void setOpen(boolean on, boolean animate) {
            float to = on ? 1f : 0f;
            if (anim != null) anim.cancel();
            if (!animate) {
                open = to;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(open, to);
            anim.setDuration(700);
            anim.setInterpolator(new DecelerateInterpolator(1.6f));
            anim.addUpdateListener(a -> {
                open = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            base.setShader(new LinearGradient(0, 0, 0, h, 0xFF120B26, 0xFF05040B, Shader.TileMode.CLAMP));
            glowA.setShader(new RadialGradient(w * 0.15f, h * 0.12f, w * 0.95f, 0x998B6CFF, 0x008B6CFF, Shader.TileMode.CLAMP));
            glowB.setShader(new RadialGradient(w * 0.95f, h * 0.9f, w * 0.9f, 0x7700C2B8, 0x0000C2B8, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawPaint(base);
            glowA.setAlpha((int) (110 + 145 * open));
            glowB.setAlpha((int) (40 + 215 * open));
            c.drawPaint(glowA);
            c.drawPaint(glowB);
        }
    }
}
