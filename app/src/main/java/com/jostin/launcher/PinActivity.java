package com.jostin.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Bundle;

/**
 * Otra app pidió poner un atajo o un widget en inicio («Agregar a pantalla de inicio»).
 * Siempre pregunta antes; si aceptas, se le confirma a Android y Jostin lo coloca en inicio.
 */
public class PinActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
        LauncherApps.PinItemRequest req = null;
        try {
            req = la == null ? null : la.getPinItemRequest(getIntent());
        } catch (Exception ignored) {
            // petición rara
        }
        if (req == null || !req.isValid()) {
            finish();
            return;
        }
        final LauncherApps.PinItemRequest r = req;
        String what;
        if (r.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            ShortcutInfo si = r.getShortcutInfo();
            if (si == null) {
                finish();
                return;
            }
            CharSequence l = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
            what = "el atajo «" + (l == null ? "Atajo" : l) + "»";
        } else if (r.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) {
            AppWidgetProviderInfo info = r.getAppWidgetProviderInfo(this);
            if (info == null) {
                finish();
                return;
            }
            what = "el widget «" + info.loadLabel(getPackageManager()) + "»";
        } else {
            finish();
            return;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Agregar a inicio")
                .setMessage("¿Poner " + what + " en tu pantalla de inicio?")
                .setPositiveButton("Agregar", (d, w) -> accept(r))
                .setNegativeButton("Cancelar", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
    }

    private void accept(LauncherApps.PinItemRequest r) {
        Pins.Pending p = new Pins.Pending();
        try {
            if (!r.isValid()) {
                finish();
                return;
            }
            if (r.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                ShortcutInfo si = r.getShortcutInfo();
                CharSequence l = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
                p.pkg = si.getPackage();
                p.id = si.getId();
                p.label = l == null ? "Atajo" : l.toString();
                p.user = Pins.serial(this, si.getUserHandle());
                if (!r.accept()) {
                    finish();
                    return;
                }
            } else {
                int id = AppWidgets.host(this).allocateAppWidgetId();
                Bundle b = new Bundle();
                b.putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                if (!r.accept(b)) {
                    AppWidgets.delete(this, id);
                    finish();
                    return;
                }
                p.widgetId = id;
            }
        } catch (Exception e) {
            Bitacora.error("Agregar a inicio", e);
            finish();
            return;
        }
        Pins.pending = p;
        // Inicio lo coloca y te lleva a verlo
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
