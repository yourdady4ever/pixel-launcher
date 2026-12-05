package com.jostin.prisma;

import android.app.AlarmManager;
import android.content.ContentUris;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.text.TextPaint;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.Date;

/** El reloj Prisma: la hora enorme con el degradado de tu paleta, la fecha, la pila y tu próxima alarma. */
final class HeroView extends Tile {
    private final TextPaint time = new TextPaint(Paint.ANTI_ALIAS_FLAG), date = new TextPaint(Paint.ANTI_ALIAS_FLAG),
            sub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String t = "", d = "", s = "";
    private boolean shaderDirty = true;
    private float lift = 0f;

    HeroView(Home h) {
        super(h);
        time.setTypeface(Ui.THIN);
        time.setShadowLayer(Ui.dp(14), 0, Ui.dp(2), 0x40000000);
        date.setTypeface(Ui.REGULAR);
        date.setColor(0xF2FFFFFF);
        date.setTextSize(Ui.sp(17));
        date.setShadowLayer(Ui.dp(4), 0, Ui.dp(1), 0x66000000);
        sub.setTypeface(Ui.REGULAR);
        sub.setColor(0xCCFFFFFF);
        sub.setTextSize(Ui.sp(14));
        sub.setShadowLayer(Ui.dp(4), 0, Ui.dp(1), 0x66000000);
        update();
    }

    void update() {
        boolean h24 = DateFormat.is24HourFormat(getContext());
        long now = System.currentTimeMillis();
        t = DateFormat.format(h24 ? "HH:mm" : "h:mm", now).toString();
        String raw = new SimpleDateFormat("EEEE d 'de' MMMM", Ui.ES).format(new Date(now));
        d = raw.isEmpty() ? raw : Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
        StringBuilder b = new StringBuilder();
        if (home.battery >= 0) {
            b.append(home.battery).append(" %");
            if (home.charging) b.append(" · cargando");
        }
        try {
            AlarmManager am = getContext().getSystemService(AlarmManager.class);
            AlarmManager.AlarmClockInfo ai = am == null ? null : am.getNextAlarmClock();
            if (ai != null && ai.getTriggerTime() - now < 24L * 3600 * 1000) {
                if (b.length() > 0) b.append("   ·   ");
                b.append("alarma ").append(DateFormat.format(h24 ? "HH:mm" : "h:mm a", ai.getTriggerTime()));
            }
        } catch (Throwable ignored) {
        }
        s = b.toString();
        setContentDescription(t + ", " + d);
        invalidate();
    }

    void colors() {
        shaderDirty = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        time.setTextSize(Math.min(h * 0.44f, Math.min(Ui.sp(88), w * 0.3f)));
        shaderDirty = true;
    }

    @Override
    void pressed(boolean on) {
        animate().scaleX(on ? 0.97f : 1f).scaleY(on ? 0.97f : 1f).setDuration(on ? 120 : 260).start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float x = Ui.dp(14);
        if (shaderDirty) {
            shaderDirty = false;
            int[] p = Prisma.cur;
            float w = time.measureText("00:00");
            time.setShader(new LinearGradient(x, 0, x + w, 0, new int[]{Ui.mix(p[1], 0xFFFFFFFF, 0.45f), 0xFFFFFFFF, Ui.mix(p[4], 0xFFFFFFFF, 0.45f)},
                    null, Shader.TileMode.CLAMP));
        }
        float base = getHeight() * 0.5f;
        c.drawText(t, x - time.getTextSize() * 0.04f, base, time);
        float y = base + date.getFontSpacing() + Ui.dp(2);
        c.drawText(d, x, y, date);
        if (!s.isEmpty()) {
            y += sub.getFontSpacing() + Ui.dp(4);
            dot.setColor(Prisma.accent());
            c.drawCircle(x + Ui.dp(4), y - sub.getTextSize() * 0.36f, Ui.dp(4), dot);
            c.drawText(s, x + Ui.dp(15), y, sub);
        }
    }

    @Override
    void tap(float x, float y) {
        Intent i;
        if (y < getHeight() * 0.52f) {
            i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        } else {
            Uri.Builder u = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
            ContentUris.appendId(u, System.currentTimeMillis());
            i = new Intent(Intent.ACTION_VIEW).setData(u.build());
        }
        home.startSafe(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
