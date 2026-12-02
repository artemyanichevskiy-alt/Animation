package com.animstudio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Всё состояние студии. */
public final class Studio {
    public static boolean active;
    public static double cx, cy, cz;
    public static float cyaw, cpitch, speed = 8f;

    // два независимых рабочих набора: сцена анимации и редактор моделей
    private static final List<StudioObject> animObjects = new ArrayList<>();
    private static final List<StudioObject> modelObjects = new ArrayList<>();
    /** Активный набор объектов (зависит от вкладки). */
    public static List<StudioObject> objects = animObjects;
    public static StudioObject selected;
    private static StudioObject animSel, modelSel;
    public static boolean modelMode;
    public static String modelName = "my_model";
    public static Track camTrack = new Track(5);
    public static Track envTrack = new Track(2);
    public static int length = 200;
    public static float time;
    public static boolean playing, smooth, envOn, camView;
    public static float envTime = 6000, envBright = 0.5f;
    public static String status = "";

    public static BlockPos pos1, pos2;
    public record Clip(int x, int y, int z, BlockState s) {}
    public static List<Clip> clip = new ArrayList<>();

    private static double savedGamma;
    private static boolean gammaSaved;

    // ---------- режим ----------
    public static void activate() {
        if (active) return;
        Entity e = MinecraftClient.getInstance().player;
        if (e != null) {
            Vec3d p = e.getEyePos();
            cx = p.x; cy = p.y; cz = p.z;
            cyaw = e.getYaw(); cpitch = e.getPitch();
        }
        active = true;
    }

    public static void deactivate() {
        active = false;
        playing = false;
        restoreGamma();
    }

    private static void restoreGamma() {
        if (gammaSaved) {
            MinecraftClient.getInstance().options.getGamma().setValue(savedGamma);
            gammaSaved = false;
        }
    }

    /** Вызывается каждый кадр перед рендером мира: время суток и яркость. */
    public static void worldTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        if (active && envOn) {
            if (!gammaSaved) { savedGamma = mc.options.getGamma().getValue(); gammaSaved = true; }
            mc.world.setTimeOfDay((long) envTime);
            mc.options.getGamma().setValue((double) MathHelper.clamp(envBright, 0f, 1f));
        } else {
            restoreGamma();
        }
    }

    /** Переключение вкладок: false = Анимации, true = Модели. */
    public static void setMode(boolean model) {
        if (model == modelMode) return;
        playing = false;
        if (modelMode) modelSel = selected; else animSel = selected;
        modelMode = model;
        objects = model ? modelObjects : animObjects;
        selected = model ? modelSel : animSel;
    }

    // ---------- время / кейфреймы ----------
    public static boolean camLocked() { return camView && camTrack.has(); }

    public static void frame(float dt) {
        if (playing) {
            time += dt * 20f;
            if (time >= length) { time = length; playing = false; }
            apply();
        }
    }

    public static void apply() {
        for (StudioObject o : objects) {
            float[] v = o.track.eval(time, smooth);
            if (v != null) o.t = v;
        }
        float[] e = envTrack.eval(time, smooth);
        if (e != null && envOn) { envTime = e[0]; envBright = e[1]; }
        float[] c = camTrack.eval(time, smooth);
        if (c != null && camLocked()) { cx = c[0]; cy = c[1]; cz = c[2]; cyaw = c[3]; cpitch = c[4]; }
    }

    public static void keyObject() {
        if (selected == null) { status = "Сначала выбери объект"; return; }
        selected.track.set(Math.round(time), selected.t);
        status = "Ключ объекта на кадре " + Math.round(time);
    }
    public static void keyCam() {
        camTrack.set(Math.round(time), new float[]{(float) cx, (float) cy, (float) cz, cyaw, cpitch});
        status = "Ключ камеры на кадре " + Math.round(time);
    }
    public static void keyEnv() {
        envTrack.set(Math.round(time), new float[]{envTime, envBright});
        status = "Ключ среды на кадре " + Math.round(time);
    }
    public static void removeKeys() {
        int t = Math.round(time);
        if (selected != null) selected.track.keys.remove(t);
        camTrack.keys.remove(t);
        envTrack.keys.remove(t);
        status = "Ключи кадра " + t + " удалены";
    }

    // ---------- объекты ----------
    private static Vec3d spawnPoint() {
        Vec3d d = Vec3d.fromPolar(cpitch, cyaw);
        return new Vec3d(Math.floor(cx + d.x * 5) + 0.5, Math.floor(cy + d.y * 5), Math.floor(cz + d.z * 5) + 0.5);
    }

    public static void addBlock(String id) {
        Identifier i = Identifier.tryParse(id);
        if (i == null || !Registries.BLOCK.containsId(i)) { status = "Нет такого блока: " + id; return; }
        StudioObject o = new StudioObject();
        o.type = "block"; o.blockId = id;
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Блок добавлен";
    }

    public static void addPlayer() {
        StudioObject o = new StudioObject();
        o.type = "player";
        o.skin = DefaultSkinHelper.getTexture();
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Игрок добавлен";
    }

    public static void addMob(String id) {
        Identifier i = Identifier.tryParse(id);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (i == null || !Registries.ENTITY_TYPE.containsId(i)) { status = "Нет такого моба: " + id; return; }
        EntityType<?> et = Registries.ENTITY_TYPE.get(i);
        if (mc.world == null || et.create(mc.world) == null) { status = "Этого моба добавить нельзя: " + id; return; }
        StudioObject o = new StudioObject();
        o.type = "mob"; o.mobId = id;
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Моб добавлен";
    }

    public static void addText(String text) {
        if (text.isEmpty()) { status = "Впиши текст в поле"; return; }
        StudioObject o = new StudioObject();
        o.type = "text"; o.text = text;
        o.eh = 0.225f; o.ew = Math.max(0.3f, text.length() * 0.15f);
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Текст добавлен";
    }

    public static void changeText(String text) {
        if (selected == null || !selected.isText()) { status = "Выбери текстовый объект"; return; }
        selected.text = text;
        status = "Текст изменён";
    }

    private static final int[] PALETTE = {0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0x000000};

    public static void cycleTextColor() {
        if (selected == null || !selected.isText()) { status = "Выбери текстовый объект"; return; }
        int idx = 0;
        for (int i = 0; i < PALETTE.length; i++) if (PALETTE[i] == selected.textColor) idx = i;
        selected.textColor = PALETTE[(idx + 1) % PALETTE.length];
        status = "Цвет текста изменён";
    }

    public static void addItem(String id) {
        Identifier i = Identifier.tryParse(id);
        if (i == null || !Registries.ITEM.containsId(i) || Registries.ITEM.get(i) == net.minecraft.item.Items.AIR) {
            status = "Нет такого предмета: " + id; return;
        }
        StudioObject o = new StudioObject();
        o.type = "item"; o.itemId = id;
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Предмет добавлен";
    }

    public static void addHead() {
        StudioObject o = new StudioObject();
        o.type = "head";
        o.skin = DefaultSkinHelper.getTexture();
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Голова добавлена: нажми «Скин…», останется только голова";
    }

    public static void loadSkinForSelected() {
        if (selected == null || !(selected.isPlayer() || selected.isHead())) { status = "Выбери игрока или голову"; return; }
        String path = SkinLoader.pick();
        if (path == null) { status = "Файл не выбран"; return; }
        try {
            selected.skin = selected.isHead() ? SkinLoader.loadHead(path) : SkinLoader.load(path);
            selected.skinPath = path;
            status = selected.isHead() ? "Голова готова (остальной скин стёрт)" : "Скин загружен";
        } catch (Exception e) { status = "Ошибка скина: " + e.getMessage(); }
    }

    public static void toggleSlim() {
        if (selected == null || !selected.isPlayer()) { status = "Выбери игрока"; return; }
        selected.slim = !selected.slim;
        status = selected.slim ? "Тонкие руки" : "Обычные руки";
    }

    public static void deleteSelected() {
        if (selected == null) return;
        objects.remove(selected); selected = null; status = "Объект удалён";
    }

    // ---------- правка настоящего мира (только одиночка) ----------
    private static void edit(Consumer<ServerWorld> r) {
        MinecraftClient mc = MinecraftClient.getInstance();
        IntegratedServer s = mc.getServer();
        if (s == null || mc.world == null) { status = "Правка мира работает только в одиночной игре"; return; }
        ServerWorld w = s.getWorld(mc.world.getRegistryKey());
        s.execute(() -> r.accept(w));
    }

    private static BlockPos min() { return new BlockPos(Math.min(pos1.getX(), pos2.getX()), Math.min(pos1.getY(), pos2.getY()), Math.min(pos1.getZ(), pos2.getZ())); }
    private static BlockPos max() { return new BlockPos(Math.max(pos1.getX(), pos2.getX()), Math.max(pos1.getY(), pos2.getY()), Math.max(pos1.getZ(), pos2.getZ())); }

    private static boolean regionOk() {
        if (pos1 == null || pos2 == null) { status = "Выдели два угла: клик и Shift+клик"; return false; }
        BlockPos a = min(), b = max();
        long vol = (long) (b.getX() - a.getX() + 1) * (b.getY() - a.getY() + 1) * (b.getZ() - a.getZ() + 1);
        if (vol > 1_000_000) { status = "Слишком большая область (макс. 1 000 000)"; return false; }
        return true;
    }

    public static void removeRegion() {
        if (!regionOk()) return;
        BlockPos a = min(), b = max();
        edit(w -> {
            for (BlockPos p : BlockPos.iterate(a, b)) w.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
        });
        status = "Блоки удалены";
    }

    public static void copyRegion() {
        if (!regionOk()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockPos a = min(), b = max();
        clip = new ArrayList<>();
        for (BlockPos p : BlockPos.iterate(a, b)) {
            BlockState s = mc.world.getBlockState(p);
            if (!s.isAir()) clip.add(new Clip(p.getX() - a.getX(), p.getY() - a.getY(), p.getZ() - a.getZ(), s));
        }
        status = "Скопировано блоков: " + clip.size();
    }

    public static void rotateClip() {
        if (clip.isEmpty()) { status = "Буфер пуст"; return; }
        List<Clip> r = new ArrayList<>();
        int mx = Integer.MAX_VALUE, mz = Integer.MAX_VALUE;
        for (Clip c : clip) { mx = Math.min(mx, -c.z()); mz = Math.min(mz, c.x()); }
        for (Clip c : clip) r.add(new Clip(-c.z() - mx, c.y(), c.x() - mz, c.s().rotate(BlockRotation.CLOCKWISE_90)));
        clip = r;
        status = "Буфер повёрнут на 90°";
    }

    public static void paste() {
        if (clip.isEmpty()) { status = "Буфер пуст"; return; }
        if (pos1 == null) { status = "Клик по блоку = место вставки (угол 1)"; return; }
        BlockPos o = pos1;
        List<Clip> c = new ArrayList<>(clip);
        edit(w -> { for (Clip k : c) w.setBlockState(o.add(k.x(), k.y(), k.z()), k.s(), Block.NOTIFY_ALL); });
        status = "Вставлено";
    }

    /** Превращает растянутый блок-объект в настоящие блоки мира. */
    public static void bake() {
        StudioObject o = selected;
        if (o == null || o.isPlayer() || o.isModel()) { status = "Выбери блок-объект"; return; }
        int q = ((Math.round(o.t[3] / 90f) % 4) + 4) % 4;
        float sx = o.t[5], sz = o.t[7];
        if (q % 2 == 1) { float tmp = sx; sx = sz; sz = tmp; }
        int x0 = (int) Math.floor(o.t[0] - sx / 2 + 0.001), x1 = (int) Math.ceil(o.t[0] + sx / 2 - 0.001) - 1;
        int y0 = (int) Math.floor(o.t[1] + 0.001), y1 = (int) Math.ceil(o.t[1] + o.t[6] - 0.001) - 1;
        int z0 = (int) Math.floor(o.t[2] - sz / 2 + 0.001), z1 = (int) Math.ceil(o.t[2] + sz / 2 - 0.001) - 1;
        BlockState st = o.state().rotate(BlockRotation.values()[q]);
        edit(w -> {
            for (BlockPos p : BlockPos.iterate(x0, y0, z0, x1, y1, z1)) w.setBlockState(p, st, Block.NOTIFY_ALL);
        });
        objects.remove(o); selected = null;
        status = "Запечено в мир";
    }

    // ---------- сохранение ----------
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static class Project { List<StudioObject> objects; Track cam, env; int length; boolean smooth; }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("animstudio_project.json"); }

    public static void save() {
        try {
            Project p = new Project();
            p.objects = animObjects; p.cam = camTrack; p.env = envTrack; p.length = length; p.smooth = smooth;
            Files.writeString(file(), GSON.toJson(p));
            status = "Сохранено: config/animstudio_project.json";
        } catch (Exception e) { status = "Ошибка сохранения: " + e.getMessage(); }
    }

    public static void load() {
        try {
            Project p = GSON.fromJson(Files.readString(file()), Project.class);
            animObjects.clear(); animObjects.addAll(p.objects);
            camTrack = p.cam; envTrack = p.env; length = p.length; smooth = p.smooth;
            selected = null; time = 0;
            for (StudioObject o : animObjects) restoreSkin(o);
            apply();
            status = "Проект загружен";
        } catch (Exception e) { status = "Ошибка загрузки: " + e.getMessage(); }
    }

    /** Возвращает скин игроку/голове после загрузки из файла. */
    public static void restoreSkin(StudioObject o) {
        if (o.isPlayer() || o.isHead()) {
            o.skin = DefaultSkinHelper.getTexture();
            if (o.skinPath != null) {
                try { o.skin = o.isHead() ? SkinLoader.loadHead(o.skinPath) : SkinLoader.load(o.skinPath); } catch (Exception ignored) {}
            }
        }
    }

    // ---------- модели ----------
    /** Вставляет сохранённую модель в сцену анимации как один объект. */
    public static void addModel(String name) {
        ModelStore.Model m = ModelStore.get(name);
        if (m == null || m.parts.isEmpty()) { status = "Модель не найдена или пуста: " + name; return; }
        StudioObject o = new StudioObject();
        o.type = "model"; o.modelName = name;
        Vec3d p = spawnPoint();
        o.t[0] = (float) p.x; o.t[1] = (float) p.y; o.t[2] = (float) p.z;
        objects.add(o); selected = o;
        status = "Модель добавлена: " + name;
    }

    /** Берёт модель из файла, кладёт её в меню моделей и вставляет в сцену. */
    public static void importModelFile() {
        String path = SkinLoader.pickJson();
        if (path == null) { status = "Файл не выбран"; return; }
        try {
            ModelStore.Model m = ModelStore.readFile(Path.of(path));
            String base = Path.of(path).getFileName().toString().replaceFirst("(?i)\\.json$", "");
            String n = ModelStore.safeName(m.name != null && !m.name.isBlank() ? m.name : base);
            if (n == null) n = "model";
            ModelStore.saveToMenu(n, m.parts);
            addModel(n);
        } catch (Exception e) { status = "Ошибка модели: " + e.getMessage(); }
    }

    public static void saveModelToMenu() {
        if (modelObjects.isEmpty()) { status = "Модель пуста: добавь блоки, предметы или головы"; return; }
        String n = ModelStore.safeName(modelName);
        if (n == null) { status = "Впиши имя модели (буквы, цифры, _ - пробел)"; return; }
        try {
            ModelStore.saveToMenu(n, modelObjects);
            modelName = n;
            status = "Модель сохранена в меню: " + n;
        } catch (Exception e) { status = "Ошибка сохранения: " + e.getMessage(); }
    }

    public static void saveModelToFile() {
        if (modelObjects.isEmpty()) { status = "Модель пуста: добавь блоки, предметы или головы"; return; }
        String n = ModelStore.safeName(modelName);
        if (n == null) n = "model";
        String path = SkinLoader.saveJson(n);
        if (path == null) { status = "Файл не выбран"; return; }
        try {
            Path p = Path.of(path);
            if (!path.toLowerCase().endsWith(".json")) p = Path.of(path + ".json");
            ModelStore.saveToFile(p, n, modelObjects);
            status = "Модель сохранена в файл: " + p.getFileName();
        } catch (Exception e) { status = "Ошибка сохранения: " + e.getMessage(); }
    }

    public static void loadModelFromMenu(String name) {
        try { applyModel(ModelStore.readMenu(name), name); }
        catch (Exception e) { status = "Ошибка загрузки: " + e.getMessage(); }
    }

    public static void loadModelFromFile() {
        String path = SkinLoader.pickJson();
        if (path == null) { status = "Файл не выбран"; return; }
        try {
            ModelStore.Model m = ModelStore.readFile(Path.of(path));
            String base = Path.of(path).getFileName().toString().replaceFirst("(?i)\\.json$", "");
            applyModel(m, m.name != null && !m.name.isBlank() ? m.name : base);
        } catch (Exception e) { status = "Ошибка загрузки: " + e.getMessage(); }
    }

    public static void newModel() {
        modelObjects.clear();
        if (modelMode) selected = null; else modelSel = null;
        modelName = "my_model";
        status = "Новая модель";
    }

    private static void applyModel(ModelStore.Model m, String name) {
        Vec3d p = spawnPoint();
        modelObjects.clear();
        for (StudioObject o : m.parts) {
            restoreSkin(o);
            o.t[0] += (float) p.x; o.t[1] += (float) p.y; o.t[2] += (float) p.z;
            modelObjects.add(o);
        }
        if (modelMode) selected = null; else modelSel = null;
        modelName = name;
        status = "Модель загружена: " + name + " (частей: " + modelObjects.size() + ")";
    }
}
