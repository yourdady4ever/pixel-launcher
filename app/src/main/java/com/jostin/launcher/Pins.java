package com.jostin.launcher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Drawable;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

/**
 * Atajos que otras apps piden poner en inicio («Agregar a pantalla de inicio» de Chrome, un chat de WhatsApp,
 * una ruta de Maps…). Se guardan como elementos «pin» y se abren con la API oficial de LauncherApps.
 */
final class Pins {
    private Pins() {}

    /** Lo que PinActivity dejó listo para que inicio lo coloque (misma app, así nadie de fuera lo puede falsificar). */
    static final class Pending {
        String pkg, id, label;
        long user;
        int widgetId = -1;
    }

    static volatile Pending pending;

    static long serial(Context c, UserHandle u) {
        UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        return um == null || u == null ? 0 : um.getSerialNumberForUser(u);
    }

    static UserHandle user(Context c, long serial) {
        UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        UserHandle u = um == null ? null : um.getUserForSerialNumber(serial);
        return u == null ? Process.myUserHandle() : u;
    }

    /** El atajo tal como lo tiene Android ahora (o null si la app lo quitó o Jostin no es el launcher predeterminado). */
    static ShortcutInfo find(Context c, String pkg, String id, long userSerial) {
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null || !la.hasShortcutHostPermission()) return null;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(pkg);
            q.setShortcutIds(Collections.singletonList(id));
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED | LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
            List<ShortcutInfo> l = la.getShortcuts(q, user(c, userSerial));
            return l == null || l.isEmpty() ? null : l.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    static boolean open(MainActivity a, HomeModel.Item it) {
        try {
            LauncherApps la = (LauncherApps) a.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            la.startShortcut(it.str("pkg", ""), it.str("sid", ""), null, null, user(a, it.data.optLong("user", 0)));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** El ícono en inicio: igual que el de una app, con la imagen y el nombre del atajo. */
    static final class Icon extends LinearLayout {
        final HomeModel.Item item;
        private final ImageView icon;
        private final TextView label;

        Icon(MainActivity a, HomeModel.Item it) {
            super(a);
            item = it;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            int size = Math.round(Ui.dp(a, 54) * Prefs.iconScale(a) / 100f);
            FrameLayout box = new FrameLayout(a);
            icon = new ImageView(a);
            box.addView(icon, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            int boxSize = size + Ui.dp(a, 12);
            addView(box, new LayoutParams(boxSize, boxSize));
            label = Ui.text(a, "", 12, Ui.TEXT, Ui.MEDIUM);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams ll = new LayoutParams(-1, -2);
            ll.topMargin = Ui.dp(a, 2);
            addView(label, ll);
            refresh();
            setOnClickListener(v -> {
                Sound.play(v, Sound.OPEN);
                if (!open(a, it)) Sheet.pill(a, a.backdrop(), "Ese atajo ya no se puede abrir");
            });
        }

        void refresh() {
            Context c = getContext();
            String pkg = item.str("pkg", "");
            ShortcutInfo si = find(c, pkg, item.str("sid", ""), item.data.optLong("user", 0));
            Drawable d = null;
            if (si != null) {
                try {
                    LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                    d = la.getShortcutBadgedIconDrawable(si, c.getResources().getDisplayMetrics().densityDpi);
                } catch (Exception ignored) {
                    // se usa el ícono de la app
                }
                CharSequence l = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
                if (l != null && !l.toString().equals(item.str("label", ""))) item.put("label", l.toString());
            }
            if (d != null) icon.setImageDrawable(d);
            else IconEngine.bind(icon, pkg);
            label.setText(item.str("label", "Atajo"));
            setContentDescription(item.str("label", "Atajo"));
            label.setVisibility(Prefs.homeLabels(c) ? VISIBLE : GONE);
            boolean light = Theme.wallLight;
            label.setTextColor(light ? 0xFF16171A : 0xFFF5F6F8);
            label.setShadowLayer(light ? 0 : Ui.dp(c, 4), 0, Ui.dp(c, 1), light ? 0 : 0xAA000000);
        }

        @Override
        protected void dispatchSetPressed(boolean pressed) {
            super.dispatchSetPressed(pressed);
            icon.animate().scaleX(pressed ? 0.88f : 1f).scaleY(pressed ? 0.88f : 1f).setDuration(pressed ? 90 : 220).start();
        }
    }
}
