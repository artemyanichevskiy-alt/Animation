package com.animstudio;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.List;
import java.util.function.Consumer;

/** Меню сохранённых моделей: клик по строке = выбрать, «Удалить» (дважды) = удалить файл. */
public class ModelMenuScreen extends Screen {
    private static final int ROW = 22, DEL_W = 64;

    private final Screen parent;
    private final String heading;
    private final Consumer<String> onPick;
    private List<String> names = List.of();
    private int scroll, listX, listW, listTop, listBottom;
    private String confirmDel;

    public ModelMenuScreen(Screen parent, String heading, Consumer<String> onPick) {
        super(Text.literal("Меню моделей"));
        this.parent = parent;
        this.heading = heading;
        this.onPick = onPick;
    }

    @Override public boolean shouldPause() { return false; }
    @Override public void close() { client.setScreen(parent); }

    @Override
    protected void init() {
        names = ModelStore.list();
        listW = Math.min(320, width - 20);
        listX = width / 2 - listW / 2;
        listTop = 44;
        listBottom = height - 38;
        scroll = MathHelper.clamp(scroll, 0, maxScroll());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(width / 2 - 50, height - 28, 100, 20).build());
    }

    private int maxScroll() { return Math.max(0, names.size() * ROW - (listBottom - listTop)); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        renderBackground(ctx);
        ctx.drawCenteredTextWithShadow(textRenderer, heading, width / 2, 12, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, "Папка: config/animstudio/models", width / 2, 26, 0x888888);
        ctx.fill(listX - 4, listTop - 4, listX + listW + 4, listBottom + 4, 0x99000000);

        if (names.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, "Пока нет сохранённых моделей", width / 2, listTop + 20, 0xAAAAAA);
        }
        ctx.enableScissor(listX, listTop, listX + listW, listBottom);
        for (int i = 0; i < names.size(); i++) {
            int y = listTop + i * ROW - scroll;
            if (y + ROW < listTop || y > listBottom) continue;
            String n = names.get(i);
            boolean hover = mx >= listX && mx < listX + listW - DEL_W - 4 && my >= y && my < y + ROW - 2
                    && my >= listTop && my < listBottom;
            ctx.fill(listX, y, listX + listW - DEL_W - 4, y + ROW - 2, hover ? 0xFF4A6A9A : 0xFF303030);
            ctx.drawTextWithShadow(textRenderer, n, listX + 6, y + 7, 0xFFFFFF);
            boolean ask = n.equals(confirmDel);
            ctx.fill(listX + listW - DEL_W, y, listX + listW, y + ROW - 2, ask ? 0xFFAA2222 : 0xFF553333);
            ctx.drawCenteredTextWithShadow(textRenderer, ask ? "Точно?" : "Удалить", listX + listW - DEL_W / 2, y + 7, 0xFFFFFF);
        }
        ctx.disableScissor();
        super.render(ctx, mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || mx < listX || mx >= listX + listW || my < listTop || my >= listBottom) return false;
        int i = (int) ((my - listTop + scroll) / ROW);
        if (i < 0 || i >= names.size()) return false;
        String n = names.get(i);
        if (mx >= listX + listW - DEL_W) {
            if (n.equals(confirmDel)) {
                ModelStore.delete(n);
                confirmDel = null;
                names = ModelStore.list();
                scroll = MathHelper.clamp(scroll, 0, maxScroll());
            } else {
                confirmDel = n;
            }
            return true;
        }
        onPick.accept(n);
        close();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        scroll = MathHelper.clamp(scroll - (int) (amount * ROW), 0, maxScroll());
        return true;
    }
}
