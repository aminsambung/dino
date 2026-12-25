package com.aminsambung.dinohutan;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.*;

public class GameView extends View {
    static final float W = 2400, H = 3600, MAX = 25;
    static class Thing {
        float x, y, r; int type;
        Thing(float x, float y, float r, int type) { this.x = x; this.y = y; this.r = r; this.type = type; }
    }
    // rintangan: 0 pohon, 1 batu, 2 duri, 3 rawa
    final List<Thing> obs = new ArrayList<>(), food = new ArrayList<>(), plants = new ArrayList<>(), hunters = new ArrayList<>();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Random rnd = new Random();
    final SharedPreferences prefs;
    float px, py, tx, ty, hunger, alive, hurt, eating, walk;
    int state, eaten, level, best, face = 1;
    long last;

    public GameView(Context c) {
        super(c);
        prefs = c.getSharedPreferences("dino", 0);
        best = prefs.getInt("best", 0);
        reset();
    }

    float rand(float a, float b) { return a + rnd.nextFloat() * (b - a); }
    static float dist(float ax, float ay, float bx, float by) { return (float) Math.hypot(ax - bx, ay - by); }

    void reset() {
        obs.clear(); food.clear(); plants.clear(); hunters.clear();
        px = tx = W / 2; py = ty = H / 2;
        hunger = 20; alive = hurt = eating = 0; eaten = 0; level = 1;
        for (int i = 0; i < 260; i++) plants.add(new Thing(rand(0, W), rand(0, H), rand(30, 80), rnd.nextInt(3)));
        for (int i = 0; i < 70; i++) {
            int type = i < 28 ? 0 : i < 45 ? 1 : i < 60 ? 2 : 3;
            float r = type == 3 ? rand(120, 200) : rand(55, 95);
            float x = rand(0, W), y = rand(0, H);
            if (dist(x, y, px, py) > 420) obs.add(new Thing(x, y, r, type));
        }
        for (int i = 0; i < 6; i++) addFood();
        addHunter();
    }

    void addFood() {
        float x, y;
        do { x = rand(120, W - 120); y = rand(120, H - 120); } while (blocked(x, y, 40) || dist(x, y, px, py) < 300);
        food.add(new Thing(x, y, 36, rnd.nextInt(2)));
    }

    void addHunter() {
        float x = px < W / 2 ? W - 100 : 100;
        hunters.add(new Thing(x, rand(100, H - 100), 75, 0));
    }

    boolean blocked(float x, float y, float r) {
        for (Thing o : obs) if (o.type < 2 && dist(x, y, o.x, o.y) < r + o.r * .7f) return true;
        return false;
    }

    boolean on(int type) {
        for (Thing o : obs) if (o.type == type && dist(px, py, o.x, o.y) < o.r + 30) return true;
        return false;
    }

    void update(float dt) {
        alive += dt; hurt -= dt; eating -= dt;
        hunger -= dt * (1 + (level - 1) * .08f);
        float d = dist(px, py, tx, ty);
        if (d > 10) {
            float step = Math.min(d, (on(3) ? 180 : 430) * dt);
            float dx = (tx - px) / d * step, dy = (ty - py) / d * step;
            if (!blocked(px + dx, py, 45)) px += dx;
            if (!blocked(px, py + dy, 45)) py += dy;
            if (Math.abs(dx) > 1) face = dx > 0 ? 1 : -1;
            walk += dt * 10;
        }
        if (hurt <= 0 && on(2)) { hunger -= 3; hurt = 1.5f; }
        for (Thing h : hunters) {
            float hd = Math.max(1, dist(px, py, h.x, h.y));
            // mengejar bila dekat, selain itu berkeliaran; h.type = arah hadap
            float speed = hd < 650 ? Math.min(360, 210 + level * 18) : 90;
            if (hurt > .3f) speed = -120;
            float dx = (px - h.x) / hd * speed * dt, dy = (py - h.y) / hd * speed * dt;
            if (!blocked(h.x + dx, h.y, 40)) h.x += dx;
            if (!blocked(h.x, h.y + dy, 40)) h.y += dy;
            h.type = px > h.x ? 1 : -1;
            if (hurt <= 0 && hd < 110) { hunger -= 7; hurt = 2; }
        }
        for (int i = food.size() - 1; i >= 0; i--) {
            Thing f = food.get(i);
            if (dist(px, py, f.x, f.y) < 100) {
                food.remove(i); eaten++; eating = .5f;
                hunger = Math.min(MAX, hunger + 7);
                if (eaten % 5 == 0) { level++; if (hunters.size() < 4) addHunter(); }
                addFood();
            }
        }
        if (hunger <= 0) {
            state = 2;
            if (eaten > best) { best = eaten; prefs.edit().putInt("best", best).apply(); }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float s = getWidth() / 1000f;
        if (state != 1) {
            if (e.getAction() == MotionEvent.ACTION_DOWN && (state == 0 || hurt < -1)) {
                reset(); state = 1; last = 0;
            }
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_UP) { tx = px; ty = py; }
        else { tx = e.getX() / s + camX(); ty = e.getY() / s + camY(); }
        return true;
    }

    float camX() { return Math.max(0, Math.min(W - 1000, px - 500)); }
    float camY() {
        float vh = getHeight() * 1000f / getWidth();
        return Math.max(0, Math.min(H - vh, py - vh / 2));
    }

    void circle(Canvas c, float x, float y, float r, int color) { p.setColor(color); c.drawCircle(x, y, r, p); }
    void oval(Canvas c, float l, float t, float r, float b, int color) { p.setColor(color); c.drawOval(l, t, r, b, p); }
    void line(Canvas c, Path path, float width, int color) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width); p.setColor(color);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    /* Bayi sauropoda (leher panjang, kulit belang) atau predator (kepala besar). */
    void dino(Canvas c, float x, float y, int dir, float step, boolean bite, boolean hunter) {
        int skin = hunter ? 0xff9a4a32 : 0xff8d8371, dark = hunter ? 0xff5e2a1d : 0xff514a40, light = hunter ? 0xffc9805a : 0xffb4aa93;
        c.save(); c.translate(x, y); c.scale(dir, 1);
        oval(c, -90, 45, 90, 80, 0x55000000);
        Path tail = new Path(); tail.moveTo(-50, 0); tail.quadTo(-130, 0, -175, 45 + (float) Math.sin(step) * 12);
        line(c, tail, 34, skin);
        for (int i = 0; i < 4; i++) {
            float swing = (float) Math.sin(step + i * 1.7f) * 16, lx = i < 2 ? -45 : 45;
            Path leg = new Path(); leg.moveTo(lx + (i % 2) * 18, 10); leg.lineTo(lx + (i % 2) * 18 + swing, 65);
            line(c, leg, 30, i % 2 == 0 ? dark : skin);
        }
        oval(c, -82, -45, 78, 45, skin);
        oval(c, -55, 8, 60, 43, light);
        for (int i = 0; i < 9; i++) circle(c, -58 + i * 14, -22 + (i * 17 % 29), 7 + i % 3 * 3, dark);
        float hx = bite ? 150 : hunter ? 100 : 120, hy = bite ? 40 : hunter ? -55 : -105;
        Path neck = new Path(); neck.moveTo(48, -5); neck.quadTo(105, -20, hx, hy);
        line(c, neck, 46, dark); line(c, neck, 36, skin);
        float big = hunter ? 1.5f : 1;
        oval(c, hx - 28 * big, hy - 26 * big, hx + 40 * big, hy + 22 * big, skin);
        oval(c, hx, hy - 4, hx + 52 * big, hy + 22 * big, light);
        circle(c, hx + 8, hy - 10, 11, hunter ? 0xffffcc00 : 0xff1c1410);
        circle(c, hx + 11, hy - 13, 3.5f, 0xffffffff);
        circle(c, hx + 42 * big, hy + 2, 3, dark);
        Path mouth = new Path(); mouth.moveTo(hx + 10, hy + 13 * big); mouth.lineTo(hx + 48 * big, hy + 11 * big);
        line(c, mouth, 4, dark);
        if (hunter) for (int i = 0; i < 5; i++) circle(c, hx + 16 + i * 12, hy + 21, 4, 0xfffff5dd);
        c.restore();
    }

    void fern(Canvas c, Thing t) {
        for (int i = 0; i < 7; i++) {
            double a = Math.PI + i * Math.PI / 6;
            Path leaf = new Path(); leaf.moveTo(t.x, t.y);
            leaf.quadTo(t.x + (float) Math.cos(a) * t.r, t.y + (float) Math.sin(a) * t.r * 1.4f,
                    t.x + (float) Math.cos(a) * t.r * 1.6f, t.y + (float) Math.sin(a) * t.r * .6f);
            line(c, leaf, t.r / 6, t.type == 0 ? 0xff3f7a34 : t.type == 1 ? 0xff5a8f3a : 0xff2c5e32);
        }
    }

    void text(Canvas c, String s, float x, float y, float size, int color) {
        p.setTextSize(size); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
        p.setShadowLayer(6, 0, 3, 0xff000000); p.setColor(color);
        c.drawText(s, x, y, p);
        p.clearShadowLayer();
    }

    @Override protected void onDraw(Canvas c) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(.05f, (now - last) / 1e9f);
        last = now;
        if (state == 1) update(dt); else if (state == 2) hurt -= dt;
        if (state == 2 && hurt > 0) hurt = 0;
        float s = getWidth() / 1000f, vh = getHeight() / s, cx = camX(), cy = camY();
        c.drawColor(0xff4b4a2c);
        c.save(); c.scale(s, s); c.translate(-cx, -cy);
        for (Thing t : plants) fern(c, t);
        for (Thing o : obs) {
            if (o.type == 3) { oval(c, o.x - o.r, o.y - o.r * .7f, o.x + o.r, o.y + o.r * .7f, 0xff34402b);
                oval(c, o.x - o.r * .6f, o.y - o.r * .4f, o.x + o.r * .5f, o.y + o.r * .3f, 0xff455a3c); }
            else if (o.type == 1) { oval(c, o.x - o.r, o.y - o.r * .7f, o.x + o.r, o.y + o.r * .7f, 0xff66675f);
                oval(c, o.x - o.r * .7f, o.y - o.r * .65f, o.x + o.r * .3f, o.y, 0xff8b8d82); }
            else if (o.type == 2) for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                Path thorn = new Path(); thorn.moveTo(o.x, o.y);
                thorn.lineTo(o.x + (float) Math.cos(a) * o.r, o.y + (float) Math.sin(a) * o.r);
                line(c, thorn, 9, i % 2 == 0 ? 0xff7b2f3a : 0xffb0884f);
            }
        }
        for (Thing f : food) {
            circle(c, f.x, f.y, 58, 0x44ffee88);
            oval(c, f.x - 40, f.y - 24, f.x + 40, f.y + 28, f.type == 0 ? 0xff9ac65a : 0xffd8452f);
            oval(c, f.x - 30, f.y - 20, f.x + 30, f.y + 17, f.type == 0 ? 0xfff6efcf : 0xffffa090);
        }
        for (Thing h : hunters) dino(c, h.x, h.y, h.type == 0 ? 1 : h.type, walk + h.x / 30, false, true);
        if (hurt <= 0 || (int) (hurt * 10) % 2 == 0 || state != 1) dino(c, px, py, face, walk, eating > 0, false);
        for (Thing o : obs) if (o.type == 0) {
            p.setColor(0xff5b3d26); c.drawRect(o.x - o.r * .3f, o.y - o.r * 1.8f, o.x + o.r * .3f, o.y + o.r * .5f, p);
            for (int i = -2; i <= 2; i++) circle(c, o.x + i * o.r * .55f, o.y - o.r * (2 - Math.abs(i) * .25f), o.r * .7f, i % 2 == 0 ? 0xdd1f4d2b : 0xdd2e6636);
        }
        // panah menuju makanan terdekat
        Thing near = null;
        for (Thing f : food) if (near == null || dist(px, py, f.x, f.y) < dist(px, py, near.x, near.y)) near = f;
        if (near != null && state == 1) {
            float d = Math.max(1, dist(px, py, near.x, near.y));
            if (d > 350) circle(c, px + (near.x - px) / d * 210, py + (near.y - py) / d * 210, 18, 0xffffd84a);
        }
        c.restore();

        c.save(); c.scale(s, s);
        if (state == 1) {
            p.setColor(0xaa000000); c.drawRoundRect(40, 60, 960, 110, 25, 25, p);
            p.setColor(hunger > 8 ? 0xff7ed957 : 0xffff5a3c);
            c.drawRoundRect(45, 65, 45 + 910 * Math.max(0, hunger) / MAX, 105, 20, 20, p);
            text(c, "Lapar: " + (int) Math.ceil(Math.max(0, hunger)) + " dtk", 500, 165, 44, -1);
            text(c, "Makanan " + eaten + "   Level " + level, 500, 225, 40, 0xffffe08a);
        } else {
            c.drawColor(0xbb000000);
            text(c, state == 0 ? "DINO HUTAN" : "KAMU MATI KELAPARAN", 500, vh * .3f, state == 0 ? 110 : 62, 0xffffd84a);
            if (state == 0) dino(c, 490, vh * .48f, 1, 0, false, false);
            else text(c, "Makanan " + eaten + " | Bertahan " + (int) alive + " dtk", 500, vh * .45f, 44, -1);
            text(c, "Tahan layar untuk berjalan", 500, vh * .63f, 40, -1);
            text(c, "Hindari predator, duri, dan rawa", 500, vh * .68f, 40, -1);
            text(c, "Ketuk untuk mulai   •   Rekor: " + best, 500, vh * .78f, 42, 0xffa8f08a);
        }
        c.restore();
        postInvalidateOnAnimation();
    }
}
