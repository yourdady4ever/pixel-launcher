package com.jostin.prisma;

import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Catálogo de widgets: el reloj Prisma propio y los de tus apps, con su vista previa. */
final class Picker extends FrameLayout {
    private final Home home;
    private final LinearLayout list;
    private final ScrollView scroll;
    private volatile int loadGen;

    Picker(Home h) {
        super(h);
        home = h;
        setClickable(true);
        scroll = new ScrollView(h);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        list = new LinearLayout(h);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(18), Ui.dp(12), Ui.dp(18), Ui.dp(24));
        scroll.addView(list);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    boolean shown() {
        return getVisibility() == VISIBLE;
    }

    void show() {
        setBackgroundColor(Ui.alpha(Prisma.cur[0], 0.97f));
        list.removeAllViews();
        TextView title = Ui.text(getContext(), "Widgets", 34, 0xFFFFFFFF, Ui.LIGHT);
        list.addView(title);
        TextView sub = Ui.text(getContext(), "Toca uno para ponerlo en tu inicio", 15, 0xB3FFFFFF, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(4), 0, Ui.dp(14));
        list.addView(sub);

        header("JostinOS 3");
        LinearLayout clock = card("Reloj Prisma", Store.cols + " × 2", null);
        clock.setOnClickListener(v -> home.addClock());
        list.addView(clock);

        PackageManager pm = getContext().getPackageManager();
        LinkedHashMap<String, List<AppWidgetProviderInfo>> groups = new LinkedHashMap<>();
        Map<String, String> names = new java.util.HashMap<>();
        try {
            for (UserHandle u : home.la.getProfiles())
                for (AppWidgetProviderInfo i : home.awm.getInstalledProvidersForProfile(u)) {
                    String pkg = i.provider.getPackageName();
                    List<AppWidgetProviderInfo> g = groups.get(pkg);
                    if (g == null) {
                        g = new ArrayList<>();
                        groups.put(pkg, g);
                        String n;
                        try {
                            n = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
                        } catch (Exception e) {
                            n = pkg;
                        }
                        names.put(pkg, n);
                    }
                    g.add(i);
                }
        } catch (Throwable ignored) {
        }
        ArrayList<String> keys = new ArrayList<>(groups.keySet());
        Collator col = Collator.getInstance(Ui.ES);
        Collections.sort(keys, (a, b) -> col.compare(names.get(a), names.get(b)));
        final ArrayList<Object[]> previews = new ArrayList<>();
        for (String k : keys) {
            header(names.get(k));
            for (AppWidgetProviderInfo i : groups.get(k)) {
                int[] s = home.span(i);
                ImageView[] holder = new ImageView[1];
                LinearLayout c = card(i.loadLabel(pm), s[0] + " × " + s[1], holder);
                c.setOnClickListener(v -> home.addWidget(i));
                list.addView(c);
                previews.add(new Object[]{holder[0], i});
            }
        }
        // Vistas previas en otro hilo, una por una
        final int g = ++loadGen;
        final Context ctx = getContext();
        final int maxW = getResources().getDisplayMetrics().widthPixels - Ui.dp(76), maxH = Ui.dp(130);
        new Thread(() -> {
            for (Object[] o : previews) {
                if (g != loadGen) return;
                ImageView iv = (ImageView) o[0];
                AppWidgetProviderInfo i = (AppWidgetProviderInfo) o[1];
                Bitmap b = null;
                try {
                    Drawable d = i.loadPreviewImage(ctx, 0);
                    if (d == null) d = i.loadIcon(ctx, 0);
                    if (d != null) b = toBitmap(d, maxW, maxH);
                } catch (Throwable ignored) {
                }
                final Bitmap fb = b;
                if (fb != null) iv.post(() -> {
                    if (g == loadGen) iv.setImageBitmap(fb);
                });
            }
        }, "PrismaWidgets").start();

        setVisibility(VISIBLE);
        scroll.scrollTo(0, 0);
        setTranslationY(getResources().getDisplayMetrics().heightPixels * 0.35f);
        setAlpha(0f);
        animate().translationY(0).alpha(1f).setDuration(260).setInterpolator(new DecelerateInterpolator(2.2f)).withEndAction(null).start();
    }

    void hide() {
        loadGen++;
        animate().translationY(getHeight() * 0.3f).alpha(0f).setDuration(200).withEndAction(() -> {
            setVisibility(GONE);
            list.removeAllViews();
        }).start();
    }

    private static Bitmap toBitmap(Drawable d, int maxW, int maxH) {
        int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
        if (w <= 0 || h <= 0) {
            w = maxH;
            h = maxH;
        }
        float s = Math.min(1f, Math.min(maxW / (float) w, maxH / (float) h));
        int bw = Math.max(1, Math.round(w * s)), bh = Math.max(1, Math.round(h * s));
        Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, bw, bh);
        d.draw(new Canvas(b));
        return b;
    }

    private void header(String s) {
        TextView t = Ui.text(getContext(), s, 13, Prisma.accent(), Ui.MEDIUM);
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setPadding(Ui.dp(6), Ui.dp(18), 0, Ui.dp(8));
        list.addView(t);
    }

    private LinearLayout card(CharSequence label, String size, ImageView[] holder) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(14));
        box.setBackground(Ui.ripple(Ui.round(0x17FFFFFF, 0x1FFFFFFF, 24), 24));
        if (holder != null) {
            ImageView iv = new ImageView(c);
            iv.setAdjustViewBounds(true);
            iv.setMinimumHeight(Ui.dp(64));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            il.bottomMargin = Ui.dp(12);
            box.addView(iv, il);
            holder[0] = iv;
        } else {
            View demo = new ClockDemo(c);
            box.addView(demo, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(96)));
        }
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(c, label, 15, 0xFFFFFFFF, Ui.REGULAR);
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView sz = Ui.text(c, size, 13, 0x99FFFFFF, Ui.MEDIUM);
        row.addView(sz);
        box.addView(row);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bl.bottomMargin = Ui.dp(10);
        box.setLayoutParams(bl);
        return box;
    }

    /** Muestra del reloj con los colores de tu paleta. */
    private static final class ClockDemo extends View {
        private final android.text.TextPaint p = new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        ClockDemo(Context c) {
            super(c);
            p.setTypeface(Ui.THIN);
            p.setTextSize(Ui.sp(64));
        }

        @Override
        protected void onDraw(Canvas c) {
            int[] pal = Prisma.cur;
            float w = p.measureText("12:30");
            p.setShader(new android.graphics.LinearGradient(0, 0, w, 0, new int[]{Ui.mix(pal[1], 0xFFFFFFFF, 0.45f), 0xFFFFFFFF, Ui.mix(pal[4], 0xFFFFFFFF, 0.45f)},
                    null, android.graphics.Shader.TileMode.CLAMP));
            c.drawText("12:30", 0, getHeight() * 0.78f, p);
        }
    }
}
