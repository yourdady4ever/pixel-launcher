package com.jostin.prisma;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;

/** JostinOS 3 · Prisma — el inicio. */
public final class Home extends Activity {
    static final int D_REMOVE = 0, D_INFO = 1, D_UNINSTALL = 2;
    private static final int REQ_BIND = 11, REQ_CONFIG = 12;

    FrameLayout root, shell, dragLayer, dockBox;
    Prisma prisma;
    Workspace workspace;
    Page dock;
    Indicator indicator;
    Drawer drawer;
    Picker picker;
    LinearLayout dropBar;
    HeroView hero;
    final Drag drag = new Drag(this);
    LauncherApps la;
    AppWidgetManager awm;
    private WidgetView.Host host;
    private WallpaperManager wm;
    private final HashMap<Integer, WidgetView> widgets = new HashMap<>();
    int rows = 6, insetTop, insetBottom, battery = -1, appliedGen = -1;
    boolean charging;
    float cellW = 1, cellH = 1, drawerP;
    private float dragStartP;
    private Spring spring;
    private PopupWindow menu;
    private int appliedStyle, appliedCols, appliedBg = -1;
    private float appliedScale;
    private int pendingId = -1;
    private AppWidgetProviderInfo pendingInfo;
    private boolean needDefault;
    private long lastDrift;
    private View lpSource;
    private AppInfo lpApp;
    private Store.Item lpItem;
    private float lpX, lpY;
    private LauncherApps.Callback appsCb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final int PAD_X = 6, PAD_TOP = 4;

    private final BroadcastReceiver ticker = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                battery = l < 0 ? -1 : Math.round(l * 100f / Math.max(1, s));
                charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            } else if ("auto".equals(Store.palette) && !Prisma.autoId().equals(Prisma.curId)) {
                // Cambió la hora del día: la paleta se funde a la siguiente
                Prisma.refresh(Home.this);
                colorsChanged(true);
            }
            if (hero != null) hero.update();
        }
    };

    // ── Ciclo de vida ────────────────────────────────────────────────────────

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Store.load(this);
        Prisma.refresh(this);
        Icons.init();
        Cells.init();
        la = getSystemService(LauncherApps.class);
        awm = AppWidgetManager.getInstance(this);
        wm = WallpaperManager.getInstance(this);
        host = new WidgetView.Host(this);
        Window w = getWindow();
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams a = w.getAttributes();
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(a);
        }
        build();
        applySettings(true);
        Apps.listener = new Apps.Listener() {
            @Override
            public void onApps() {
                Home.this.onApps();
            }

            @Override
            public void onIcons() {
                drawer.refresh();
                refreshIcons();
            }
        };
        if (Apps.loaded) onApps();
        Apps.load(this, homeKeys());
        appsCb = new LauncherApps.Callback() {
            @Override
            public void onPackageRemoved(String p, UserHandle u) {
                Apps.changed(Home.this, p, homeKeys());
            }

            @Override
            public void onPackageAdded(String p, UserHandle u) {
                Apps.changed(Home.this, p, homeKeys());
            }

            @Override
            public void onPackageChanged(String p, UserHandle u) {
                Apps.changed(Home.this, p, homeKeys());
            }

            @Override
            public void onPackagesAvailable(String[] p, UserHandle u, boolean r) {
                Apps.load(Home.this, homeKeys());
            }

            @Override
            public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) {
                Apps.load(Home.this, homeKeys());
            }
        };
        la.registerCallback(appsCb, main);
        Dots.listener = this::refreshIcons;
        if (Build.VERSION.SDK_INT >= 33) Back.install(this);
        shot(getIntent());
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            host.startListening();
        } catch (Throwable ignored) {
        }
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(AlarmManagerCompat.NEXT_ALARM);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(ticker, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(ticker, f);
        if (hero != null) hero.update();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedGen != Store.gen) applySettings(false);
        if ("fondo".equals(Store.palette) || "android".equals(Store.palette) || "auto".equals(Store.palette)) {
            if (Prisma.refresh(this)) colorsChanged(true);
        }
        long now = SystemClock.uptimeMillis();
        if (Store.bg == 0 && now - lastDrift > 15000) {
            lastDrift = now;
            prisma.postDelayed(prisma::drift, 420);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            host.stopListening();
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(ticker);
        } catch (Throwable ignored) {
        }
        dismissMenu();
        if (drawerP > 0 && !drag.active) closeDrawerNow();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            la.unregisterCallback(appsCb);
        } catch (Throwable ignored) {
        }
        Apps.listener = null;
        Dots.listener = null;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        boolean alreadyHome = hasWindowFocus() && (i.getFlags() & Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0;
        if (shot(i)) return;
        if (alreadyHome) {
            if (menu != null) dismissMenu();
            else if (picker.shown()) picker.hide();
            else if (drawerP > 0) closeDrawer();
            else workspace.snapTo(0, true);
        } else {
            dismissMenu();
            if (drawerP > 0) closeDrawerNow();
        }
    }

    @Override
    public void onBackPressed() {
        back();
    }

    void back() {
        if (drag.active) return;
        if (menu != null) dismissMenu();
        else if (picker.shown()) picker.hide();
        else if (drawerP > 0) closeDrawer();
    }

    // ── Armado ──────────────────────────────────────────────────────────────

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void build() {
        root = new FrameLayout(this);
        prisma = new Prisma(this);
        root.addView(prisma, match());
        shell = new FrameLayout(this);
        shell.setClipChildren(false);
        root.addView(shell, match());
        int dockH = Icons.size + Ui.dp(28), indH = Ui.dp(22), dockGap = Ui.dp(10);
        workspace = new Workspace(this);
        FrameLayout.LayoutParams wl = match();
        wl.bottomMargin = dockH + dockGap + indH;
        shell.addView(workspace, wl);
        indicator = new Indicator(this);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, indH, Gravity.BOTTOM);
        il.bottomMargin = dockH + dockGap;
        shell.addView(indicator, il);
        dockBox = new FrameLayout(this);
        dockBox.setClipChildren(false);
        dock = new Page(this, Store.cols, 1, Ui.dp(4), 0);
        dockBox.addView(dock, match());
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dockH, Gravity.BOTTOM);
        dl.leftMargin = dl.rightMargin = Ui.dp(12);
        dl.bottomMargin = dockGap;
        shell.addView(dockBox, dl);
        drawer = new Drawer(this);
        root.addView(drawer, match());
        picker = new Picker(this);
        picker.setVisibility(View.GONE);
        root.addView(picker, match());
        dragLayer = new FrameLayout(this);
        root.addView(dragLayer, match());
        dropBar = new LinearLayout(this);
        dropBar.setGravity(Gravity.CENTER);
        dropBar.setVisibility(View.GONE);
        String[] names = {"Quitar", "Info", "Desinstalar"};
        for (String n : names) {
            TextView t = Ui.text(this, n, 14, 0xFFFFFFFF, Ui.MEDIUM);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(18), Ui.dp(11), Ui.dp(18), Ui.dp(11));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.leftMargin = tl.rightMargin = Ui.dp(5);
            dropBar.addView(t, tl);
        }
        dragLayer.addView(dropBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        spring = new Spring(root, new Spring.L() {
            @Override
            public void set(float v) {
                setDrawer(v);
            }

            @Override
            public void done(float v) {
                drawerSettled(v);
            }
        });
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            insetTop = ins.getSystemWindowInsetTop();
            insetBottom = ins.getSystemWindowInsetBottom();
            shell.setPadding(0, insetTop, 0, insetBottom);
            drawer.setInsets(insetTop, insetBottom);
            picker.setPadding(0, insetTop, 0, insetBottom);
            dropBar.setPadding(0, insetTop + Ui.dp(10), 0, Ui.dp(10));
            return ins.consumeSystemWindowInsets();
        });
        setContentView(root);
    }

    private void applySettings(boolean first) {
        boolean scaleChanged = !first && Store.iconScale != appliedScale;
        boolean styleChanged = !first && Store.iconStyle != appliedStyle;
        boolean colsChanged = !first && Store.cols != appliedCols;
        appliedGen = Store.gen;
        appliedStyle = Store.iconStyle;
        appliedScale = Store.iconScale;
        appliedCols = Store.cols;
        if (scaleChanged) {
            // Otro tamaño cambia toda la geometría: se rehace la pantalla y los íconos
            Icons.init();
            Apps.restyle(this);
            recreate();
            return;
        }
        if (styleChanged) Apps.restyle(this);
        Prisma.refresh(this);
        if (appliedBg != Store.bg) {
            appliedBg = Store.bg;
            Window w = getWindow();
            if (Store.bg == 1) {
                w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
                w.setBackgroundDrawable(new ColorDrawable(0));
                prisma.setVisibility(View.GONE);
            } else {
                w.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
                w.setBackgroundDrawable(null);
                prisma.setVisibility(View.VISIBLE);
            }
        }
        colorsChanged(!first);
        if (!first) {
            if (colsChanged) dock.grid(Store.cols, 1);
            bindItems();
            drawer.refresh();
            refreshIcons();
        }
    }

    private void colorsChanged(boolean animate) {
        prisma.setColors(Prisma.cur, animate);
        dockBox.setBackground(Ui.round(0x24FFFFFF, 0x2BFFFFFF, 30));
        drawer.colorsChanged();
        indicator.invalidate();
        if (hero != null) hero.colors();
    }

    void onWorkspaceSized(int w, int h) {
        if (w == 0 || h == 0) return;
        rows = Math.max(4, Math.min(7, Math.round(h / (float) Ui.dp(116))));
        bindItems();
        if (needDefault && Apps.loaded) defaults();
    }

    private void onApps() {
        if (Store.fresh) {
            if (workspace.getHeight() > 0) defaults();
            else needDefault = true;
        } else {
            bindItems();
        }
        drawer.refresh();
    }

    void refreshIcons() {
        for (int i = 0; i < workspace.count(); i++) {
            Page p = workspace.page(i);
            for (int k = 0; k < p.getChildCount(); k++) p.getChildAt(k).invalidate();
        }
        for (int k = 0; k < dock.getChildCount(); k++) dock.getChildAt(k).invalidate();
        drawer.apps.invalidate();
    }

    private HashSet<String> homeKeys() {
        HashSet<String> s = new HashSet<>();
        for (Store.Item it : Store.items) if (it.type == Store.APP) s.add(it.key());
        return s;
    }

    // ── Acomodo del inicio ──────────────────────────────────────────────────

    void bindItems() {
        if (workspace.getWidth() == 0) return;
        int pagesN = 1;
        for (Store.Item it : Store.items) if (it.container == Store.PAGE) pagesN = Math.max(pagesN, it.page + 1);
        workspace.setPages(pagesN, Store.cols, rows, Ui.dp(PAD_X), Ui.dp(PAD_TOP));
        dock.removeAllViews();
        dock.grid(Store.cols, 1);
        Page p0 = workspace.page(0);
        cellW = (workspace.getWidth() - 2f * Ui.dp(PAD_X)) / Store.cols;
        cellH = (workspace.getHeight() - (float) Ui.dp(PAD_TOP)) / rows;
        ArrayList<Store.Item> dead = new ArrayList<>(), misplaced = new ArrayList<>();
        long me = getSystemService(android.os.UserManager.class).getSerialNumberForUser(Process.myUserHandle());
        for (Store.Item it : Store.items) {
            View v;
            if (it.type == Store.APP) {
                AppInfo a = Apps.byKey.get(it.key());
                if (a == null) {
                    if (Apps.loaded && it.user == me && !installed(it.comp)) dead.add(it);
                    continue;
                }
                v = new IconView(this, a, it, it.container == Store.DOCK);
            } else if (it.type == Store.WIDGET) {
                v = widgetView(it);
                if (v == null) {
                    dead.add(it);
                    continue;
                }
            } else {
                if (hero == null) hero = new HeroView(this);
                hero.item = it;
                v = hero;
            }
            detach(v);
            Page p = it.container == Store.DOCK ? dock : workspace.page(it.page);
            if (it.container == Store.DOCK && it.type != Store.APP) {
                it.container = Store.PAGE;
                p = workspace.page(it.page);
            }
            if (it.sx > p.cols) it.sx = p.cols;
            if (it.sy > p.rows) it.sy = p.rows;
            if (it.x + it.sx > p.cols || it.y + it.sy > p.rows || !p.free(it.x, it.y, it.sx, it.sy, null)) {
                misplaced.add(it);
                v.setTag(it);
                continue;
            }
            p.addView(v, new Page.LP(it.x, it.y, it.sx, it.sy));
        }
        // Lo que ya no cabe (por ejemplo, al pasar de 5 a 4 columnas) se acomoda en el primer hueco
        for (Store.Item it : misplaced) {
            View v = it.type == Store.CLOCK ? hero : it.type == Store.WIDGET ? widgets.get(it.widget) : new IconView(this, Apps.byKey.get(it.key()), it, false);
            if (it.container == Store.DOCK) {
                int[] f = dock.nearestFree(1, 1, it.x, 0, null);
                if (f != null) {
                    it.x = f[0];
                    it.y = 0;
                    detach(v);
                    dock.addView(v, new Page.LP(it.x, 0, 1, 1));
                    continue;
                }
                it.container = Store.PAGE;
                v = new IconView(this, Apps.byKey.get(it.key()), it, false);
            }
            placeAnywhere(it);
            detach(v);
            workspace.page(it.page).addView(v, new Page.LP(it.x, it.y, it.sx, it.sy));
        }
        if (!dead.isEmpty() || !misplaced.isEmpty()) {
            Store.items.removeAll(dead);
            Store.saveItems();
        }
        indicator.setCount(workspace.count());
        indicator.setPos(workspace.getScrollX() / (float) Math.max(1, workspace.getWidth()));
        if (p0 == null) return;
    }

    private boolean installed(String comp) {
        ComponentName cn = ComponentName.unflattenFromString(comp == null ? "" : comp);
        if (cn == null) return false;
        try {
            getPackageManager().getApplicationInfo(cn.getPackageName(), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static void detach(View v) {
        if (v != null && v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }

    private WidgetView widgetView(Store.Item it) {
        WidgetView v = widgets.get(it.widget);
        if (v == null) {
            AppWidgetProviderInfo info = awm.getAppWidgetInfo(it.widget);
            if (info == null) return null;
            v = (WidgetView) host.createView(this, it.widget, info);
            widgets.put(it.widget, v);
        }
        v.item = it;
        return v;
    }

    /** Pone algo nuevo en el primer hueco, empezando por la página que ves; si no hay, en una página nueva. */
    private void placeAnywhere(Store.Item it) {
        it.container = Store.PAGE;
        int n = workspace.count();
        for (int k = 0; k < n; k++) {
            int pi = (workspace.current + k) % n;
            int[] f = workspace.page(pi).nearestFree(it.sx, it.sy, 0, 0, null);
            if (f != null) {
                it.page = pi;
                it.x = f[0];
                it.y = f[1];
                return;
            }
        }
        addEmptyPage();
        it.page = n;
        it.x = 0;
        it.y = 0;
    }

    void addEmptyPage() {
        workspace.addPage(Store.cols, rows, Ui.dp(PAD_X), Ui.dp(PAD_TOP));
    }

    /** Quita páginas vacías y recorre las demás; true si cambió algo. */
    boolean normalizePages() {
        TreeSet<Integer> used = new TreeSet<>();
        for (Store.Item it : Store.items) if (it.container == Store.PAGE) used.add(it.page);
        HashMap<Integer, Integer> map = new HashMap<>();
        int k = 0;
        for (int p : used) map.put(p, k++);
        boolean ch = false;
        for (Store.Item it : Store.items)
            if (it.container == Store.PAGE) {
                int np = map.get(it.page);
                if (np != it.page) {
                    it.page = np;
                    ch = true;
                }
            }
        if (workspace.count() != Math.max(1, used.size())) ch = true;
        return ch;
    }

    View viewFor(Store.Item it) {
        Page p = it.container == Store.DOCK ? dock : workspace.page(it.page);
        for (int i = 0; i < p.getChildCount(); i++) {
            View v = p.getChildAt(i);
            Page.LP lp = (Page.LP) v.getLayoutParams();
            if (lp.x == it.x && lp.y == it.y) return v;
        }
        return null;
    }

    /** Primera vez: reloj arriba, tus apps de siempre abajo y en el dock. */
    private void defaults() {
        needDefault = false;
        Store.items.clear();
        Store.Item clock = new Store.Item();
        clock.type = Store.CLOCK;
        clock.sx = Store.cols;
        clock.sy = 2;
        Store.items.add(clock);
        HashSet<String> used = new HashSet<>();
        String[] dockPk = {pkgFor(new Intent(Intent.ACTION_DIAL)), Telephony.Sms.getDefaultSmsPackage(this),
                pkgFor(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))), pkgFor(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
                "com.google.android.apps.photos"};
        int x = 0;
        for (String pk : dockPk) {
            if (x >= Store.cols) break;
            AppInfo a = appFor(pk);
            if (a == null || !used.add(a.key)) continue;
            Store.items.add(item(a, Store.DOCK, 0, x++, 0));
        }
        String[] homePk = {"com.android.vending", "com.google.android.gm", "com.google.android.youtube", "com.google.android.apps.maps",
                "com.whatsapp", "com.spotify.music", "com.instagram.android", "com.google.android.calendar", "com.android.settings",
                "com.google.android.apps.messaging", "com.google.android.deskclock", "com.google.android.contacts"};
        ArrayList<AppInfo> picks = new ArrayList<>();
        for (String pk : homePk) {
            AppInfo a = appFor(pk);
            if (a != null && used.add(a.key)) picks.add(a);
            if (picks.size() >= Store.cols * 2) break;
        }
        for (int i = 0; i < picks.size(); i++) Store.items.add(item(picks.get(i), Store.PAGE, 0, i % Store.cols, rows - 1 - i / Store.cols));
        Store.saveItems();
        bindItems();
    }

    private Store.Item item(AppInfo a, int container, int page, int x, int y) {
        Store.Item it = new Store.Item();
        it.type = Store.APP;
        it.comp = a.comp.flattenToShortString();
        it.user = a.serial;
        it.container = container;
        it.page = page;
        it.x = x;
        it.y = y;
        return it;
    }

    private String pkgFor(Intent i) {
        try {
            ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (r == null || r.activityInfo == null) return null;
            String p = r.activityInfo.packageName;
            return "android".equals(p) ? null : p;
        } catch (Throwable t) {
            return null;
        }
    }

    private AppInfo appFor(String pkg) {
        if (pkg == null) return null;
        for (AppInfo a : Apps.all) if (a.pkg.equals(pkg) && a.user.equals(Process.myUserHandle())) return a;
        return null;
    }

    // ── Desplazamiento y cajón ──────────────────────────────────────────────

    void onWorkspaceScroll(float pos) {
        indicator.setPos(pos);
        int n = workspace.count();
        float f = n > 1 ? Ui.clamp(pos / (n - 1), 0, 1) : 0;
        if (Store.bg == 0) prisma.setPages(f);
        else if (root.getWindowToken() != null) {
            try {
                wm.setWallpaperOffsetSteps(n > 1 ? 1f / (n - 1) : 1f, 1f);
                wm.setWallpaperOffsets(root.getWindowToken(), f, 0.5f);
            } catch (Throwable ignored) {
            }
        }
    }

    void drawerBegin() {
        dismissMenu();
        spring.cancel();
        dragStartP = drawerP;
        if (drawer.getVisibility() != View.VISIBLE) drawer.setVisibility(View.VISIBLE);
        layers(true);
    }

    void drawerDrag(float dy) {
        setDrawer(Ui.clamp(dragStartP - dy / (root.getHeight() * 0.85f), 0, 1));
    }

    void drawerRelease(float vy) {
        float v = -vy / (root.getHeight() * 0.85f);
        boolean open = Math.abs(v) > 0.8f ? v > 0 : drawerP > 0.4f;
        spring.to(drawerP, open ? 1f : 0f, v);
    }

    void openDrawer() {
        drawerBegin();
        spring.to(drawerP, 1f, 0f);
    }

    void closeDrawer() {
        if (drawerP <= 0f && !spring.running()) return;
        drawer.hideIme();
        drawerBegin();
        spring.to(drawerP, 0f, 0f);
    }

    void closeDrawerNow() {
        spring.cancel();
        setDrawer(0f);
        drawerSettled(0f);
    }

    private void setDrawer(float p) {
        drawerP = p;
        float q = Ui.clamp(p, 0, 1), h = root.getHeight();
        drawer.setTranslationY((1f - q) * h);
        drawer.setAlpha(Math.min(1f, q * 3f));
        shell.setAlpha(Math.max(0f, 1f - q * 1.6f));
        float s = 1f - 0.06f * q;
        shell.setScaleX(s);
        shell.setScaleY(s);
        shell.setTranslationY(-Ui.dp(26) * q);
        prisma.setDrawer(q);
        if (q > 0 && drawer.getVisibility() != View.VISIBLE) drawer.setVisibility(View.VISIBLE);
    }

    private void drawerSettled(float v) {
        layers(false);
        if (v >= 1f) {
            drawer.opened();
        } else if (v <= 0f) {
            drawer.setVisibility(View.INVISIBLE);
            drawer.reset();
            drawer.setScaleX(1f);
            drawer.setScaleY(1f);
            drawer.setTranslationX(0f);
        }
    }

    /** Durante el gesto atrás en el cajón, el inicio se asoma un poco. */
    void peek(float p) {
        shell.setAlpha(0.45f * p);
    }

    private void layers(boolean on) {
        int t = on ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (shell.getLayerType() != t) shell.setLayerType(t, null);
        if (drawer.getLayerType() != t) drawer.setLayerType(t, null);
    }

    void expandShade() {
        try {
            Object s = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(s);
        } catch (Throwable ignored) {
        }
    }

    void doubleTap() {
        if (!Store.lock) return;
        if (!Lock.lock()) toast("Activa «Bloqueo de JostinOS 3» en Accesibilidad");
    }

    // ── Abrir apps ──────────────────────────────────────────────────────────

    void launch(AppInfo a, Rect r) {
        if (a == null) return;
        Bundle opts = null;
        try {
            opts = ActivityOptions.makeScaleUpAnimation(root, r.left, r.top, r.width(), r.height()).toBundle();
        } catch (Throwable ignored) {
        }
        try {
            la.startMainActivity(a.comp, a.user, r, opts);
        } catch (Throwable t) {
            toast("No se pudo abrir " + a.label);
        }
    }

    boolean startSafe(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    void appInfo(AppInfo a) {
        try {
            la.startAppDetailsActivity(a.comp, a.user, null, null);
        } catch (Throwable ignored) {
        }
    }

    void uninstall(AppInfo a) {
        Intent i = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.pkg, null)).putExtra(Intent.EXTRA_USER, a.user)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!startSafe(i)) toast("No se pudo desinstalar");
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ── Mantener presionado: menú y arrastre ────────────────────────────────

    void longPress(View src, AppInfo a, Store.Item it, float rx, float ry, Rect anchor) {
        lpSource = src;
        lpApp = a;
        lpItem = it;
        lpX = rx;
        lpY = ry;
        ArrayList<Menu.Entry> e = new ArrayList<>();
        if (a != null) {
            for (ShortcutInfo s : shortcuts(a)) {
                Drawable d = null;
                try {
                    d = la.getShortcutIconDrawable(s, Ui.dm.densityDpi);
                } catch (Throwable ignored) {
                }
                CharSequence l = s.getShortLabel() != null ? s.getShortLabel() : s.getLongLabel();
                e.add(new Menu.Entry(l == null ? "" : l, d, () -> {
                    try {
                        la.startShortcut(s, anchor, null);
                    } catch (Throwable t) {
                        toast("No se pudo abrir");
                    }
                }));
            }
            e.add(new Menu.Entry("Información de la app", null, () -> appInfo(a)));
            if (it != null) e.add(new Menu.Entry("Quitar del inicio", null, () -> removeItem(it, true)));
            else e.add(new Menu.Entry("Ocultar del cajón", null, () -> hideApp(a)));
            if (!a.system) e.add(new Menu.Entry("Desinstalar", null, () -> uninstall(a)).danger());
        } else if (it != null) {
            e.add(new Menu.Entry(it.type == Store.CLOCK ? "Quitar el reloj" : "Quitar widget", null, () -> removeItem(it, true)).danger());
        }
        dismissMenu();
        if (!e.isEmpty()) {
            menu = Menu.show(this, e, anchor);
            menu.setOnDismissListener(() -> menu = null);
        }
    }

    void longMove(MotionEvent ev) {
        float rx = ev.getRawX(), ry = ev.getRawY();
        if (!drag.active) {
            if (lpSource != null && Math.hypot(rx - lpX, ry - lpY) > Ui.dp(14)) {
                dismissMenu();
                drag.start(lpSource, lpApp, lpItem, rx, ry);
            }
        } else {
            drag.move(rx, ry);
        }
    }

    void longUp(MotionEvent ev, boolean cancel) {
        if (drag.active) drag.drop(ev.getRawX(), ev.getRawY(), cancel);
        lpSource = null;
    }

    void workspaceLongPress(float rx, float ry) {
        ArrayList<Menu.Entry> e = new ArrayList<>();
        e.add(new Menu.Entry("Agregar widget", null, () -> picker.show()));
        e.add(new Menu.Entry("Colores y fondo", null, () -> openSettings()));
        e.add(new Menu.Entry("Ajustes de JostinOS 3", null, () -> openSettings()));
        dismissMenu();
        int x = Math.round(rx), y = Math.round(ry);
        menu = Menu.show(this, e, new Rect(x - 1, y - 1, x + 1, y + 1));
        menu.setOnDismissListener(() -> menu = null);
    }

    void openSettings() {
        startSafe(new Intent(this, Ajustes.class));
    }

    private void dismissMenu() {
        if (menu != null) {
            PopupWindow m = menu;
            menu = null;
            try {
                m.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    boolean menuShown() {
        return menu != null;
    }

    private List<ShortcutInfo> shortcuts(AppInfo a) {
        try {
            if (!la.hasShortcutHostPermission()) return Collections.emptyList();
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(a.pkg);
            q.setActivity(a.comp);
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
            List<ShortcutInfo> l = la.getShortcuts(q, a.user);
            if (l == null) return Collections.emptyList();
            ArrayList<ShortcutInfo> out = new ArrayList<>(l);
            Collections.sort(out, (x, y) -> x.isDeclaredInManifest() != y.isDeclaredInManifest() ? (x.isDeclaredInManifest() ? -1 : 1) : Integer.compare(x.getRank(), y.getRank()));
            return out.size() > 4 ? out.subList(0, 4) : out;
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    void removeItem(Store.Item it, boolean save) {
        Store.items.remove(it);
        if (it.type == Store.WIDGET) {
            WidgetView v = widgets.remove(it.widget);
            detach(v);
            try {
                host.deleteAppWidgetId(it.widget);
            } catch (Throwable ignored) {
            }
        }
        if (it.type == Store.CLOCK) detach(hero);
        if (save) {
            normalizePages();
            Store.saveItems();
            bindItems();
        }
    }

    private void hideApp(AppInfo a) {
        Store.hidden.add(a.key);
        Store.saveSettings();
        appliedGen = Store.gen;
        drawer.refresh();
        toast("Oculta. La regresas desde Ajustes");
    }

    // ── Barra de arriba al arrastrar ────────────────────────────────────────

    void showDropBar(boolean removable, AppInfo a) {
        dropBar.getChildAt(D_REMOVE).setVisibility(removable ? View.VISIBLE : View.GONE);
        dropBar.getChildAt(D_INFO).setVisibility(a != null ? View.VISIBLE : View.GONE);
        dropBar.getChildAt(D_UNINSTALL).setVisibility(a != null && !a.system ? View.VISIBLE : View.GONE);
        dropHighlight(-1);
        dropBar.setVisibility(View.VISIBLE);
        dropBar.setAlpha(0f);
        dropBar.setTranslationY(-Ui.dp(20));
        dropBar.animate().alpha(1f).translationY(0).setDuration(180).start();
    }

    void hideDropBar() {
        dropBar.animate().alpha(0f).translationY(-Ui.dp(20)).setDuration(150).withEndAction(() -> dropBar.setVisibility(View.GONE)).start();
    }

    int dropHit(float rx, float ry) {
        int[] l = new int[2];
        for (int i = 0; i < dropBar.getChildCount(); i++) {
            View v = dropBar.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.getLocationOnScreen(l);
            int pad = Ui.dp(14);
            if (rx >= l[0] - pad && rx <= l[0] + v.getWidth() + pad && ry >= l[1] - pad * 3 && ry <= l[1] + v.getHeight() + pad) return i;
        }
        return -1;
    }

    private int lastHi = -2;

    void dropHighlight(int d) {
        if (d == lastHi) return;
        if (d >= 0) Ui.tick(dropBar);
        lastHi = d;
        for (int i = 0; i < dropBar.getChildCount(); i++) {
            int fill = i == d ? (i == D_UNINSTALL ? 0xFFFF4D6A : Prisma.accent()) : 0x33000000;
            dropBar.getChildAt(i).setBackground(Ui.round(fill, 0x40FFFFFF, 22));
            ((TextView) dropBar.getChildAt(i)).setTextColor(i == d && i != D_UNINSTALL ? 0xFF101018 : 0xFFFFFFFF);
        }
    }

    // ── Widgets ─────────────────────────────────────────────────────────────

    int[] span(AppWidgetProviderInfo i) {
        int sx, sy;
        if (Build.VERSION.SDK_INT >= 31 && i.targetCellWidth > 0 && i.targetCellHeight > 0) {
            sx = i.targetCellWidth;
            sy = i.targetCellHeight;
        } else {
            sx = (int) Math.ceil(i.minWidth / Math.max(1f, cellW));
            sy = (int) Math.ceil(i.minHeight / Math.max(1f, cellH));
        }
        return new int[]{Math.max(1, Math.min(Store.cols, sx)), Math.max(1, Math.min(rows, sy))};
    }

    void addWidget(AppWidgetProviderInfo info) {
        int id = host.allocateAppWidgetId();
        pendingId = id;
        pendingInfo = info;
        boolean ok;
        try {
            ok = awm.bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null);
        } catch (Throwable t) {
            ok = false;
        }
        if (!ok) {
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
            try {
                startActivityForResult(i, REQ_BIND);
            } catch (Throwable t) {
                cancelPending();
            }
            return;
        }
        configure();
    }

    private void configure() {
        if (pendingInfo.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, pendingId, 0, REQ_CONFIG, null);
                return;
            } catch (Throwable ignored) {
            }
        }
        placeWidget();
    }

    private void placeWidget() {
        int[] s = span(pendingInfo);
        Store.Item it = new Store.Item();
        it.type = Store.WIDGET;
        it.widget = pendingId;
        it.sx = s[0];
        it.sy = s[1];
        placeAnywhere(it);
        Store.items.add(it);
        Store.saveItems();
        pendingId = -1;
        pendingInfo = null;
        if (picker.shown()) picker.hide();
        bindItems();
        workspace.snapTo(it.page, true);
    }

    private void cancelPending() {
        if (pendingId != -1) {
            try {
                host.deleteAppWidgetId(pendingId);
            } catch (Throwable ignored) {
            }
        }
        pendingId = -1;
        pendingInfo = null;
    }

    void addClock() {
        for (Store.Item it : Store.items)
            if (it.type == Store.CLOCK) {
                toast("El reloj ya está en tu inicio");
                return;
            }
        Store.Item it = new Store.Item();
        it.type = Store.CLOCK;
        it.sx = Store.cols;
        it.sy = 2;
        placeAnywhere(it);
        Store.items.add(it);
        Store.saveItems();
        picker.hide();
        bindItems();
        workspace.snapTo(it.page, true);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BIND) {
            if (res == RESULT_OK && pendingId != -1) configure();
            else cancelPending();
        } else if (req == REQ_CONFIG) {
            if (res == RESULT_OK && pendingId != -1) placeWidget();
            else cancelPending();
        }
    }

    // ── Capturas automáticas (las usa la compilación para revisar el diseño) ──

    private boolean shot(Intent i) {
        if (i == null || i.getExtras() == null) return false;
        String s = i.getStringExtra("shot");
        boolean changed = false;
        if (i.hasExtra("palette")) {
            Store.palette = i.getStringExtra("palette");
            changed = true;
        }
        if (i.hasExtra("icons")) {
            Store.iconStyle = i.getIntExtra("icons", 0);
            changed = true;
        }
        if (i.hasExtra("sort")) {
            Store.sort = i.getIntExtra("sort", 0);
            changed = true;
        }
        if (changed) {
            Store.saveSettings();
            applySettings(false);
        }
        if (s == null) return changed;
        dismissMenu();
        if (picker.shown()) picker.setVisibility(View.GONE);
        if (s.equals("home")) {
            closeDrawerNow();
            workspace.snapTo(0, false);
        } else if (s.equals("drawer") || s.startsWith("search:")) {
            drawer.refresh();
            drawer.setVisibility(View.VISIBLE);
            root.post(() -> {
                setDrawer(1f);
                drawerSettled(1f);
                if (s.startsWith("search:")) drawer.search.setText(s.substring(7));
            });
        } else if (s.equals("picker")) {
            closeDrawerNow();
            root.post(() -> picker.show());
        } else if (s.equals("menu")) {
            closeDrawerNow();
            root.postDelayed(() -> {
                for (int k = 0; k < dock.getChildCount(); k++)
                    if (dock.getChildAt(k) instanceof IconView) {
                        IconView v = (IconView) dock.getChildAt(k);
                        Rect r = v.iconRect();
                        longPress(v, v.app, v.item, r.centerX(), r.centerY(), r);
                        return;
                    }
            }, 600);
        }
        return true;
    }

    /** Aviso de "cambió la próxima alarma" (para el reloj). */
    private static final class AlarmManagerCompat {
        static final String NEXT_ALARM = "android.app.action.NEXT_ALARM_CLOCK_CHANGED";
    }
}
