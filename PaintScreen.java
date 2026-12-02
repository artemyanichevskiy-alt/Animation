package com.animstudio;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayDeque;

/** Редактор текстуры блока: рисуй пиксели на любой грани. */
public class PaintScreen extends Screen {
    private static final String[] FACES = {"Низ", "Верх", "Север", "Юг", "Запад", "Восток"};
    private static final String[] TOOLS = {"Карандаш", "Ластик", "Заливка", "Пипетка"};
    private static final int[] PAL = {0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFC0C0C0, 0xFFFF0000, 0xFFFF8000, 0xFFFFFF00, 0xFF00FF00,
            0xFF00AA00, 0xFF00FFFF, 0xFF0000FF, 0xFF800080, 0xFFFF00FF, 0xFF8B4513, 0xFFFFC0CB, 0xFF404040};

    private final Screen parent;
    private final StudioObject o;
    private int face = 0, tool = 0, color = 0xFFFF0000;
    private int cell, gx = 10, gy = 30, palX, palY, hexY, x0;
    private TextFieldWidget hex;
    private ButtonWidget useBtn;
    private boolean refreshing;

    public PaintScreen(Screen parent, StudioObject o) {
        super(Text.literal("Текстура"));
        this.parent = parent;
        this.o = o;
    }

    @Override public boolean shouldPause() { return false; }
    @Override public void close() { client.setScreen(parent); }

    private ButtonWidget btn(String t, int x, int y, int w, ButtonWidget.PressAction a) {
        return addDrawableChild(ButtonWidget.builder(Text.literal(t), a).dimensions(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        if (o.paint == null) Paint.initFromBlock(o);
        Paint.ensure(o);
        cell = MathHelper.clamp(Math.min((height - 50) / 16, (width - 240) / 16), 4, 20);
        x0 = gx + cell * 16 + 14;
        int y = 30;
        for (int i = 0; i < 6; i++) {
            final int fi = i;
            btn(FACES[i], x0 + (i % 2) * 52, y + (i / 2) * 20, 50, b -> face = fi);
        }
        hexY = y + 3 * 20 + 4;
        hex = new TextFieldWidget(textRenderer, x0 + 24, hexY, 76, 18, Text.empty());
        hex.setMaxLength(6);
        hex.setText(String.format("%06X", color & 0xFFFFFF));
        hex.setChangedListener(s -> {
            if (refreshing || s.length() != 6) return;
            try { color = 0xFF000000 | Integer.parseInt(s, 16); } catch (NumberFormatException ignored) {}
        });
        addDrawableChild(hex);
        palX = x0;
        palY = hexY + 24;

        int x1 = x0 + 108, yy = 30;
        for (int i = 0; i < 4; i++) { final int ti = i; btn(TOOLS[i], x1, yy, 100, b -> tool = ti); yy += 20; }
        yy += 6;
        btn("Очистить грань", x1, yy, 100, b -> { java.util.Arrays.fill(o.paint[face], 0); changed(); }); yy += 20;
        btn("Взять с блока", x1, yy, 100, b -> { Paint.initFromBlock(o); o.painted = true; }); yy += 20;
        btn("На все грани", x1, yy, 100, b -> {
            for (int f = 0; f < 6; f++) if (f != face) System.arraycopy(o.paint[face], 0, o.paint[f], 0, 256);
            changed();
        }); yy += 20;
        useBtn = btn("Текстура: " + (o.painted ? "ВКЛ" : "выкл"), x1, yy, 100, b -> {
            o.painted = !o.painted;
            useBtn.setMessage(Text.literal("Текстура: " + (o.painted ? "ВКЛ" : "выкл")));
        }); yy += 26;
        btn("Готово", x1, yy, 100, b -> close());
    }

    private void changed() {
        o.painted = true;
        o.paintDirty = true;
        Paint.ensure(o);
        if (useBtn != null) useBtn.setMessage(Text.literal("Текстура: ВКЛ"));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        renderBackground(ctx);
        ctx.drawTextWithShadow(textRenderer, "Рисуй на блоке " + o.blockId + " | грань: " + FACES[face] + " | " + TOOLS[tool]
                + "  (ПКМ = стирать)", 10, 10, 0xFFFFFF);
        int[] px = o.paint[face];
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int sx = gx + x * cell, sy = gy + y * cell;
                ctx.fill(sx, sy, sx + cell, sy + cell, ((x + y) & 1) == 0 ? 0xFF606060 : 0xFF4A4A4A);
                int c = px[y * 16 + x];
                if ((c >>> 24) != 0) ctx.fill(sx, sy, sx + cell, sy + cell, c);
            }
        ctx.drawBorder(gx - 1, gy - 1, cell * 16 + 2, cell * 16 + 2, 0xFFFFFFFF);
        ctx.fill(x0, hexY, x0 + 20, hexY + 18, color);
        for (int i = 0; i < 16; i++) {
            int sx = palX + (i % 4) * 17, sy = palY + (i / 4) * 17;
            ctx.fill(sx, sy, sx + 16, sy + 16, PAL[i]);
        }
        super.render(ctx, mx, my, delta);
    }

    private boolean inGrid(double mx, double my) {
        return mx >= gx && my >= gy && mx < gx + cell * 16 && my < gy + cell * 16;
    }

    private void paintAt(double mx, double my, boolean erase, boolean drag) {
        int x = (int) ((mx - gx) / cell), y = (int) ((my - gy) / cell);
        int[] px = o.paint[face];
        int idx = y * 16 + x;
        switch (tool) {
            case 0 -> px[idx] = erase ? 0 : color;
            case 1 -> px[idx] = 0;
            case 2 -> { if (!drag) fill(px, x, y, erase ? 0 : color); }
            case 3 -> {
                if (!drag && (px[idx] >>> 24) != 0) {
                    color = 0xFF000000 | (px[idx] & 0xFFFFFF);
                    refreshing = true; hex.setText(String.format("%06X", color & 0xFFFFFF)); refreshing = false;
                }
                return;
            }
        }
        changed();
    }

    private void fill(int[] px, int sx, int sy, int to) {
        int from = px[sy * 16 + sx];
        if (from == to) return;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sy});
        while (!q.isEmpty()) {
            int[] p = q.poll();
            int x = p[0], y = p[1];
            if (x < 0 || y < 0 || x > 15 || y > 15 || px[y * 16 + x] != from) continue;
            px[y * 16 + x] = to;
            q.add(new int[]{x + 1, y}); q.add(new int[]{x - 1, y}); q.add(new int[]{x, y + 1}); q.add(new int[]{x, y - 1});
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (inGrid(mx, my)) { paintAt(mx, my, button == 1, false); return true; }
        for (int i = 0; i < 16; i++) {
            int sx = palX + (i % 4) * 17, sy = palY + (i / 4) * 17;
            if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
                color = PAL[i];
                refreshing = true; hex.setText(String.format("%06X", color & 0xFFFFFF)); refreshing = false;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (inGrid(mx, my) && (tool == 0 || tool == 1)) { paintAt(mx, my, button == 1, true); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
}
