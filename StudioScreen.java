package com.animstudio;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public class StudioScreen extends Screen {
    private static final String[] LABELS = {"X", "Y", "Z", "Поворот Y", "Наклон X", "Размер X", "Размер Y", "Размер Z", "Прозрачность"};
    private static final int N = 9;
    private static String lastBlock = "minecraft:stone";
    private static String lastMob = "minecraft:zombie";
    private static String lastText = "Привет";
    private static String lastItem = "minecraft:diamond_sword";

    private TextFieldWidget blockId, mobField, textField, itemField, envTimeF, envBrightF;
    private final TextFieldWidget[] f = new TextFieldWidget[9];
    private ButtonWidget regionBtn, playBtn, smoothBtn, envBtn, camBtn;
    private boolean look, scrub, refreshing, regionMode, switching;
    private long last = System.nanoTime();
    private int fx, fy, fmax, topEnd, panelX, panelY, tlY, botY;
    private ButtonWidget tabAnim, tabModel;
    private TextFieldWidget nameF;

    public StudioScreen() { super(Text.literal("Анимация")); }

    @Override public boolean shouldPause() { return false; }

    @Override
    public void removed() { if (!switching) Studio.deactivate(); }

    private ButtonWidget flowAuto(String t, ButtonWidget.PressAction a) {
        return flow(t, textRenderer.getWidth(t) + 14, a);
    }

    private void switchTab(boolean model) {
        if (Studio.modelMode == model) return;
        Studio.setMode(model);
        Studio.status = model ? "Редактор моделей" : "Анимации";
        switching = true;
        client.setScreen(new StudioScreen());
    }

    private void openMenu(String heading, Consumer<String> pick) {
        switching = true;
        client.setScreen(new ModelMenuScreen(this, heading, pick));
    }

    private ButtonWidget flow(String t, int w, ButtonWidget.PressAction a) {
        if (fx + w > fmax) { fx = 6; fy += 20; }
        ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(t), a).dimensions(fx, fy, w, 18).build());
        fx += w + 4;
        return b;
    }

    @Override
    protected void init() {
        switching = false;
        Studio.activate();
        fmax = width - 6;
        final boolean mm = Studio.modelMode;

        // ---- вкладки ----
        tabAnim = addDrawableChild(ButtonWidget.builder(Text.literal("Анимации"), b -> switchTab(false))
                .dimensions(6, 4, 90, 18).build());
        tabModel = addDrawableChild(ButtonWidget.builder(Text.literal("Модели"), b -> switchTab(true))
                .dimensions(100, 4, 90, 18).build());
        tabAnim.active = mm;
        tabModel.active = !mm;
        nameF = null;
        if (mm) {
            nameF = new TextFieldWidget(textRenderer, 232, 4, 150, 18, Text.empty());
            nameF.setMaxLength(48);
            nameF.setText(Studio.modelName);
            nameF.setChangedListener(s -> Studio.modelName = s);
            addDrawableChild(nameF);
        }

        // ---- верхняя панель ----
        blockId = new TextFieldWidget(textRenderer, 6, 26, 118, 18, Text.empty());
        blockId.setMaxLength(64);
        blockId.setText(lastBlock);
        blockId.setChangedListener(s -> lastBlock = s);
        addDrawableChild(blockId);
        fx = 128; fy = 26;
        flow("+ Блок", 50, b -> Studio.addBlock(blockId.getText().trim()));
        flow("+ Игрок", 56, b -> Studio.addPlayer());
        flow("+ Голова", 62, b -> Studio.addHead());
        if (fx + 104 > fmax) { fx = 6; fy += 20; }
        mobField = new TextFieldWidget(textRenderer, fx, fy, 100, 18, Text.empty());
        mobField.setMaxLength(64);
        mobField.setText(lastMob);
        mobField.setChangedListener(s -> lastMob = s);
        addDrawableChild(mobField);
        fx += 104;
        flow("+ Моб", 50, b -> Studio.addMob(mobField.getText().trim()));
        textField = field(lastText, 110, s -> lastText = s);
        flow("+ Текст", 56, b -> Studio.addText(textField.getText()));
        flow("Изм. текст", 70, b -> Studio.changeText(textField.getText()));
        flow("Цвет текста", 80, b -> Studio.cycleTextColor());
        itemField = field(lastItem, 110, s -> lastItem = s);
        flow("+ Предмет", 70, b -> Studio.addItem(itemField.getText().trim()));
        if (!mm) {
            flowAuto("+ Модель…", b -> openMenu("Добавить модель в сцену", Studio::addModel));
            flowAuto("Модель из файла…", b -> Studio.importModelFile());
        }
        flow("Текстура…", 76, b -> {
            StudioObject so = Studio.selected;
            if (so == null || so.type != null && !"block".equals(so.type)) { Studio.status = "Выбери блок"; return; }
            switching = true;
            client.setScreen(new PaintScreen(this, so));
        });
        flow("Скин…", 46, b -> Studio.loadSkinForSelected());
        flow("Руки", 40, b -> Studio.toggleSlim());
        flow("Удалить объект", 94, b -> Studio.deleteSelected());
        regionBtn = flow("Выбор блоков: выкл", 124, b -> {
            regionMode = !regionMode;
            regionBtn.setMessage(Text.literal("Выбор блоков: " + (regionMode ? "ВКЛ" : "выкл")));
        });
        flow("Убрать блоки", 80, b -> Studio.removeRegion());
        flow("Копировать", 70, b -> Studio.copyRegion());
        flow("Вставить", 56, b -> Studio.paste());
        flow("Повернуть 90°", 84, b -> Studio.rotateClip());
        flow("Запечь в мир", 80, b -> Studio.bake());
        if (mm) {
            flowAuto("Сохранить: в меню", b -> Studio.saveModelToMenu());
            flowAuto("Сохранить: в файл…", b -> Studio.saveModelToFile());
            flowAuto("Загрузить: из меню…", b -> openMenu("Загрузить модель в редактор", Studio::loadModelFromMenu));
            flowAuto("Загрузить: из файла…", b -> Studio.loadModelFromFile());
            flowAuto("Новая модель", b -> Studio.newModel());
        } else {
            flow("Сохранить", 62, b -> Studio.save());
            flow("Загрузить", 62, b -> Studio.load());
        }
        topEnd = fy + 22;

        // ---- правая панель ----
        panelX = width - 140;
        panelY = topEnd + 16;
        for (int i = 0; i < N; i++) {
            final int idx = i;
            f[i] = new TextFieldWidget(textRenderer, panelX + 66, panelY + i * 18, 68, 16, Text.empty());
            f[i].setMaxLength(12);
            f[i].setChangedListener(s -> {
                if (refreshing || Studio.selected == null) return;
                try { Studio.selected.t[idx] = Float.parseFloat(s.replace(',', '.')); } catch (NumberFormatException ignored) {}
            });
            addDrawableChild(f[i]);
        }
        envTimeF = null; envBrightF = null;
        if (!mm) {
        envTimeF = new TextFieldWidget(textRenderer, panelX + 66, panelY + N * 18 + 8, 68, 16, Text.empty());
        envTimeF.setMaxLength(8);
        envTimeF.setText(String.valueOf((int) Studio.envTime));
        envTimeF.setChangedListener(s -> { try { Studio.envTime = Float.parseFloat(s.replace(',', '.')); } catch (NumberFormatException ignored) {} });
        addDrawableChild(envTimeF);
        envBrightF = new TextFieldWidget(textRenderer, panelX + 66, panelY + (N + 1) * 18 + 8, 68, 16, Text.empty());
        envBrightF.setMaxLength(8);
        envBrightF.setText(String.format(Locale.ROOT, "%.2f", Studio.envBright));
        envBrightF.setChangedListener(s -> { try { Studio.envBright = Float.parseFloat(s.replace(',', '.')); } catch (NumberFormatException ignored) {} });
        addDrawableChild(envBrightF);

        }

        // ---- нижняя панель ----
        if (mm) {
            botY = height - 24;
            tlY = -100000;
            return;
        }
        int[] bw = {56, 90, 90, 80, 84, 84, 50, 50, 84, 104};
        int rows = 1, x = 6;
        for (int w : bw) { if (x + w > width - 6) { rows++; x = 6; } x += w + 4; }
        fx = 6; fy = height - 36 - rows * 20;
        playBtn = flow("Играть", 56, b -> {
            if (Studio.playing) Studio.playing = false;
            else { if (Studio.time >= Studio.length) Studio.time = 0; Studio.playing = true; }
        });
        flow("Ключ объекта", 90, b -> Studio.keyObject());
        flow("Ключ камеры", 90, b -> Studio.keyCam());
        flow("Ключ среды", 80, b -> Studio.keyEnv());
        flow("Убрать ключи", 84, b -> Studio.removeKeys());
        smoothBtn = flow("Плавно: нет", 84, b -> {
            Studio.smooth = !Studio.smooth;
            smoothBtn.setMessage(Text.literal("Плавно: " + (Studio.smooth ? "да" : "нет")));
        });
        flow("Длина −", 50, b -> Studio.length = Math.max(20, Studio.length - 20));
        flow("Длина +", 50, b -> Studio.length += 20);
        envBtn = flow("Среда: выкл", 84, b -> {
            Studio.envOn = !Studio.envOn;
            envBtn.setMessage(Text.literal("Среда: " + (Studio.envOn ? "ВКЛ" : "выкл")));
        });
        camBtn = flow("Вид камеры: выкл", 104, b -> {
            Studio.camView = !Studio.camView;
            camBtn.setMessage(Text.literal("Вид камеры: " + (Studio.camView ? "ВКЛ" : "выкл")));
        });
        botY = fy;
        tlY = height - 26;
    }

    private TextFieldWidget field(String init, int w, java.util.function.Consumer<String> onChange) {
        if (fx + w > fmax) { fx = 6; fy += 20; }
        TextFieldWidget tf = new TextFieldWidget(textRenderer, fx, fy, w, 18, Text.empty());
        tf.setMaxLength(100);
        tf.setText(init);
        tf.setChangedListener(onChange);
        addDrawableChild(tf);
        fx += w + 4;
        return tf;
    }

    private boolean typing() {
        return getFocused() instanceof TextFieldWidget tf && tf.isFocused();
    }

    private static String fmt(float v) { return String.format(Locale.ROOT, "%.2f", v); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.1f);
        last = now;
        Studio.frame(dt);
        flyCamera(dt);

        // подложки панелей
        ctx.fill(0, 0, width, topEnd - 2, 0x99000000);
        ctx.fill(panelX - 6, panelY - 16, width, panelY + (Studio.modelMode ? N : N + 2) * 18 + 12, 0x99000000);
        ctx.fill(0, botY - 4, width, height, 0x99000000);

        // обновление полей
        StudioObject sel = Studio.selected;
        refreshing = true;
        for (int i = 0; i < N; i++) {
            f[i].setEditable(sel != null);
            if (sel == null) { if (!f[i].getText().isEmpty()) f[i].setText(""); }
            else if (!f[i].isFocused()) {
                String s = fmt(sel.t[i]);
                if (!s.equals(f[i].getText())) f[i].setText(s);
            }
        }
        if (envTimeF != null && !envTimeF.isFocused()) envTimeF.setText(String.valueOf((int) Studio.envTime));
        if (envBrightF != null && !envBrightF.isFocused()) envBrightF.setText(fmt(Studio.envBright));
        if (nameF != null && !nameF.isFocused() && !nameF.getText().equals(Studio.modelName)) nameF.setText(Studio.modelName);
        refreshing = false;
        if (playBtn != null && !Studio.modelMode) playBtn.setMessage(Text.literal(Studio.playing ? "Пауза" : "Играть"));

        super.render(ctx, mx, my, delta);

        // подписи
        String title = sel == null ? "Объект: нет" : (sel.isPlayer() ? "Игрок" : sel.isHead() ? "Голова" : sel.isMob() ? "Моб: " + sel.mobId : sel.isText() ? "Текст" : sel.isItem() ? "Предмет: " + sel.itemId : sel.isModel() ? "Модель: " + sel.modelName : "Блок: " + sel.blockId);
        ctx.drawTextWithShadow(textRenderer, title, panelX, panelY - 12, 0xFFFFFF);
        for (int i = 0; i < N; i++) ctx.drawTextWithShadow(textRenderer, LABELS[i], panelX, panelY + i * 18 + 4, 0xDDDDDD);
        if (!Studio.modelMode) {
            ctx.drawTextWithShadow(textRenderer, "Время (0-24000)", panelX - 4, panelY + N * 18 - 2, 0x99DDFF);
            ctx.drawTextWithShadow(textRenderer, "Яркость 0-1", panelX, panelY + (N + 1) * 18 + 12 - 4, 0x99DDFF);
        } else {
            ctx.drawTextWithShadow(textRenderer, "Имя модели:", 160, 9, 0xDDDDDD);
        }

        if (!Studio.status.isEmpty()) ctx.drawTextWithShadow(textRenderer, Studio.status, 8, topEnd + 2, 0xFFFF88);
        ctx.drawTextWithShadow(textRenderer, "ПКМ+мышь: поворот | WASD/Пробел/Shift: полёт | Ctrl: быстрее | колесо: скорость (" + (int) Studio.speed + ")",
                8, topEnd + 14, 0xAAAAAA);

        if (Studio.modelMode) {
            ctx.drawTextWithShadow(textRenderer, "Частей в модели: " + Studio.objects.size()
                    + "   Начало координат модели = центр её низа. Сохрани в меню или в файл.", 10, height - 16, 0xFFFFFF);
            return;
        }
        // таймлайн
        int x0 = 10, x1 = width - 10;
        ctx.fill(x0, tlY, x1, tlY + 14, 0xCC202020);
        for (int t = 0; t <= Studio.length; t += 20) {
            int x = x0 + (int) ((x1 - x0) * (t / (float) Studio.length));
            ctx.fill(x, tlY + 11, x + 1, tlY + 14, 0xFF777777);
        }
        if (sel != null) for (Map.Entry<Integer, float[]> e : sel.track.keys.entrySet()) key(ctx, e.getKey(), 1, 0xFFFFDD00, x0, x1);
        for (Integer k : Studio.camTrack.keys.keySet()) key(ctx, k, 5, 0xFF00DDFF, x0, x1);
        for (Integer k : Studio.envTrack.keys.keySet()) key(ctx, k, 9, 0xFF55FF55, x0, x1);
        int px = x0 + (int) ((x1 - x0) * (Studio.time / Studio.length));
        ctx.fill(px, tlY - 2, px + 1, tlY + 16, 0xFFFF4444);
        ctx.drawTextWithShadow(textRenderer, "Кадр " + Math.round(Studio.time) + " / " + Studio.length
                + " (" + String.format(Locale.ROOT, "%.1f", Studio.time / 20f) + " с)   жёлтый=объект  голубой=камера  зелёный=среда",
                10, tlY + 16, 0xFFFFFF);
    }

    private void key(DrawContext ctx, int frame, int row, int color, int x0, int x1) {
        int x = x0 + (int) ((x1 - x0) * (frame / (float) Studio.length));
        ctx.fill(x - 1, tlY + row, x + 2, tlY + row + 3, color);
    }

    private void flyCamera(float dt) {
        if (typing() || Studio.camLocked() && Studio.playing) return;
        long w = client.getWindow().getHandle();
        Vec3d fwd = Vec3d.fromPolar(Studio.cpitch, Studio.cyaw);
        Vec3d right = Vec3d.fromPolar(0, Studio.cyaw + 90);
        Vec3d mv = Vec3d.ZERO;
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_W)) mv = mv.add(fwd);
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_S)) mv = mv.subtract(fwd);
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_D)) mv = mv.add(right);
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_A)) mv = mv.subtract(right);
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_SPACE)) mv = mv.add(0, 1, 0);
        if (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_SHIFT)) mv = mv.add(0, -1, 0);
        if (mv.lengthSquared() < 1e-6) return;
        double sp = Studio.speed * dt * (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_CONTROL) ? 3 : 1);
        mv = mv.normalize().multiply(sp);
        Studio.cx += mv.x; Studio.cy += mv.y; Studio.cz += mv.z;
    }

    private Vec3d rayDir(double mx, double my) {
        double t = Math.tan(Math.toRadians(client.options.getFov().getValue()) / 2);
        double nx = (mx / width * 2 - 1) * t * ((double) width / height);
        double ny = (1 - my / height * 2) * t;
        Vec3d f = Vec3d.fromPolar(Studio.cpitch, Studio.cyaw);
        Vec3d r = Vec3d.fromPolar(0, Studio.cyaw + 90);
        Vec3d u = Vec3d.fromPolar(Studio.cpitch - 90, Studio.cyaw);
        return f.add(r.multiply(nx)).add(u.multiply(ny)).normalize();
    }

    private void setTimeFromMouse(double mx) {
        float frac = (float) ((mx - 10) / (width - 20));
        Studio.time = MathHelper.clamp(Math.round(frac * Studio.length), 0, Studio.length);
        Studio.apply();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (button == 1) { look = true; return true; }
        if (button != 0) return false;
        if (!Studio.modelMode && my >= tlY - 3 && my <= tlY + 17) { scrub = true; setTimeFromMouse(mx); return true; }
        if (mx >= panelX - 6 && my >= panelY - 16) return false;

        Vec3d o = new Vec3d(Studio.cx, Studio.cy, Studio.cz);
        Vec3d d = rayDir(mx, my);
        if (regionMode) {
            BlockHitResult hit = client.world.raycast(new RaycastContext(o, o.add(d.multiply(200)),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, client.player));
            if (hit.getType() != HitResult.Type.MISS) {
                if (hasShiftDown()) Studio.pos2 = hit.getBlockPos(); else Studio.pos1 = hit.getBlockPos();
                Studio.status = hasShiftDown() ? "Угол 2 выбран" : "Угол 1 выбран";
            }
            return true;
        }
        StudioObject best = null;
        double bd = Double.MAX_VALUE;
        for (StudioObject so : Studio.objects) {
            Optional<Vec3d> h = so.box().raycast(o, o.add(d.multiply(150)));
            if (h.isPresent()) {
                double dist = h.get().squaredDistanceTo(o);
                if (dist < bd) { bd = dist; best = so; }
            }
        }
        Studio.selected = best;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (look && button == 1) {
            float s = (float) client.getWindow().getScaleFactor() * 0.15f;
            Studio.cyaw += (float) dx * s;
            Studio.cpitch = MathHelper.clamp(Studio.cpitch + (float) dy * s, -90f, 90f);
            return true;
        }
        if (scrub) { setTimeFromMouse(mx); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        look = false; scrub = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (super.mouseScrolled(mx, my, amount)) return true;
        Studio.speed = MathHelper.clamp(Studio.speed * (amount > 0 ? 1.2f : 0.83f), 1f, 100f);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!typing() && key == GLFW.GLFW_KEY_DELETE) { Studio.deleteSelected(); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
