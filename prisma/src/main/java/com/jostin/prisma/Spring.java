package com.jostin.prisma;

import android.view.View;

/** Resorte físico: sigue la velocidad de tu dedo al soltar, en vez de una animación de duración fija. */
final class Spring implements Runnable {
    interface L {
        void set(float v);

        void done(float v);
    }

    private final View host;
    private final L l;
    float value, vel, target;
    float stiffness = 420f, ratio = 0.9f;
    private boolean running;
    private long last;

    Spring(View host, L l) {
        this.host = host;
        this.l = l;
    }

    void to(float from, float to, float v0) {
        value = from;
        target = to;
        vel = v0;
        if (!running) {
            running = true;
            last = System.nanoTime();
            host.postOnAnimation(this);
        }
    }

    void cancel() {
        running = false;
        host.removeCallbacks(this);
    }

    boolean running() {
        return running;
    }

    @Override
    public void run() {
        if (!running) return;
        long now = System.nanoTime();
        float dt = Math.min(0.034f, (now - last) / 1e9f);
        if (dt <= 0f) dt = 0.008f;
        last = now;
        float c = 2f * ratio * (float) Math.sqrt(stiffness), h = dt / 4f;
        for (int i = 0; i < 4; i++) {
            float a = -stiffness * (value - target) - c * vel;
            vel += a * h;
            value += vel * h;
        }
        if (Math.abs(value - target) < 0.002f && Math.abs(vel) < 0.03f) {
            value = target;
            vel = 0;
            running = false;
            l.set(value);
            l.done(value);
            return;
        }
        l.set(value);
        host.postOnAnimation(this);
    }
}
