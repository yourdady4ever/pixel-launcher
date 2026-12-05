package com.jostin.prisma;

import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.UserHandle;
import android.text.TextPaint;
import android.text.TextUtils;

/** Una app del cajón: nombre, ícono ya dibujado y su color principal. */
final class AppInfo {
    final ComponentName comp;
    final UserHandle user;
    final long serial;
    final String key, pkg;
    final boolean system;
    final LauncherActivityInfo info;
    String label, norm;
    volatile Bitmap icon;
    int color = 0xFF8A8A99;
    float hue, sat, val = 0.55f;
    private String shortLabel;
    private float shortW = -1;

    AppInfo(LauncherActivityInfo i, long serial) {
        info = i;
        comp = i.getComponentName();
        user = i.getUser();
        this.serial = serial;
        pkg = comp.getPackageName();
        key = comp.flattenToShortString() + "#" + serial;
        CharSequence l = i.getLabel();
        label = l == null ? pkg : l.toString().trim();
        norm = Ui.norm(label);
        int f = i.getApplicationInfo().flags;
        system = (f & ApplicationInfo.FLAG_SYSTEM) != 0 && (f & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
    }

    void setColor(int c) {
        color = c;
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        hue = h[0];
        sat = h[1];
        val = h[2];
    }

    boolean gray() {
        return sat < 0.2f || val < 0.18f;
    }

    /** Orden del arcoíris: rojo → naranja → … → rosa, y al final los grises de claro a oscuro. */
    float rainbow() {
        return gray() ? 1000f + (1f - val) : (hue + 12f) % 360f;
    }

    String label(TextPaint p, float w) {
        if (w != shortW) {
            shortLabel = TextUtils.ellipsize(label, p, w, TextUtils.TruncateAt.END).toString();
            shortW = w;
        }
        return shortLabel;
    }
}
