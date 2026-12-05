package com.jostin.prisma;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Arrastrar: apps (desde el inicio, el dock o el cajón), widgets y el reloj.
 * Una silueta punteada marca dónde va a caer; en las orillas cambia de página (y crea una nueva al final);
 * arriba salen «Quitar», «Info» y «Desinstalar». Si caes sobre otra app, intercambian lugar.
 */
final class Drag {
    private final Home h;
    boolean active;
    private AppInfo app;
    private Store.Item item, placed;
    private View source;
    private ImageView img;
    private float offX, offY, lastX, lastY;
    private Page target;
    private boolean toDock, iconImage;
    private int tx, ty, sx = 1, sy = 1, drop = -1, flipDir;
    private final Runnable flip = this::flipPage;

    Drag(Home h) {
        this.h = h;
    }

    void start(View src, AppInfo a, Store.Item it, float rx, float ry) {
        active = true;
        source = src;
        app = a;
        item = it;
        sx = it != null ? it.sx : 1;
        sy = it != null ? it.sy : 1;
        iconImage = a != null;
        Bitmap b = iconImage ? iconBitmap(a) : snapshot(src);
        img = new ImageView(h);
        img.setImageBitmap(b);
        h.dragLayer.addView(img, new FrameLayout.LayoutParams(b.getWidth(), b.getHeight()));
        if (iconImage) {
            offX = b.getWidth() / 2f;
            offY = b.getHeight() / 2f;
        } else {
            int[] l = new int[2];
            src.getLocationOnScreen(l);
            offX = rx - l[0];
            offY = ry - l[1];
        }
        img.setPivotX(offX);
        img.setPivotY(offY);
        img.animate().scaleX(1.08f).scaleY(1.08f).setDuration(160).start();
        if (it != null && src != null) src.setVisibility(View.INVISIBLE);
        h.showDropBar(it != null, a);
        if (it == null) h.closeDrawer();
        move(rx, ry);
    }

    private Bitmap iconBitmap(AppInfo a) {
        int s = Icons.size, size = Math.round(s / Icons.GLOW_SHAPE);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        boolean labels = Store.labels;
        Store.labels = false;
        Cells.draw(c, a, size / 2f, (size - s) / 2f, size, false, 1f);
        Store.labels = labels;
        return b;
    }

    private static Bitmap snapshot(View v) {
        int w = Math.max(1, v.getWidth()), ht = Math.max(1, v.getHeight());
        Bitmap b = Bitmap.createBitmap(w, ht, Bitmap.Config.ARGB_8888);
        try {
            v.draw(new Canvas(b));
        } catch (Throwable t) {
            // Algunos widgets usan imágenes que no se pueden copiar: se muestra un cuadro de vidrio
            b.eraseColor(0);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x40FFFFFF);
            new Canvas(b).drawRoundRect(new RectF(0, 0, w, ht), Ui.dp(24), Ui.dp(24), p);
        }
        return b;
    }

    void move(float rx, float ry) {
        if (!active) return;
        lastX = rx;
        lastY = ry;
        int[] dl = new int[2];
        h.dragLayer.getLocationOnScreen(dl);
        img.setTranslationX(rx - offX - dl[0]);
        img.setTranslationY(ry - offY - dl[1]);
        drop = h.dropHit(rx, ry);
        h.dropHighlight(drop);
        if (drop >= 0) {
            clearHint();
            target = null;
            setFlip(0);
            return;
        }
        float cx = rx - offX + img.getWidth() / 2f, cy = ry - offY + img.getHeight() / 2f;
        boolean dockOk = item == null || item.type == Store.APP;
        int[] bl = new int[2];
        h.dockBox.getLocationOnScreen(bl);
        boolean overDock = dockOk && ry >= bl[1] - Ui.dp(6);
        Page p = overDock ? h.dock : h.workspace.page(h.workspace.current);
        if (p != target) clearHint();
        target = p;
        toDock = overDock;
        if (sx > p.cols || sy > p.rows) {
            target = null;
            return;
        }
        int[] pl = new int[2];
        p.getLocationOnScreen(pl);
        int[] cell = p.cellFor(cx - pl[0], cy - pl[1], sx, sy);
        tx = cell[0];
        ty = cell[1];
        p.hint(tx, ty, sx, sy);
        int w = h.root.getWidth(), edge = Ui.dp(26);
        setFlip(overDock ? 0 : rx < edge ? -1 : rx > w - edge ? 1 : 0);
    }

    private void clearHint() {
        if (target != null) target.clearHint();
    }

    private void setFlip(int dir) {
        if (dir == flipDir) return;
        flipDir = dir;
        h.root.removeCallbacks(flip);
        if (dir != 0) h.root.postDelayed(flip, 520);
    }

    private void flipPage() {
        if (!active || flipDir == 0) return;
        Workspace ws = h.workspace;
        int n = ws.current + flipDir;
        if (n < 0) return;
        if (n >= ws.count()) {
            if (ws.page(ws.current).emptyBut(source)) return;
            h.addEmptyPage();
        }
        clearHint();
        ws.snapTo(n, true);
        Ui.tick(h.root);
        h.root.postDelayed(() -> {
            if (active) move(lastX, lastY);
        }, 400);
        h.root.postDelayed(flip, 950);
    }

    void drop(float rx, float ry, boolean cancel) {
        if (!active) return;
        if (!cancel) move(rx, ry);
        h.root.removeCallbacks(flip);
        flipDir = 0;
        clearHint();
        boolean changed = false;
        placed = null;
        if (!cancel && drop >= 0) {
            if (drop == Home.D_REMOVE && item != null) {
                h.removeItem(item, false);
                changed = true;
            } else if (drop == Home.D_INFO && app != null) {
                h.appInfo(app);
            } else if (drop == Home.D_UNINSTALL && app != null) {
                h.uninstall(app);
            }
        } else if (!cancel && target != null) {
            changed = place(target, toDock, tx, ty);
            if (!changed) h.toast("Ahí ya no cabe");
        }
        h.hideDropBar();
        final ImageView v = img;
        final View src = source;
        img = null;
        active = false;
        if (src != null) src.setVisibility(View.VISIBLE);
        boolean pages = h.normalizePages();
        View landed = null;
        if (changed || pages) {
            Store.saveItems();
            h.bindItems();
            if (placed != null) {
                if (placed.container == Store.PAGE && placed.page != h.workspace.current) h.workspace.snapTo(placed.page, false);
                landed = h.viewFor(placed);
            }
        }
        if (landed != null) {
            final View dest = landed;
            final boolean icon = iconImage, dockDrop = toDock;
            dest.setAlpha(0f);
            // Se espera a que la vista nueva tenga lugar en pantalla y la silueta vuela hasta ahí
            dest.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    dest.getViewTreeObserver().removeOnPreDrawListener(this);
                    int[] l = new int[2], dl = new int[2];
                    dest.getLocationOnScreen(l);
                    h.dragLayer.getLocationOnScreen(dl);
                    float nx, ny;
                    if (icon) {
                        float top = (dest.getHeight() - Cells.height(!dockDrop)) / 2f;
                        nx = l[0] + dest.getWidth() / 2f - v.getWidth() / 2f - dl[0];
                        ny = l[1] + top + Icons.size / 2f - v.getHeight() / 2f - dl[1];
                    } else {
                        nx = l[0] - dl[0];
                        ny = l[1] - dl[1];
                    }
                    v.setPivotX(v.getWidth() / 2f);
                    v.setPivotY(v.getHeight() / 2f);
                    v.animate().translationX(nx).translationY(ny).scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(new DecelerateInterpolator(2f))
                            .withEndAction(() -> {
                                dest.setAlpha(1f);
                                h.dragLayer.removeView(v);
                            }).start();
                    return true;
                }
            });
        } else {
            v.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(170).withEndAction(() -> h.dragLayer.removeView(v)).start();
        }
        source = null;
        app = null;
        item = null;
        target = null;
        drop = -1;
    }

    private boolean place(Page p, boolean dock, int x, int y) {
        int container = dock ? Store.DOCK : Store.PAGE, page = dock ? 0 : h.workspace.current;
        if (item == null) {
            Store.Item n = new Store.Item();
            n.type = Store.APP;
            n.comp = app.comp.flattenToShortString();
            n.user = app.serial;
            if (!p.free(x, y, 1, 1, null)) {
                int[] f = p.nearestFree(1, 1, x, y, null);
                if (f == null) return false;
                x = f[0];
                y = f[1];
            }
            set(n, container, page, x, y);
            Store.items.add(n);
            return true;
        }
        View ignore = source;
        if (p.free(x, y, sx, sy, ignore)) {
            set(item, container, page, x, y);
            return true;
        }
        View occ = p.at(x, y, ignore);
        if (sx == 1 && sy == 1 && occ instanceof IconView) {
            Store.Item o = ((IconView) occ).item;
            o.container = item.container;
            o.page = item.page;
            o.x = item.x;
            o.y = item.y;
            set(item, container, page, x, y);
            return true;
        }
        int[] f = p.nearestFree(sx, sy, x, y, ignore);
        if (f == null) return false;
        set(item, container, page, f[0], f[1]);
        return true;
    }

    private void set(Store.Item it, int container, int page, int x, int y) {
        it.container = container;
        it.page = page;
        it.x = x;
        it.y = y;
        tx = x;
        ty = y;
        placed = it;
    }
}
