package com.jostin.prisma;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;

/** Ajustes y acomodo del inicio (todo en el teléfono, nada sale de él). */
final class Store {
    static final int APP = 0, WIDGET = 1, CLOCK = 2;
    static final int PAGE = 0, DOCK = 1;

    static final class Item {
        int type, container, page, x, y, sx = 1, sy = 1, widget = -1;
        String comp;
        long user;

        String key() {
            return comp + "#" + user;
        }

        JSONObject json() throws Exception {
            JSONObject o = new JSONObject();
            o.put("t", type).put("c", container).put("p", page).put("x", x).put("y", y).put("sx", sx).put("sy", sy).put("w", widget);
            if (comp != null) o.put("comp", comp).put("u", user);
            return o;
        }

        static Item from(JSONObject o) {
            Item i = new Item();
            i.type = o.optInt("t");
            i.container = o.optInt("c");
            i.page = o.optInt("p");
            i.x = o.optInt("x");
            i.y = o.optInt("y");
            i.sx = Math.max(1, o.optInt("sx", 1));
            i.sy = Math.max(1, o.optInt("sy", 1));
            i.widget = o.optInt("w", -1);
            i.comp = o.optString("comp", null);
            i.user = o.optLong("u");
            return i;
        }
    }

    static final ArrayList<Item> items = new ArrayList<>();
    static final HashSet<String> hidden = new HashSet<>();
    static String palette = "auto";
    /** bg 0 = Prisma, 1 = tu fondo de pantalla · sort 0 = por color, 1 = A–Z · iconStyle 0 originales, 1 Prisma, 2 Cristal */
    static int bg, cols = 4, iconStyle, sort, gen;
    static float iconScale = 1f;
    static boolean labels = true, glow = true, haptics = true, dots = true, lock, keyboard, fresh;
    private static SharedPreferences sp;

    private Store() {
    }

    static void load(Context c) {
        if (sp != null) return;
        sp = c.getApplicationContext().getSharedPreferences("prisma", Context.MODE_PRIVATE);
        palette = sp.getString("palette", "auto");
        bg = sp.getInt("bg", 0);
        cols = sp.getInt("cols", 4);
        iconStyle = sp.getInt("icons", 0);
        sort = sp.getInt("sort", 0);
        iconScale = sp.getFloat("scale", 1f);
        labels = sp.getBoolean("labels", true);
        glow = sp.getBoolean("glow", true);
        haptics = sp.getBoolean("haptics", true);
        dots = sp.getBoolean("dots", true);
        lock = sp.getBoolean("lock", false);
        keyboard = sp.getBoolean("keyboard", false);
        hidden.clear();
        hidden.addAll(sp.getStringSet("hidden", new HashSet<>()));
        fresh = !sp.contains("items");
        items.clear();
        try {
            JSONArray a = new JSONArray(sp.getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) items.add(Item.from(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
    }

    static void saveItems() {
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) a.put(i.json());
        } catch (Exception ignored) {
        }
        sp.edit().putString("items", a.toString()).apply();
        fresh = false;
    }

    static void saveSettings() {
        sp.edit().putString("palette", palette).putInt("bg", bg).putInt("cols", cols).putInt("icons", iconStyle).putInt("sort", sort)
                .putFloat("scale", iconScale).putBoolean("labels", labels).putBoolean("glow", glow).putBoolean("haptics", haptics)
                .putBoolean("dots", dots).putBoolean("lock", lock).putBoolean("keyboard", keyboard)
                .putStringSet("hidden", new HashSet<>(hidden)).apply();
        gen++;
    }
}
