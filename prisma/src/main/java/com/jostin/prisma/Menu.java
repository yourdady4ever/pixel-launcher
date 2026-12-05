package com.jostin.prisma;

import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.util.List;

/** Menú flotante de vidrio (atajos de la app, quitar, desinstalar…). Aparece pegado a lo que tocaste. */
final class Menu {
    static final class Entry {
        final CharSequence label;
        final Drawable icon;
        final Runnable run;
        boolean danger;

        Entry(CharSequence l, Drawable i, Runnable r) {
            label = l;
            icon = i;
            run = r;
        }

        Entry danger() {
            danger = true;
            return this;
        }
    }

    private Menu() {
    }

    static PopupWindow show(Home h, List<Entry> entries, Rect anchor) {
        LinearLayout box = new LinearLayout(h);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(6);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.round(0xF0151520, 0x22FFFFFF, 24));
        final PopupWindow pw = new PopupWindow(box, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
        for (Entry e : entries) {
            LinearLayout row = new LinearLayout(h);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(14), 0, Ui.dp(20), 0);
            row.setMinimumHeight(Ui.dp(48));
            row.setMinimumWidth(Ui.dp(224));
            row.setBackground(Ui.ripple(null, 18));
            if (e.icon != null) {
                ImageView iv = new ImageView(h);
                iv.setImageDrawable(e.icon);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24));
                il.rightMargin = Ui.dp(14);
                row.addView(iv, il);
            } else {
                View dotv = new View(h);
                dotv.setBackground(Ui.round(e.danger ? 0xFFFF6B81 : 0x8CFFFFFF, 0, 4));
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8));
                dl.leftMargin = Ui.dp(8);
                dl.rightMargin = Ui.dp(22);
                row.addView(dotv, dl);
            }
            TextView t = Ui.text(h, e.label, 15, e.danger ? 0xFFFF8A9A : 0xFFF4F4F8, Ui.REGULAR);
            t.setSingleLine(true);
            row.addView(t);
            row.setOnClickListener(v -> {
                pw.dismiss();
                e.run.run();
            });
            box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        pw.setOutsideTouchable(true);
        pw.setBackgroundDrawable(new ColorDrawable(0));
        pw.setElevation(Ui.dp(14));
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = box.getMeasuredWidth(), ht = box.getMeasuredHeight(), sw = h.root.getWidth();
        int x = Math.max(Ui.dp(10), Math.min(sw - w - Ui.dp(10), anchor.centerX() - w / 2));
        int y = anchor.top - ht - Ui.dp(10);
        boolean above = y >= h.insetTop + Ui.dp(8);
        if (!above) y = anchor.bottom + Ui.dp(10);
        pw.showAtLocation(h.root, Gravity.TOP | Gravity.START, x, y);
        box.setAlpha(0f);
        box.setScaleX(0.86f);
        box.setScaleY(0.86f);
        box.setPivotX(Math.max(0, Math.min(w, anchor.centerX() - x)));
        box.setPivotY(above ? ht : 0);
        box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new DecelerateInterpolator(2f)).start();
        return pw;
    }
}
