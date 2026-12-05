package com.jostin.prisma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * El cajón: vidrio oscuro con tu paleta detrás, buscador arriba y las apps acomodadas por color (arcoíris) o de la A a la Z.
 * El buscador entiende colores: escribe «azul» o «rojo» y salen las apps de ese color.
 */
final class Drawer extends FrameLayout {
    final AppsView apps;
    final EditText search;
    private final TextView sort;
    private final LinearLayout bar;
    private final Home home;
    private final Paint bg = new Paint(Paint.DITHER_FLAG);

    Drawer(Home h) {
        super(h);
        home = h;
        setWillNotDraw(false);
        setVisibility(INVISIBLE);
        setClickable(true);
        bar = new LinearLayout(h);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(h);
        search.setHint("Buscar apps, colores o la web");
        search.setHintTextColor(0x99FFFFFF);
        search.setTextColor(0xFFFFFFFF);
        search.setTextSize(16);
        search.setTypeface(Ui.REGULAR);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setPadding(Ui.dp(20), 0, Ui.dp(16), 0);
        search.setBackground(Ui.round(0x1FFFFFFF, 0x30FFFFFF, 26));
        if (Build.VERSION.SDK_INT >= 29) search.setTextCursorDrawable(Ui.round(0xFFFFFFFF, 0, 1));
        sort = Ui.text(h, "", 14, 0xFFFFFFFF, Ui.MEDIUM);
        sort.setGravity(Gravity.CENTER);
        sort.setPadding(Ui.dp(18), 0, Ui.dp(18), 0);
        sort.setShadowLayer(Ui.dp(3), 0, Ui.dp(1), 0x66000000);
        sort.setOnClickListener(v -> {
            Store.sort = Store.sort == 0 ? 1 : 0;
            Store.saveSettings();
            home.appliedGen = Store.gen;
            Ui.tick(v);
            sortChip();
            refresh();
        });
        bar.addView(search, new LinearLayout.LayoutParams(0, Ui.dp(52), 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(52));
        sl.leftMargin = Ui.dp(10);
        bar.addView(sort, sl);
        LayoutParams bl = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP);
        bl.leftMargin = bl.rightMargin = Ui.dp(16);
        addView(bar, bl);
        apps = new AppsView(h);
        addView(apps, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                apps.setQuery(s.toString());
            }
        });
        search.setOnEditorActionListener((v, id, ev) -> {
            apps.launchFirst();
            return true;
        });
        sortChip();
    }

    void setInsets(int top, int bottom) {
        LayoutParams bl = (LayoutParams) bar.getLayoutParams();
        bl.topMargin = top + Ui.dp(14);
        LayoutParams al = (LayoutParams) apps.getLayoutParams();
        al.topMargin = top + Ui.dp(14) + Ui.dp(52) + Ui.dp(6);
        apps.setBottomPad(bottom + Ui.dp(12));
        requestLayout();
    }

    private void sortChip() {
        if (Store.sort == 0) {
            sort.setText("Color");
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFFFF4D6D, 0xFFFFB13D, 0xFF3DDC84, 0xFF3DA5FF, 0xFFA45CFF});
            g.setCornerRadius(Ui.dp(26));
            g.setAlpha(225);
            sort.setBackground(g);
        } else {
            sort.setText("A – Z");
            sort.setBackground(Ui.round(0x1FFFFFFF, 0x30FFFFFF, 26));
        }
    }

    void colorsChanged() {
        if (getHeight() > 0) onSizeChanged(getWidth(), getHeight(), 0, 0);
        apps.colorsChanged();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        int base = Prisma.cur[0];
        bg.setShader(new LinearGradient(0, 0, 0, h, new int[]{Ui.alpha(base, 0.72f), Ui.alpha(base, 0.86f), Ui.alpha(base, 0.95f)},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawRect(0, 0, getWidth(), getHeight(), bg);
    }

    void refresh() {
        ArrayList<AppInfo> l = new ArrayList<>();
        for (AppInfo a : Apps.all) if (!Store.hidden.contains(a.key)) l.add(a);
        if (Store.sort == 0) Collections.sort(l, (x, y) -> Float.compare(x.rainbow(), y.rainbow()));
        apps.setApps(l);
    }

    void opened() {
        if (Store.keyboard) {
            search.requestFocus();
            InputMethodManager im = getContext().getSystemService(InputMethodManager.class);
            if (im != null) im.showSoftInput(search, 0);
        }
    }

    void reset() {
        hideIme();
        if (search.length() > 0) search.setText("");
        search.clearFocus();
        apps.top();
    }

    void hideIme() {
        InputMethodManager im = getContext().getSystemService(InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    // ── Búsqueda ─────────────────────────────────────────────────────────────

    private static final String[] COLOR_WORDS = {"rojo", "naranja", "amarillo", "verde", "cian", "turquesa", "azul", "morado", "violeta", "lila", "rosa", "gris", "blanco", "negro"};
    private static final float[][] COLOR_RANGES = {{345, 15}, {15, 42}, {42, 68}, {68, 160}, {160, 200}, {160, 200}, {195, 255}, {255, 292}, {255, 292}, {255, 292}, {292, 345}, {-1, 0}, {-2, 0}, {-3, 0}};

    private static float[] colorWord(String n) {
        if (n.length() < 3) return null;
        for (int i = 0; i < COLOR_WORDS.length; i++) if (COLOR_WORDS[i].startsWith(n) || n.startsWith(COLOR_WORDS[i])) return COLOR_RANGES[i];
        return null;
    }

    private static boolean inColor(AppInfo a, float[] r) {
        if (r[0] < 0) {
            if (!a.gray()) return false;
            return r[0] == -1 || (r[0] == -2 ? a.val > 0.75f : a.val < 0.35f);
        }
        if (a.gray()) return false;
        return r[0] < r[1] ? a.hue >= r[0] && a.hue < r[1] : a.hue >= r[0] || a.hue < r[1];
    }

    static ArrayList<AppInfo> filter(List<AppInfo> src, String q) {
        String n = Ui.norm(q);
        ArrayList<AppInfo> out = new ArrayList<>();
        if (n.isEmpty()) {
            out.addAll(src);
            return out;
        }
        ArrayList<AppInfo> words = new ArrayList<>(), inside = new ArrayList<>();
        for (AppInfo a : src) {
            if (a.norm.startsWith(n)) out.add(a);
            else if (a.norm.contains(" " + n)) words.add(a);
            else if (a.norm.contains(n)) inside.add(a);
        }
        out.addAll(words);
        out.addAll(inside);
        float[] r = colorWord(n);
        if (r != null) {
            ArrayList<AppInfo> byColor = new ArrayList<>();
            for (AppInfo a : src) if (inColor(a, r) && !out.contains(a)) byColor.add(a);
            Collections.sort(byColor, (x, y) -> Float.compare(x.rainbow(), y.rainbow()));
            out.addAll(byColor);
        }
        return out;
    }
}
